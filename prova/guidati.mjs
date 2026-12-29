// Banco 4.1.27: canali «guidati». La prova scrive regole.json ({ "51": { ts: "lento5", hls: "404" } }) e il server finto ubbidisce, anche a
// metà prova. I flussi TS sono come quelli di un server vero: un collegamento solo che resta aperto, qualche secondo subito e poi a velocità
// vera. Tutto finto e tutto su questa macchina.
//  ts:  vivo (diretta che va), lento5 / lento8 (primi fotogrammi, poi immagine ferma 5 o 8 s con l'audio che va, poi parte da sola, a ogni
//       apertura), pesante5 / pesante8 (uguali, ma con il peso di una TV vera: 4 Mbit/s), rotto27 (primi fotogrammi e poi immagine ferma con l'audio che va), carica (lo stesso, ma in mano al lettore c'è troppo
//       poco: primo fotogramma e poi resta a caricare), muto (risponde e non manda niente), un numero (404, 403…), «intoppo0» (per 27
//       secondi dalla prima apertura il server tace, su ogni collegamento; poi è una diretta buona), «intoppo20» (va 20 secondi, tace per
//       27, poi va)
//       «rottotv» (prime immagini e poi due ogni 14 secondi, dato un po' alla volta e con il peso di una TV, circa 2 Mbit/s, fatto con
//       pacchetti vuoti: solo così l'app fa la domanda e cambia dopo 4 secondi), «tardi6» (ogni collegamento tace per 6 secondi e poi è
//       una diretta buona: schermo nero, nessuna immagine, e poi parte da solo), «chiude1» (un secondo di diretta e poi il server chiude
//       il collegamento, senza errori: il flusso finisce e basta)
//       «poifermo» (112 secondi di video buono, poi due immagini ogni 14 secondi con l'audio che continua: l'immagine si ferma dopo un
//       po' di visione; dato un po' alla volta, con 31 secondi di anticipo perché il lettore abbia sempre in mano le immagini dopo)
//       «mossofermo» (tre secondi di video che si muove, 38 fotogrammi, e poi due immagini ogni 14 secondi con l'audio che continua: il
//       canale parte davvero e poi l'immagine si ferma, ancora ai «primi fotogrammi» dell'app; dato come «rottotv», con il peso di una TV)
//       «vafermo» (14 secondi di video buono e poi fermo con l'audio che continua, come «poifermo» ma subito: a ogni apertura il canale
//       va, e dopo un quarto di minuto l'immagine si ferma)
//       banco 4.1.29: finché c'è il file «tace-<canale>» il server non manda più niente su quel canale, tenendo aperti i collegamenti (anche in HLS)
//  hls: ok (lista in diretta che va avanti), corto / lungo (lista che non va più avanti: 8 o 12 secondi di video e poi fermo), muto, un numero,
//       «piano7» (la lista c'è subito e ogni pezzo comincia ad arrivare, ma il resto del pezzo solo 7 secondi dopo la prima richiesta della
//       lista: a chi chiede «c'è l'HLS?» il server dice di sì, e poi l'HLS è lento a partire), «vuoto» (lo stesso, ma il resto non arriva mai)
//       «tieni» (come «vuoto», finché la prova non scrive il file «via-<canale>»: da lì i pezzi arrivano interi, anche quelli già chiesti),
//       «pagina» (risponde bene, ma al posto della lista manda una pagina), «vuota» (risponde bene e non manda niente: zero byte)
//       «occupato6» (linea occupata: 458 per 6 secondi dalla prima richiesta di questo «giro», poi è «ok»)
//  un elenco ["rotto27","vivo"] = una voce per ogni apertura, l'ultima resta; si riparte dalla prima cambiando «giro»
import { readFileSync, existsSync } from 'node:fs';
const T0 = Date.now(), sec = () => (Date.now() / 1000).toFixed(1), millesimi = () => (Date.now() / 1000).toFixed(3); // i collegamenti si scrivono al millesimo: chi si chiude e chi si apre arrivano a pochi millesimi l'uno dall'altro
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
let aperti = 0, conta = 0; /* conta: ogni collegamento ha il suo numero (#), così si sa quale si chiude */ const ultima = {}, inizio = {};
const comeHls = {}, inizioHls = {}; // per canale: com'è l'HLS dell'ultima lista data, e quando è stata chiesta la prima lista di questa apertura
const PEZZI = 225; // vivo.ts tagliato a pezzi da 4 secondi
const VUOTI = (() => { const p = Buffer.alloc(188, 0xff); p[0] = 0x47; p[1] = 0x1f; p[2] = 0xff; p[3] = 0x10; return Buffer.concat(Array(690).fill(p)); })(); // 690 pacchetti TS vuoti (PID 0x1FFF), circa 130 kB: con il flusso fanno poco più di 2 Mbit/s

/** true = richiesta servita qui */
export function guidata(q, s, u) {
  const R = regole(); if (!R) return false;
  const pz = /\/vs-(\d+)-(\d+)\.ts$/.exec(u.pathname);
  if (pz) {
    const come = comeHls[pz[1]] || 'ok', d = readFileSync('vs' + String(+pz[2] % PEZZI).padStart(3, '0') + '.ts'), piano = /^piano(\d+)$/.exec(come);
    console.log('PEZZO', pz[1], pz[2], sec(), come === 'ok' ? '' : come); s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const via = () => existsSync('via-' + pz[1]); // «tieni»: la prova ha scritto il file, i pezzi possono arrivare
    if (come !== 'vuoto' && !piano && !(come === 'tieni' && !via())) { s.end(d); return true; }
    s.write(d.subarray(0, 188 * 5)); // l'inizio arriva subito
    if (come === 'tieni') { const it = setInterval(() => { if (s.destroyed) return clearInterval(it); if (via()) { clearInterval(it); s.end(d.subarray(188 * 5)); } }, 100); s.on('close', () => clearInterval(it)); }
    if (piano) { const t = setTimeout(() => s.end(d.subarray(188 * 5)), Math.max(0, (inizioHls[pz[1]] || 0) + 1000 * +piano[1] - Date.now())); s.on('close', () => clearTimeout(t)); }
    return true;
  }
  const m = /\/(\d+)(?:\.(ts|m3u8))?$/.exec(u.pathname); if (!m || !R[m[1]]) return false;
  const ch = m[1], hls = m[2] === 'm3u8', nome = ch + (hls ? '.m3u8' : '.ts'), ora = Date.now();
  if (hls) {
    let come = scelta(nome, R[ch].hls ?? '404', R.giro); const occ = /^occupato(\d+)$/.exec(come), segue = ora - (ultima[ch] || 0) < 6000; // la lista si rilegge ogni 4 secondi: non è un'apertura nuova
    if (occ) come = ora < (inizio[R.giro + nome + come] ||= ora) + 1000 * +occ[1] ? '458' : 'ok';
    if (existsSync('tace-' + ch)) come = 'muto'; // tace tutto il canale: anche la lista si apre e non arriva niente
    console.log(segue ? 'LISTA' : 'APRE', nome, sec(), come);
    if (/^\d+$/.test(come)) { s.writeHead(+come); s.end(); return true; }
    if (come === 'muto') { s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); s.flushHeaders(); s.on('close', () => console.log('MUTOCHIUSO', nome, sec())); return true; }
    if (come === 'pagina') { s.writeHead(200, { 'Content-Type': 'text/html' }); s.end('<!DOCTYPE html><html><body><p>Pagina finta al posto della lista</p></body></html>\n'); return true; }
    if (come === 'vuota') { s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl', 'Content-Length': 0 }); s.end(); return true; }
    ultima[ch] = ora; comeHls[ch] = come; if (!segue) inizioHls[ch] = ora;
    const diretta = come === 'ok' || come === 'vuoto' || come === 'tieni' || /^piano\d+$/.test(come);
    const quanti = come === 'corto' ? 2 : 6, n0 = diretta ? Math.floor((ora - T0) / 4000) : 0, l = ['#EXTM3U', '#EXT-X-VERSION:3', '#EXT-X-TARGETDURATION:4', '#EXT-X-MEDIA-SEQUENCE:' + n0, '#EXT-X-DISCONTINUITY-SEQUENCE:' + (n0 ? Math.floor((n0 - 1) / PEZZI) : 0)];
    for (let n = n0; n < n0 + quanti; n++) { if (n && n % PEZZI === 0) l.push('#EXT-X-DISCONTINUITY'); l.push('#EXTINF:4.000,', `vs-${ch}-${n}.ts`); }
    s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl', 'Cache-Control': 'no-cache' }); s.end(l.join('\n') + '\n'); return true;
  }
  const come = scelta(nome, R[ch].ts ?? 'vivo', R.giro); console.log('APRE', nome, sec(), come);
  if (/^\d+$/.test(come)) { s.writeHead(+come); s.end(); return true; }
  const num = '#' + ++conta; aperti++; console.log('COLLEGATI', aperti, '+' + nome, millesimi(), num);
  s.on('close', () => { aperti--; console.log('COLLEGATI', aperti, '-' + nome, millesimi(), num); });
  s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.flushHeaders();
  if (come === 'muto') return true;
  const tardi = /^tardi(\d+)$/.exec(come), chiude = /^chiude(\d+)$/.exec(come);
  const { d, at } = flusso(/^(lento|pesante)[58]$/.test(come) ? come + '.ts' : come === 'rotto27' || come === 'carica' ? 'rotto27.ts' : come === 'rottotv' ? 'rottotv.ts' : come === 'poifermo' ? 'poifermo.ts' : come === 'mossofermo' ? 'mossofermo.ts' : come === 'vafermo' ? 'vafermo.ts' : 'vivo.ts');
  const vivo = come === 'vivo' || come.startsWith('intoppo') || !!tardi || !!chiude, chiave = R.giro + nome + come, prima = come.startsWith('intoppo') ? (inizio[chiave] ||= ora) + 1000 * +come.slice(7) : 0;
  const parte = tardi ? ora + 1000 * +tardi[1] : 0; // «tardi»: ogni collegamento tace fino a qui
  const zitto = () => existsSync('tace-' + ch), tace = () => zitto() || (prima && Date.now() >= prima && Date.now() < prima + 27000) || Date.now() < parte;
  let k = vivo ? Math.floor((ora - T0) / 500) % (at.length - 700) : 0;
  const pesa = come === 'rottotv' || come === 'mossofermo'; // dopo ogni mezzo secondo di flusso, 130 kB di pacchetti vuoti: il lettore li butta, ma per l'app sono dati arrivati
  const manda = (n) => { const fine = Math.min(k + n, at.length - 1); if (fine > k && !pesa) s.write(d.subarray(at[k], at[fine])); if (pesa) for (let j = k; j < fine; j++) { s.write(d.subarray(at[j], at[j + 1])); s.write(VUOTI); } k = fine; };
  // subito 6 secondi di diretta; per i flussi con il buco abbastanza da avere in mano i fotogrammi dopo (il file intero per «rotto27», come rotto.ts
  // di fermo.py; 31 secondi per «rottotv»: le immagini dopo sono a 14 e a 28 secondi). «tardi» li manda quando smette di tacere
  const subito = come === 'rotto27' ? at.length : come === 'rottotv' || come === 'poifermo' || come === 'mossofermo' || come === 'vafermo' ? 62 : come === 'carica' ? 60 : vivo ? 12 : 28;
  if (chiude) { manda(2 * +chiude[1]); s.end(); return true; }
  let dato = !tardi; if (!tace()) manda(subito);
  const it = setInterval(() => { if (s.destroyed) return clearInterval(it); if (!tace()) { manda(dato ? 1 : subito); dato = true; } }, 500);
  s.on('close', () => clearInterval(it)); return true;
}

/** banco 4.1.29: i film. Come i canali, ogni collegamento si scrive quando si apre e quando si chiude (COLLEGATI), e il server li manda un po'
 *  alla volta: 3 MB subito e poi 300 kB al secondo (il «wmv» 180: dura dieci minuti e deve essere ancora aperto quando si preme Home, prima era già
 *  arrivato tutto e la chiusura non si misurava), così finché si guarda il collegamento resta aperto. Il film «wmv» è in un formato che il
 *  lettore normale non apre e VLC sì (strano.wmv di file27.sh). true = richiesta servita qui */
export function filmata(q, s, u) {
  const m = /\/movie\/.*\/(\d+)\.(mp4|wmv)$/.exec(u.pathname); if (!m) return false;
  const nome = m[1] + '.' + m[2], d = readFileSync(m[2] === 'wmv' ? 'strano.wmv' : 'v.mp4'), r = /bytes=(\d+)-/.exec(q.headers.range || ''); let o = r ? Math.min(+r[1], d.length) : 0;
  console.log('APRE', nome, sec(), 'film'); const num = '#' + ++conta; aperti++; console.log('COLLEGATI', aperti, '+' + nome, millesimi(), num); s.on('close', () => { aperti--; console.log('COLLEGATI', aperti, '-' + nome, millesimi(), num); });
  s.writeHead(r ? 206 : 200, { 'Content-Type': m[2] === 'wmv' ? 'video/x-ms-wmv' : 'video/mp4', 'Accept-Ranges': 'bytes', 'Content-Length': d.length - o, ...(r ? { 'Content-Range': `bytes ${o}-${d.length - 1}/${d.length}` } : {}) });
  const manda = (n) => { s.write(d.subarray(o, Math.min(o + n, d.length))); o += n; }; manda(3e6);
  const it = setInterval(() => { if (s.destroyed) return clearInterval(it); if (o >= d.length) { clearInterval(it); return s.end(); } manda(m[2] === 'wmv' ? 45e3 : 75e3); }, 250); s.on('close', () => clearInterval(it)); return true;
}
