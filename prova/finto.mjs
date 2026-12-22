import http from 'node:http'; import { execSync } from 'node:child_process'; import { writeFileSync, readFileSync, existsSync } from 'node:fs';
const reg = JSON.parse(readFileSync(new URL('./reg.json', import.meta.url)));
reg.settings = { brand: 'Prova' }; reg.messages = []; reg.updMode = 'block';
const base = { 'o.ua': 'Prova', sdns: 'off', bgupd: 'off', force: 'off', privacy: 'skip', 'o.engLive': 'exo', 'o.liveFmt': 'ts', 'o.lockAdult': 'no' };
const rc = () => ({ ...base, ...(existsSync('rc.json') ? JSON.parse(readFileSync('rc.json')) : {}) });
const ver = () => Buffer.from(JSON.stringify(rc())).toString('base64').slice(-12); let sent = 0;
http.createServer((q, s) => { let b = ''; q.on('data', (d) => (b += d)); q.on('end', () => { const p = new URL(q.url, 'http://x').pathname; console.log(p, b.replace(/"secret":"[^"]*",?/, '').slice(0, 9000)); s.writeHead(200, { 'Content-Type': 'application/json' });
  const lk = existsSync('lock.json'); if (p.endsWith('/register')) return s.end(JSON.stringify({ ...reg, rc: rc(), rcv: ver(), ...(lk ? { status: 'maintenance', maintMsg: 'Aggiornamento obbligatorio', updLock: { version: '9.9.9' }, updMode: 'auto' } : {}) }));
  if (p.endsWith('/heartbeat')) { const o = { ok: true, mt: lk ? 1 : 0, rc: JSON.stringify(rc()), rcv: ver() }; if (existsSync('cmd.json')) o.cmds = JSON.parse(readFileSync('cmd.json')); return s.end(JSON.stringify(o)); }
  s.end('{"ok":true}'); }); }).listen(8807);
const cats = { live: [['1', 'Generali'], ['2', 'XXX Adulti'], ['3', 'Notte Rosa']], vod: [['11', 'Film Azione'], ['12', '+18 Film'], ['13', 'Erotici'], ['14', 'Horror VM18']], series: [['21', 'Serie TV'], ['22', 'Serie XXX']] };
const L = [[1, 'Canale Uno HD', '1'], [2, 'Canale Due', '1'], [3, 'Rosso Adulti Uno', '2'], [4, 'Rosso Adulti Due', '2'], [5, 'Nascosto Parola', '3'], [6, 'XXX Infiltrato', '1'], [7, 'Canale Fermo', '1'], [8, 'Canale Grande FHD', '1'], [9, 'Canale Grande HD', '1']];
if (process.env.CASI === 'blocchi') L.splice(0, L.length, [2, 'Canale Due', '1'], [11, 'Canale Muto', '1'], [31, 'Canale Salta FHD', '1'], [32, 'Canale Salta HD', '1'], [12, 'Canale Rifiuta', '1']);
if (process.env.CASI === 'vero') L.splice(0, L.length, [2, 'Canale Due', '1'], [41, 'Canale Chiude', '1'], [42, 'Canale Occupato', '1'], [43, 'Canale Muto', '1']);
if (process.env.CASI === 'opzioni') L.splice(0, L.length, [2, 'Canale Due', '1'], [13, 'Canale Cade', '1']);
if (process.env.CASI === 'modi') L.splice(0, L.length, [2, 'Canale Due', '1'], [11, 'Canale Muto', '1'], [12, 'Canale Rifiuta', '1'], [13, 'Canale Cade', '1']);
const V = [[101, 'Azione Pura (2024)', '11'], [102, 'Film Riservato Uno', '12'], [103, 'Film Riservato Due', '12'], [104, 'Brazzers Infiltrato', '11'], [105, 'xXx (2002)', '11'], [106, 'Notte Calda', '13'], [107, 'Paura', '14']];
const S = [[201, 'Serie Normale', '21'], [202, 'Serie Riservata', '22']];
http.createServer((q, s) => { const u = new URL(q.url, 'http://x'), a = u.searchParams.get('action'), J = (o) => { s.writeHead(200, { 'Content-Type': 'application/json' }); s.end(JSON.stringify(o)); };
  if (u.pathname.endsWith('player_api.php')) { if (!a) return J({ user_info: { auth: 1, status: 'Active', exp_date: '4070908800', active_cons: '0', max_connections: '1' }, server_info: {} });
    const C = { get_live_categories: 'live', get_vod_categories: 'vod', get_series_categories: 'series' }[a]; if (C) return J(cats[C].map(([i, n]) => ({ category_id: i, category_name: n })));
    if (a === 'get_live_streams') return J(L.map(([i, n, c]) => ({ num: i, stream_id: i, name: n, category_id: c })));
    if (a === 'get_vod_streams') return J(V.map(([i, n, c]) => ({ num: i, stream_id: i, name: n, category_id: c, container_extension: 'mp4', added: String(i), stream_icon: 'http://10.0.2.2:8808/loc/' + i + '.png' })));
    if (a === 'get_series') return J(S.map(([i, n, c]) => ({ series_id: i, name: n, category_id: c, cover: 'http://10.0.2.2:8808/loc/' + i + '.png' })));
    if (a === 'get_series_info') return J({ info: {}, episodes: { 1: [1, 2].map((n) => ({ id: String(900 + n), episode_num: n, title: 'Episodio ' + n, container_extension: 'mp4', season: 1 })) } });
    if (a === 'get_short_epg' && existsSync('lenta.txt')) { console.log('GUIDA lenta'); return setTimeout(() => J({ epg_listings: [] }), 20000); } // ingresso del fornitore lento, come nelle partite
    return J({ info: {} }); }
  if (u.pathname.startsWith('/loc/')) { console.log('FOTO', u.pathname, q.headers['user-agent']); s.writeHead(200, { 'Content-Type': 'image/png' }); return s.end(readFileSync('loc.png')); }
  if (process.env.CASI === 'modi' && u.pathname.split('/').pop().split('.')[0] === '2') { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.write(readFileSync('v.ts')); return; }
  // gruppo «fermo»: l'HLS di «Canale Due» va (lista e pezzi veri); quello degli altri canali no
  if (process.env.CASI === 'fermo' && /\/2\.m3u8$/.test(u.pathname)) { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); return s.end(readFileSync('h.m3u8')); }
  if (process.env.CASI === 'fermo' && /\/hs\d+\.ts$/.test(u.pathname)) { s.writeHead(200, { 'Content-Type': 'video/mp2t' }); return s.end(readFileSync(u.pathname.split('/').pop())); }
  if (process.env.CASI === 'opzioni' && /\.m3u8$/.test(u.pathname)) { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); return s.end(readFileSync('h.m3u8')); }
  if (process.env.CASI === 'opzioni' && /\/hs\d+\.ts$/.test(u.pathname)) { s.writeHead(200, { 'Content-Type': 'video/mp2t' }); return s.end(readFileSync(u.pathname.split('/').pop())); }
  const f = /\/live\/|\/\d+(\.ts)?$/.test(u.pathname) && !/mp4$/.test(u.pathname) ? 'v.ts' : 'v.mp4'; console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1));
  const ch = u.pathname.split('/').pop().split('.')[0];
  if (process.env.CASI === 'lento' && f === 'v.mp4') { // film che arriva più piano di quanto si guarda: 8 secondi subito, poi 0,8 secondi di film al secondo (un pezzetto ogni quarto di secondo, come un server vero)
    const d = readFileSync('lungo.mp4'), r = /bytes=(\d+)-/.exec(q.headers.range || ''), from = r ? +r[1] : 0, sec = d.length / 600, step = Math.floor(sec * 0.8 / 4); let o = Math.min(d.length, from + Math.floor(sec * 8));
    s.writeHead(r ? 206 : 200, { 'Content-Type': 'video/mp4', 'Accept-Ranges': 'bytes', 'Content-Length': d.length - from, ...(r ? { 'Content-Range': `bytes ${from}-${d.length - 1}/${d.length}` } : {}) });
    s.write(d.subarray(from, o));
    const it = setInterval(() => { if (o >= d.length || s.destroyed) { clearInterval(it); return s.end(); } s.write(d.subarray(o, Math.min(o + step, d.length))); o += step; }, 250); q.on('close', () => clearInterval(it)); return; }
  if (process.env.CASI === 'vero' && f === 'v.ts') { // 41 = il server chiude ogni 12 s; 42 = «occupato» (503) per i primi 20 s; 43 = la prima volta tace dopo 20 s
    if (/m3u8$/.test(u.pathname)) { s.writeHead(404); return s.end(); }
    globalThis.vv = globalThis.vv || {}; let st = vv[ch]; if (!st || Date.now() - st.last > 90000) st = vv[ch] = { n: 0, t0: Date.now() }; st.n++; st.last = Date.now();
    if (ch === '42' && Date.now() - st.t0 < 20000) { s.writeHead(503); return s.end(); }
    const v = readFileSync('v.ts'), step = Math.floor(v.length / 120 / 188) * 188; let o = step * (Math.floor((Date.now() - st.t0) / 1000) % 100), sec = 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const it = setInterval(() => { sec++; st.last = Date.now(); if (s.destroyed) return clearInterval(it); if (ch === '41' && sec > 12) { clearInterval(it); return s.end(); } if (ch === '43' && st.n === 1 && sec > 20) return; const n = sec === 1 ? 2 : 1; s.write(v.subarray(o, o + step * n)); o += step * n; if (o >= v.length) o = 0; }, 1000); q.on('close', () => clearInterval(it)); return; }
  if (process.env.CASI === 'blocchi' && ch === '32' && existsSync('morta.txt')) { if (readFileSync('morta.txt', 'utf8') === '404') { s.writeHead(404); return s.end(); } s.writeHead(200, { 'Content-Type': 'video/mp2t' }); return; } // la versione HD e' morta: 404, oppure muta
  if (process.env.CASI === 'blocchi' && f === 'v.ts' && ch !== '12') { // velocita vera; 11 = la prima volta tace dopo 20 s; 31 = tace 9 s ogni 15
    globalThis.volte = globalThis.volte || {}; const k = volte[ch] = (volte[ch] || 0) + 1, v = readFileSync('v.ts'), step = Math.floor(v.length / 120 / 188) * 188; let o = 0, sec = 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const it = setInterval(() => { sec++; if (o >= v.length || s.destroyed) { clearInterval(it); return s.end(); } if (ch === '11' && k === 1 && sec > 20) return; if (ch === '31' && sec % 35 >= 15) return; const n = sec === 1 ? 4 : 1; s.write(v.subarray(o, o + step * n)); o += step * n; }, 1000); q.on('close', () => clearInterval(it)); return; }
  if (process.env.CASI === 'livelli' && f === 'v.ts') { // velocita vera: un secondo di video al secondo
    const v = readFileSync('v.ts'), step = Math.floor(v.length / 120 / 188) * 188; let o = 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const it = setInterval(() => { if (o >= v.length || s.destroyed) { clearInterval(it); return s.end(); } s.write(v.subarray(o, o + step)); o += step; }, 1000); q.on('close', () => clearInterval(it)); return; }
  if (ch === '12') { s.writeHead(451); return s.end(); }
  if (ch === '13' && existsSync('cade.txt') && readFileSync('cade.txt', 'utf8') === '0') { s.writeHead(512); return s.end(); }
  if (ch === '13' && existsSync('cade.txt')) { // va a velocita vera, poi il server lo rifiuta
    globalThis.giri = globalThis.giri || { t: Date.now() }; const dopo = existsSync('dopo.txt') ? readFileSync('dopo.txt', 'utf8') : 'zero';
    const v = readFileSync(dopo === 'altro' ? 'altro.ts' : 'v.ts'), step = Math.floor(v.length / 120 / 188) * 188; let o = dopo === 'segue' ? step * (Math.floor((Date.now() - giri.t) / 1000) % 60) : dopo === 'meta' ? step * 50 : 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' }); let primo = true;
    const it = setInterval(() => { if (!existsSync('cade.txt') || readFileSync('cade.txt', 'utf8') === '0' || o > v.length) { clearInterval(it); return s.destroy(); } const n = primo ? 4 : 1; primo = false; s.write(v.subarray(o, o + step * n)); o += step * n; }, 1000); return; }
  if (ch === '11' && existsSync('muto.txt') && readFileSync('muto.txt', 'utf8') === '1') { writeFileSync('muto.txt', '2'); const v = readFileSync('v.ts'); s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.write(v.subarray(0, Math.floor(v.length / 15 / 188) * 188)); return; } // 8 s di video, poi silenzio
  if (ch === '11') { s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.write(readFileSync('v.ts')); return; }
  const d = readFileSync(f === 'v.ts' && /\/7(\.\w+)?$/.test(u.pathname) ? 'fermo.ts' : f), r = /bytes=(\d+)-/.exec(q.headers.range || ''); const from = r ? +r[1] : 0; s.writeHead(r ? 206 : 200, { 'Content-Type': f === 'v.ts' ? 'video/mp2t' : 'video/mp4', 'Accept-Ranges': 'bytes', 'Content-Length': d.length - from, ...(r ? { 'Content-Range': `bytes ${from}-${d.length - 1}/${d.length}` } : {}) }); s.end(d.subarray(from));
}).listen(8808, () => console.log('pronto'));
