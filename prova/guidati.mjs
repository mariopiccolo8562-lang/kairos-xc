// Banco 4.1.27: canali «guidati». La prova scrive regole.json ({ "51": { ts: "lento5", hls: "404" } }) e il server finto ubbidisce, anche a
// metà prova. I flussi TS sono come quelli di un server vero: un collegamento solo che resta aperto, qualche secondo subito e poi a velocità
// vera. Tutto finto e tutto su questa macchina.
//  ts:  vivo (diretta che va), lento5 / lento8 (primi fotogrammi, poi immagine ferma 5 o 8 s con l'audio che va, poi parte da sola, a ogni
//       apertura), rotto27 (primi fotogrammi e poi più niente), muto (risponde e non manda niente), un numero (404, 403…), «vivo20» (va 20 s,
//       poi tace tenendo aperto)
//  hls: ok (lista in diretta che va avanti), corto / lungo (lista che non va più avanti: 8 o 12 secondi di video e poi fermo), muto, un numero
//  un elenco ["rotto27","vivo"] = una voce per ogni apertura, l'ultima resta; si riparte dalla prima cambiando «giro»
import { readFileSync } from 'node:fs';
const T0 = Date.now(), sec = () => (Date.now() / 1000).toFixed(1);
const regole = () => { try { return JSON.parse(readFileSync('regole.json', 'utf8')); } catch { return null; } };
const tenuti = {};
/** file TS con l'indice «mezzo secondo → byte», letto dai tempi dell'audio (il video ha dei buchi apposta) */
function flusso(f) {
  if (tenuti[f]) return tenuti[f];
  const d = readFileSync(f), at = []; let t0 = null;
  for (let i = 0; i + 188 <= d.length; i += 188) {
    if (d[i] !== 0x47 || !(d[i + 1] & 0x40)) continue;
    const af = (d[i + 3] >> 4) & 3; if (!(af & 1)) continue;
    const p = i + 4 + (af & 2 ? 1 + d[i + 4] : 0); if (p + 14 > i + 188 || d[p] || d[p + 1] || d[p + 2] !== 1) continue;
    if (d[p + 3] < 0xc0 || d[p + 3] > 0xdf || !(d[p + 7] & 0x80)) continue;
    const pts = ((d[p + 9] >> 1) & 7) * 2 ** 30 + d[p + 10] * 2 ** 22 + (d[p + 11] >> 1) * 2 ** 15 + d[p + 12] * 2 ** 7 + (d[p + 13] >> 1);
    if (t0 === null) t0 = pts;
    const m = Math.floor((pts - t0) / 45000); while (at.length <= m) at.push(at.length ? i : 0);
  }
  return (tenuti[f] = { d, at });
}
const volta = {}; // canale e regola → aperture già date
const scelta = (k, v, g) => { if (!Array.isArray(v)) return String(v); const c = g + k + JSON.stringify(v), n = volta[c] = (volta[c] || 0) + 1; return String(v[Math.min(n, v.length) - 1]); };
let aperti = 0; const ultima = {};
const PEZZI = 225; // vivo.ts tagliato a pezzi da 4 secondi

/** true = richiesta servita qui */
export function guidata(q, s, u) {
  const R = regole(); if (!R) return false;
  const pz = /\/vs-(\d+)-(\d+)\.ts$/.exec(u.pathname);
  if (pz) { console.log('PEZZO', pz[1], pz[2], sec()); s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.end(readFileSync('vs' + String(+pz[2] % PEZZI).padStart(3, '0') + '.ts')); return true; }
  const m = /\/(\d+)(?:\.(ts|m3u8))?$/.exec(u.pathname); if (!m || !R[m[1]]) return false;
  const ch = m[1], hls = m[2] === 'm3u8', nome = ch + (hls ? '.m3u8' : '.ts'), ora = Date.now();
  if (hls) {
    const come = scelta(nome, R[ch].hls ?? '404', R.giro), segue = ora - (ultima[ch] || 0) < 6000; // la lista si rilegge ogni 4 secondi: non è un'apertura nuova
    console.log(segue ? 'LISTA' : 'APRE', nome, sec(), come);
    if (/^\d+$/.test(come)) { s.writeHead(+come); s.end(); return true; }
    if (come === 'muto') { s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); s.flushHeaders(); return true; }
    ultima[ch] = ora;
    const quanti = come === 'corto' ? 2 : 6, n0 = come === 'ok' ? Math.floor((ora - T0) / 4000) : 0, l = ['#EXTM3U', '#EXT-X-VERSION:3', '#EXT-X-TARGETDURATION:4', '#EXT-X-MEDIA-SEQUENCE:' + n0, '#EXT-X-DISCONTINUITY-SEQUENCE:' + (n0 ? Math.floor((n0 - 1) / PEZZI) : 0)];
    for (let n = n0; n < n0 + quanti; n++) { if (n && n % PEZZI === 0) l.push('#EXT-X-DISCONTINUITY'); l.push('#EXTINF:4.000,', `vs-${ch}-${n}.ts`); }
    s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl', 'Cache-Control': 'no-cache' }); s.end(l.join('\n') + '\n'); return true;
  }
  const come = scelta(nome, R[ch].ts ?? 'vivo', R.giro); console.log('APRE', nome, sec(), come);
  if (/^\d+$/.test(come)) { s.writeHead(+come); s.end(); return true; }
  aperti++; console.log('COLLEGATI', aperti, '+' + nome, sec());
  s.on('close', () => { aperti--; console.log('COLLEGATI', aperti, '-' + nome, sec()); });
  s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.flushHeaders();
  if (come === 'muto') return true;
  const { d, at } = flusso(come.startsWith('vivo') ? 'vivo.ts' : come + '.ts'), vivo = come.startsWith('vivo'), basta = +come.slice(4) || 0;
  let k = vivo ? Math.floor((ora - T0) / 500) % (at.length - 700) : 0; const k0 = k;
  const manda = (n) => { const fine = Math.min(k + n, at.length - 1); if (fine > k) s.write(d.subarray(at[k], at[fine])); k = fine; };
  manda(come === 'rotto27' ? 90 : vivo ? 12 : 28); // subito 6 secondi di diretta; per i flussi con il buco abbastanza da avere in mano il fotogramma dopo
  const it = setInterval(() => { if (s.destroyed) return clearInterval(it); if (vivo && basta && k - k0 >= basta * 2) return; manda(1); }, 500);
  s.on('close', () => clearInterval(it)); return true;
}
