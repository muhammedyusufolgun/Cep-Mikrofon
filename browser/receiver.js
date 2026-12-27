import { gcm } from '@noble/ciphers/aes';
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
  $('pair').hidden = false; $('code').disabled = false; $('connect').disabled = false;
  $('disconnect').hidden = true; setStatus(message);
}
function decodeKey(raw) {
  if (!/^[A-Za-z0-9_-]{22}$/.test(raw)) throw Error('22 karakterli alıcı kodunu girin');
  const b = atob(raw.replace(/-/g,'+').replace(/_/g,'/')+'==');
  if (b.length!==16) throw Error('Alıcı kodu geçersiz');
  return Uint8Array.from(b, ch=>ch.charCodeAt(0));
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
    $('code').value=''; setStatus('Eşleştirme tamamlanıyor');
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
$('connect').onclick=async()=>{
  try {
    key=decodeKey($('code').value.trim());
    $('connect').disabled=true; $('code').disabled=true;
    context=new (window.AudioContext||window.webkitAudioContext)({latencyHint:'interactive'});
    await context.resume();
    if(context.state!=='running')throw Error('Tarayıcı sesi açılamadı');
    const socket=new WebSocket('ws://'+location.host+'/audio');
    ws=socket; socket.binaryType='arraybuffer'; setStatus('Eşleştirme yapılıyor');
    socket.onmessage=event=>{
      if(ws!==socket)return;
      try {
        if(typeof event.data==='string'){
          if(event.data==='READY'){setStatus('Bağlı • ses bekleniyor');return;}
          return;
        }
        packet(event.data);
      } catch { close('Eşleşme veya şifre doğrulaması başarısız'); }
    };
    socket.onerror=()=>{if(ws===socket)close('Bağlantı kurulamadı • aynı Wi-Fi ağını kontrol edin');};
    socket.onclose=()=>{if(ws===socket)close('Bağlantı kesildi • tekrar bağlanın');};
    setTimeout(()=>{if(ws===socket&&!active)close('Eşleşme zaman aşımı');},6000);
  } catch(e){close(e.message||'Bağlantı hatası');}
};
$('disconnect').onclick=()=>close('Bağlantı kesildi');
window.addEventListener('pagehide',()=>close('Bağlantı kesildi'));
setInterval(()=>{
  if(active && sessionId!==null && performance.now()-lastSound>180){
    // Silence on network loss, but allow packets to resume after transient jitter.
    stopSound(); setStatus('Bağlı • ses bekleniyor');
  }
},70);
