import assert from 'node:assert/strict';
import {gcm} from '@noble/ciphers/aes';
import {createCipheriv} from 'node:crypto';
const key=Uint8Array.from({length:16},(_,i)=>i);
const nonce=Uint8Array.from({length:12},(_,i)=>i);
const header=Buffer.from('434d303101020304050607080000000001','hex');
const pcm=Buffer.alloc(960,127);
const c=createCipheriv('aes-128-gcm',key,header.subarray(4,16));c.setAAD(header);
const wire=Buffer.concat([c.update(pcm),c.final(),c.getAuthTag()]);
assert.deepEqual(Buffer.from(gcm(key,header.subarray(4,16),header).decrypt(wire)),pcm);
const aad=new TextEncoder().encode('CM-BROWSER-SERVER-v1');
const auth=createCipheriv('aes-128-gcm',key,nonce);auth.setAAD(aad);auth.final();
assert.deepEqual(Buffer.from(gcm(key,nonce,aad).encrypt(new Uint8Array(0))),auth.getAuthTag());
assert.throws(()=>gcm(key,nonce,aad).decrypt(new Uint8Array(16)));
console.log('AES-GCM PCM, challenge and tamper detection OK');

import qrcode from 'qrcode-generator';
const qr=qrcode(0,'M');qr.addData('CEPMIKROFON:1:AAAAAAAAAAAAAAAAAAAAAA:AAECAwQFBgcICQoLDA0ODw');qr.make();assert.ok(qr.getModuleCount()>20);console.log('QR generation OK');
