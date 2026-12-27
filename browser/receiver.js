import { gcm } from '@noble/ciphers/aes';
import qrcode from 'qrcode-generator';
const $ = id => document.getElementById(id);
const encoder = new TextEncoder();
const serverAad = encoder.encode('CM-BROWSER-SERVER-v1');
const clientAad = encoder.encode('CM-BROWSER-CLIENT-v1');
let ws = null, context = null, key = null, active = false, nextTime = 0;
let sources = new Set(), lastSound = 0, lastSeq = -1, sessionId = null;
let retired = new Set();
const setStatus = text => $('status').textContent = text;
function stopSound() {
  for (const source of sources) { try { source.stop(); } catch {} }
  sources.clear(); nextTime = 0;
  $('mic').classList.remove('live'); $('level').style.width = '0';
}
function endSession() {
  if (sessionId !== null) retired.add(sessionId);
  stopSound(); sessionId = null; lastSeq = -1;
}
function close(message) {
  endSession(); active = false; key?.fill(0); key = null;
  if (ws) { ws.onclose = ws.onerror = null; ws.close(); ws = null; }
  if (context) { context.close().catch(()=>{}); context = null; }
  $('pair').hidden = false; $('qr').hidden = true; $('retry').hidden = false; $('qrHelp').textContent='Yeni QR kod oluşturun'; $('connect').disabled = false;
  $('disconnect').hidden = true; $('connect').textContent='Sesi aç'; setStatus(message);
}
function makeQr(id) {
  if(!/^[A-Za-z0-9_-]{22}$/.test(id))throw Error('QR oturumu geçersiz');
  key=crypto.getRandomValues(new Uint8Array(16));
  const encoded=btoa(String.fromCharCode(...key)).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
  const value='CEPMIKROFON:1:'+id+':'+encoded;
  const qr=qrcode(0,'M');qr.addData(value);qr.make();
  const canvas=$('qr'), n=qr.getModuleCount(), scale=6, margin=4;
  canvas.width=canvas.height=(n+margin*2)*scale;
  const c=canvas.getContext('2d');c.fillStyle='#ffffff';c.fillRect(0,0,canvas.width,canvas.height);
  c.fillStyle='#101312';
  for(let y=0;y<n;y++)for(let x=0;x<n;x++)if(qr.isDark(y,x))c.fillRect((x+margin)*scale,(y+margin)*scale,scale,scale);
  canvas.hidden=false;$('qrHelp').textContent='Telefondaki kamerayla QR kodu okutun.';
  $('retry').hidden=true;setStatus('QR ile eşleştirme bekleniyor');
}
function play(pcm) {
  if (!context || context.state !== 'running') return;
  const buffer = context.createBuffer(1, pcm.length/2, 48000);
  const channel = buffer.getChannelData(0), view = new DataView(pcm.buffer,pcm.byteOffset,pcm.byteLength);
  let peak = 0;
  for(let i=0;i<channel.length;i++){ const s=view.getInt16(i*2,true)/32768; channel[i]=s; peak=Math.max(peak,Math.abs(s)); }
  const now = context.currentTime;
  if (nextTime > now + .14) stopSound();
  if (!nextTime || nextTime < now) nextTime = now + .045;
  const source = context.createBufferSource();
  source.buffer=buffer; source.connect(context.destination);
  sources.add(source); source.onended=()=>{sources.delete(source); source.disconnect();};
  source.start(nextTime); nextTime+=buffer.duration;
  lastSound=performance.now();
  $('mic').classList.add('live'); $('level').style.width=Math.min(100,peak*125)+'%';
  setStatus('CANLI SES');
}
function packet(data) {
  const bytes = new Uint8Array(data);
  if (!active) {
    if (!key || bytes.length!==40) throw Error('Eşleşme yanıtı geçersiz');
    const nonce=bytes.subarray(0,12), tag=bytes.subarray(12,28), clientNonce=bytes.subarray(28,40);
    // Authenticating the server before proving possession of the key.
    gcm(key, nonce, serverAad).decrypt(tag);
    ws.send(gcm(key, clientNonce, clientAad).encrypt(new Uint8Array(0)));
    active=true; $('pair').hidden=true; $('disconnect').hidden=false;
    setStatus('Eşleştirme tamamlanıyor');
    return;
  }
  if (bytes.length!==33 && bytes.length!==993) return;
  const view=new DataView(bytes.buffer,bytes.byteOffset,bytes.byteLength);
  if(view.getUint32(0)!==0x434d3031) return;
  const session=view.getBigUint64(4).toString(), seq=view.getInt32(12), type=bytes[16];
  if(seq<0 || retired.has(session) || (session===sessionId && seq<=lastSeq)) return;
  if(type!==1 && type!==2) return;
  if(bytes.length!==(type===1?993:33)) return;
  const pcm=gcm(key,bytes.subarray(4,16),bytes.subarray(0,17)).decrypt(bytes.subarray(17));
  if(type===2){if(session===sessionId)endSession();else retired.add(session);setStatus('Bağlı • ses bekleniyor');return;}
  if(sessionId!==session){endSession();sessionId=session;lastSeq=-1;}
  lastSeq=seq;play(pcm);
}
function connectSocket() {
  if(ws)return;
  try {
    active=false;retired.clear();$('qr').hidden=true;$('retry').hidden=true;
    $('qrHelp').textContent='QR kod hazırlanıyor…';
    const socket=new WebSocket('ws://'+location.host+'/audio');
    ws=socket;socket.binaryType='arraybuffer';setStatus('Bağlantı kuruluyor');
    socket.onmessage=event=>{
      if(ws!==socket)return;
      try {
        if(typeof event.data==='string'){
          if(event.data.startsWith('PAIR.')){if(!key)makeQr(event.data.slice(5));return;}
          if(event.data==='READY'){setStatus(context?.state==='running'?'Bağlı • ses bekleniyor':'Eşleşti • Sesi aç düğmesine basın');return;}
          return;
        }
        packet(event.data);
      } catch { close('Eşleşme veya şifre doğrulaması başarısız'); }
    };
    socket.onerror=()=>{if(ws===socket)close('Bağlantı kurulamadı • aynı Wi-Fi ağını kontrol edin');};
    socket.onclose=()=>{if(ws===socket)close('Bağlantı kesildi • yeni QR kod oluşturun');};
    setTimeout(()=>{if(ws===socket&&!active)close('QR kod süresi doldu');},125000);
  }catch(e){close(e.message||'Bağlantı hatası');}
}
$('connect').onclick=async()=>{
  try {
    if(!context)context=new (window.AudioContext||window.webkitAudioContext)({latencyHint:'interactive'});
    await context.resume();
    if(context.state!=='running')throw Error('Tarayıcı sesi açılamadı');
    $('connect').disabled=true;$('connect').textContent='Ses açık';
    if(active)setStatus('Bağlı • ses bekleniyor');
  }catch(e){setStatus(e.message||'Ses açılamadı');}
};
$('retry').onclick=connectSocket;
connectSocket();
$('disconnect').onclick=()=>close('Bağlantı kesildi');
window.addEventListener('pagehide',()=>close('Bağlantı kesildi'));
setInterval(()=>{
  if(active && sessionId!==null && performance.now()-lastSound>180){
    // Silence on network loss, but allow packets to resume after transient jitter.
    stopSound(); setStatus('Bağlı • ses bekleniyor');
  }
},70);
