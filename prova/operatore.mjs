// Banco 4.1.31: l'operatore finto. Due pezzi, tutti e due su questa macchina.
//  1. il DNS (porta 5359): per i nomi scritti in dns.json risponde quello che c'è scritto lì (la prova lo cambia anche a metà), con un secondo
//     di vita; per tutti gli altri nomi chiede al DNS di questa macchina. La TV simulata ci arriva perché la prova le gira la porta 53;
//  2. la pagina di blocco (porta 8811): a qualunque richiesta risponde 200 con una pagina, come fanno certi operatori.
// Il nome usato è un nome pubblico fatto apposta per le prove, che contiene il suo indirizzo (203.0.113.0/24, riservato agli esempi).
import dgram from 'node:dgram'; import http from 'node:http'; import { promises as dns } from 'node:dns'; import { readFileSync } from 'node:fs';
const ora = () => (Date.now() / 1000).toFixed(1), mio = () => { try { return JSON.parse(readFileSync('dns.json', 'utf8')); } catch { return {}; } };
const u = dgram.createSocket('udp4');
u.on('message', async (m, da) => {
  let i = 12; const l = []; while (i < m.length && m[i]) { l.push(m.subarray(i + 1, i + 1 + m[i]).toString()); i += m[i] + 1; } i++; const tipo = m.readUInt16BE(i), nome = l.join('.').toLowerCase(), D = m.subarray(12, i + 4), T = mio();
  let a = []; if (tipo === 1) { if (nome in T) a = T[nome] ? [].concat(T[nome]) : []; else try { a = await dns.resolve4(nome); } catch {} }
  if (nome in T) console.log('DNS', nome.length, tipo, a.join(',') || 'niente', ora());
  const h = Buffer.from(m.subarray(0, 12)); h[2] = 0x81; h[3] = 0x80; h.writeUInt16BE(1, 4); h.writeUInt16BE(a.length, 6); h.writeUInt16BE(0, 8); h.writeUInt16BE(0, 10);
  u.send(Buffer.concat([h, D, ...a.map((x) => Buffer.from([0xc0, 12, 0, 1, 0, 1, 0, 0, 0, 1, 0, 4, ...x.split('.').map(Number)]))]), da.port, da.address);
}); u.bind(5359, '0.0.0.0');
http.createServer((q, s) => { console.log('PAGINA', new URL(q.url, 'http://x').pathname.split('/').pop(), ora()); s.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' }); s.end('<!DOCTYPE html><html><body><h1>Sito non disponibile</h1></body></html>'); }).listen(8811, () => console.log('pronto'));
