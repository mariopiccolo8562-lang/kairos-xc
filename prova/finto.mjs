import http from 'node:http'; import { execSync } from 'node:child_process'; import { writeFileSync, readFileSync, existsSync, unlinkSync } from 'node:fs'; import { createHash as impronta } from 'node:crypto'; import { guidata, filmata } from './guidati.mjs';
const reg = JSON.parse(readFileSync(new URL('./reg.json', import.meta.url)));
reg.settings = { brand: 'Prova' }; reg.messages = []; reg.updMode = 'block';
// banco 4.1.31: con «finto31» la lista sta su un nome vero (l'operatore finto ne cambia l'indirizzo); regs.json = le regole che il pannello manda
if (process.env.CASI === 'finto31') reg.playlists = reg.playlists.map((x) => ({ ...x, host: 'http://203-0-113-10.sslip.io:8808' }));
const regs = () => { try { return { reg: JSON.parse(readFileSync('regs.json', 'utf8')) }; } catch { return {}; } };
const base = { 'o.ua': 'Prova', sdns: 'off', bgupd: 'off', force: 'off', privacy: 'skip', 'o.engLive': 'exo', 'o.liveFmt': 'ts', 'o.lockAdult': 'no' };
const rc = () => ({ ...base, ...(existsSync('rc.json') ? JSON.parse(readFileSync('rc.json')) : {}) });
// lock.json = {} : blocco subito, come prima. { "v": "4.1.27", "attesa": 1 } = come il pannello vero (updLockFor, watchingNow): mai mentre si
// guarda a schermo intero, e finisce da solo quando l'app dice la versione nuova. È la regola del pannello di oggi, copiata
// pari pari (XC_PLAYER_SCREENS: «player», «vlc» e, dal 20 dicembre 2026, «playerover», lo schermo intero aperto dal riquadro)
const num = (v) => { const m = /(\d+)\.(\d+)\.(\d+)/.exec(v || ''); return m ? m[1] * 1e4 + m[2] * 100 + +m[3] : 0; }; let battito = { w: false, t: 0 };
const blocco = (b) => { if (!existsSync('lock.json')) return null; let o = {}; try { o = JSON.parse(readFileSync('lock.json', 'utf8')); } catch {} if (!o.v) return { v: '9.9.9' };
  if (num(b.ver) >= num(o.v) || (o.attesa && battito.w && Date.now() - battito.t < 90e3)) return null; return { v: o.v, pl: [] }; };
const obbligo = (b) => { try { const o = JSON.parse(readFileSync('lock.json', 'utf8')); return o.v && num(b.ver) < num(o.v) ? o : null; } catch { return null; } };
// banco 4.1.29 (uscita, posto, piena, vlcrete, interviene, tvspenta): il pannello finto scrive ogni richiesta con l'ora, in righe che si leggono
// da sole: BATT (battito; con vis:false è il saluto dell'uscita), CHIEDE («posso guardare?») e LEGGE (lettura dello stato), con «sid» e «sq»
// dell'app. Mai il codice della TV né il segreto. Con pannello.json la prova decide che cosa risponde: { "no": "scritta" } = il posto è occupato
// (stessa risposta del pannello vero: 200, ok:false, error), { "errore": 503 } = il pannello non ce la fa. Senza il file dice sempre sì
const N5 = /^nero5/.test(process.env.CASI || ''); // giro del 29 dicembre sera, «cinque secondi di nero»: stessi registri della 4.1.29, canali suoi
const G29 = N5 || /^(uscita|posto|piena|vlcrete|interviene|tvspenta|finto31|regole31|peso31|pezzi34|lunga38|chiude39|giga|gigab|gigac|gigad)$/.test(process.env.CASI || '');
const pann = () => { try { return JSON.parse(readFileSync('pannello.json', 'utf8')); } catch { return {}; } };
const conta29 = (p, B, o) => { const che = p.endsWith('/heartbeat') ? 'BATT' : p.endsWith('/stream') ? 'CHIEDE' : p.endsWith('/register') ? 'LEGGE' : ''; if (!G29 || !che) return;
  console.log(che, (Date.now() / 1000).toFixed(3), JSON.stringify({ sid: B.sid ?? '', sq: B.sq ?? 0, vis: B.vis ?? null, state: B.state ?? '', screen: B.screen ?? '', ch: B.ch || B.title || '', stuck: B.stats?.stuck ?? 0, rcv: B.rcv ?? '', ...o })); };
// secondo controllo del 29 dicembre: nel pannello vero (playerStream di worker.js) il sì a «posso guardare?» segna SUBITO la TV «in visione», senza
// aspettare un battito. Il pannello finto prima lo ignorava, e una TV ferma dietro una scritta sembrava fuori mentre nel pannello vero risultava
// «sta guardando». PRESENZA = che cosa si vede nel pannello, scritto ogni volta che cambia, con le stesse regole: chi ha già salutato con quel
// «sid», o una richiesta partita prima dell'ultima arrivata, non conta (tardivo); un saluto di un'apertura vecchia non spegne quella nuova
let vista = { on: false, sid: '', sq: 0, t: 0 }; const usciti = new Set();
const presenza29 = (p, B, no) => { const che = p.endsWith('/stream') ? 'CHIEDE' : p.endsWith('/heartbeat') ? 'BATT' : ''; if (!G29 || !che || no) return; const t = Date.now(), via = B.vis === false, sid = B.sid || '', sq = +B.sq || 0;
  if (sid && !via && (usciti.has(sid) || (sid === vista.sid && sq < vista.sq && t - vista.t < 60e3))) return; if (sid && via && vista.sid && vista.sid !== sid && t - vista.t < 90e3) return; if (sid && via) usciti.add(sid);
  const on = !via && (che === 'CHIEDE' || (!!B.state && B.state !== 'idle')); if (on !== vista.on) console.log('PRESENZA', (t / 1000).toFixed(3), on ? 'si' : 'no', che); vista = { on, sid, sq, t }; };
const ver = () => G29 ? impronta('sha1').update(JSON.stringify(rc())).digest('hex').slice(0, 12) : Buffer.from(JSON.stringify(rc())).toString('base64').slice(-12); let sent = 0;
// solo «aggiorna»: il pannello finto controlla il segreto della TV come quello vero (register e /api/player/rekey di worker.js): il primo che
// arriva si lega, uno diverso trova «locked», il cambio si fa una volta sola. Se l'app perde quello che ha cifrato, qui la TV resta fuori.
// «ricollega» = il pulsante «Ricollega» del pannello (serve quando la prova disinstalla l'app). Nel registro mai i segreti, solo l'esito
const segreti = new Map(); const buono = (x) => /^[A-Za-z0-9_-]{32,100}$/.test(x || '');
const guardia = (p, b) => { if (process.env.CASI !== 'aggiorna' || !/\/(register|rekey)$/.test(p)) return null; if (existsSync('ricollega')) { segreti.clear(); unlinkSync('ricollega'); }
  let B = {}; try { B = JSON.parse(b); } catch {} const d = segreti.get(B.code), esito = (e, c, o) => { console.log('SEGRETO', e, B.ver || ''); return c === 200 && !o ? null : { c, o }; };
  if (p.endsWith('/register')) { if (!buono(B.secret)) return esito('non-valido', 400, { error: 'Segreto non valido' }); if (!d) { segreti.set(B.code, { s: B.secret, r: 0 }); return esito('legata', 200); } return d.s === B.secret ? esito('ok', 200) : esito('BLOCCATA', 403, { status: 'locked' }); }
  if (!buono(B.secret) || !buono(B.newSecret) || B.secret === B.newSecret) return esito('cambio-non-valido', 400, { error: 'Segreto non valido' });
  if (d && d.s === B.newSecret) return esito('cambio-gia-fatto', 200, { ok: true, already: true }); if (!d || d.s !== B.secret || d.r) return esito('CAMBIO-RIFIUTATO', 403, { error: 'no' }); d.s = B.newSecret; d.r = 1; return esito('cambiato', 200, { ok: true }); };
// banco 4.1.27 «l'app lo dice» (i gruppi «segnale», «segnale4», «segnale5» e, dal giro con il codice di 9d071f2, «zapfermi»): per ogni battito una riga con i numeri dei blocchi che l'app dice («-» = quel campo nel
// battito non c'è), i nomi dei campi di «stats» e quelli di fuori. E la regola con cui il pannello vero scrive un blocco nel suo registro
// (stallDelta e stallLogRow di worker.js, copiate pari pari): se «stallsVis» sale rispetto al battito di prima, a non più di dieci minuti, è
// un blocco visto dal cliente, sul canale del battito di prima. Un battito senza «stats» lascia i numeri di prima, come nel pannello vero.
// Nelle righe solo nomi di canali finti e numeri: mai il codice della TV
const stallDelta = (old, f, t) => { if (!old || !f || f.state === 'idle' || f.stalls_h === undefined) return null; const gap = t - (+old.t || 0); if (!(gap >= 0 && gap <= 10 * 60e3)) return null;
  const vis = +(f.stalls_vis ?? -1); if (vis >= 0) { const was = +(old.stalls_vis ?? -1); if (was < 0) return null; const n = vis - was; return n > 0 ? { n: Math.min(n, 20), seen: 1 } : null; }
  const n = (+f.stalls_h || 0) - (+old.stalls_h || 0); return n > 0 ? { n: Math.min(n, 20), seen: 0 } : null; };
let presenza = null;
const segnale = (B) => { if (!/^(segnale|zapfermi)/.test(process.env.CASI || '')) return; const st = B.stats && typeof B.stats === 'object' ? B.stats : null, t = Date.now(), v = (k) => (st && st[k] !== undefined ? String(st[k]).replace(/\s/g, '_') : '-');
  console.log('BATTITO', (t / 1000).toFixed(1), String(B.state || '-'), String(B.screen || '-'), JSON.stringify(String(B.ch || B.title || '')), 'vis=' + v('stallsVis'), 'own=' + v('stallsOwn'), 'left=' + v('stallsLeft'), 'h=' + v('stallsH'), 'campi=' + (st ? Object.keys(st).join(',') : ''), 'fuori=' + Object.keys(B).join(','));
  const f = { t, state: String(B.state || 'idle'), ch: String(B.ch || B.title || ''), ...(st ? { stalls_h: Math.round(+(st.stallsH !== undefined ? st.stallsH : st.stalls10) || 0), stalls_vis: st.stallsVis !== undefined ? Math.round(+st.stallsVis || 0) : -1 } : {}) };
  const sd = stallDelta(presenza, f, t); if (sd) console.log('REGISTRO', (t / 1000).toFixed(1), 'visto=' + sd.seen, 'n=' + sd.n, JSON.stringify((presenza.state !== 'idle' && presenza.ch ? presenza : f).ch));
  presenza = { ...(presenza || {}), ...f }; };
http.createServer((q, s) => { let b = ''; q.on('data', (d) => (b += d)); q.on('end', () => { const p = new URL(q.url, 'http://x').pathname; console.log(p, b.replace(/"(secret|newSecret)":"[^"]*",?/g, '').slice(0, 9000)); const g = guardia(p, b); if (g) { s.writeHead(g.c, { 'Content-Type': 'application/json' }); return s.end(JSON.stringify(g.o)); }
  let B = {}; try { B = JSON.parse(b); } catch {} const pn = G29 ? pann() : {}; conta29(p, B, pn.errore ? { esito: pn.errore } : p.endsWith('/stream') ? { esito: pn.no ? 'no' : 'si' } : {});
  if (pn.errore) { s.writeHead(pn.errore, { 'Content-Type': 'application/json' }); return s.end('{}'); }
  presenza29(p, B, p.endsWith('/stream') && pn.no);
  s.writeHead(200, { 'Content-Type': 'application/json' }); if (G29 && p.endsWith('/stream')) return s.end(JSON.stringify(pn.no ? { ok: false, error: pn.no, max: 1, busy: 1 } : { ok: true, max: 1 }));
  if (p.endsWith('/heartbeat')) segnale(B); if (p.endsWith('/heartbeat')) battito = { w: !!B.state && B.state !== 'idle' && ['player', 'playerover', 'vlc'].includes(String(B.screen || '').toLowerCase()), t: Date.now() };
  const lk = blocco(B), ob = obbligo(B); if (existsSync('lock.json')) console.log('BLOCCO', p, lk ? lk.v : 'no', B.ver || '', B.state || '', B.screen || '');
  if (p.endsWith('/register')) return s.end(JSON.stringify({ ...reg, ...regs(), ...(ob ? { updMode: 'auto' } : {}), rc: rc(), rcv: ver(), ...(lk ? { status: 'maintenance', maintMsg: 'Aggiornamento obbligatorio', updLock: { version: lk.v }, updMode: 'auto', ...(lk.pl ? { playlists: [] } : {}) } : {}) }));
  if (p.endsWith('/heartbeat')) { const o = { ok: true, ...regs(), mt: lk ? 1 : 0, rc: JSON.stringify(rc()), rcv: ver(), ...(ob ? { um: 'auto', upd: ob.t || 1 } : {}) }; if (existsSync('cmd.json')) o.cmds = JSON.parse(readFileSync('cmd.json')); return s.end(JSON.stringify(o)); }
  s.end('{"ok":true}'); }); }).listen(8807);
// indirizzo dei download finto (solo https, come vuole l'app): certificato fatto al momento, valido solo sulla TV simulata
if (existsSync('dl.key')) { const { createServer } = await import('node:https'); const { createHash } = await import('node:crypto');
  createServer({ key: readFileSync('dl.key'), cert: readFileSync('dl.crt') }, (q, s) => { console.log('SCARICO', q.url, (Date.now() / 1000).toFixed(1));
    const a = readFileSync('nuova.apk'); if (q.url.startsWith('/get/xc.json')) { const v = readFileSync('nuova.txt', 'utf8').trim(); s.writeHead(200, { 'Content-Type': 'application/json' }); return s.end(JSON.stringify({ version: v, versionCode: num(v), url: 'https://download.example:8809/get/xc.apk', sha256: createHash('sha256').update(a).digest('hex'), size: a.length })); }
    if (q.url.startsWith('/get/xc.apk')) { if (existsSync('rotto.txt')) { s.writeHead(404); return s.end(); } s.writeHead(200, { 'Content-Type': 'application/vnd.android.package-archive', 'Content-Length': a.length });
      if (!existsSync('lento.txt')) return s.end(a); let i = 0; const t = setInterval(() => { if (i >= a.length) { clearInterval(t); return s.end(); } s.write(a.subarray(i, i += 3e6)); }, 6000); s.on('close', () => clearInterval(t)); return; } s.writeHead(404); s.end(); }).listen(8809); }
const cats = { live: [['1', 'Generali'], ['2', 'XXX Adulti'], ['3', 'Notte Rosa']], vod: [['11', 'Film Azione'], ['12', '+18 Film'], ['13', 'Erotici'], ['14', 'Horror VM18']], series: [['21', 'Serie TV'], ['22', 'Serie XXX']] };
const L = [[1, 'Canale Uno HD', '1'], [2, 'Canale Due', '1'], [3, 'Rosso Adulti Uno', '2'], [4, 'Rosso Adulti Due', '2'], [5, 'Nascosto Parola', '3'], [6, 'XXX Infiltrato', '1'], [7, 'Canale Fermo', '1'], [8, 'Canale Grande FHD', '1'], [9, 'Canale Grande HD', '1']];
if (process.env.CASI === 'blocchi') L.splice(0, L.length, [2, 'Canale Due', '1'], [11, 'Canale Muto', '1'], [31, 'Canale Salta FHD', '1'], [32, 'Canale Salta HD', '1'], [12, 'Canale Rifiuta', '1']);
if (process.env.CASI === 'vero') L.splice(0, L.length, [2, 'Canale Due', '1'], [41, 'Canale Chiude', '1'], [42, 'Canale Occupato', '1'], [43, 'Canale Muto', '1']);
if (process.env.CASI === 'opzioni') L.splice(0, L.length, [2, 'Canale Due', '1'], [13, 'Canale Cade', '1']);
if (process.env.CASI === 'modi') L.splice(0, L.length, [2, 'Canale Due', '1'], [11, 'Canale Muto', '1'], [12, 'Canale Rifiuta', '1'], [13, 'Canale Cade', '1']);
// banco 4.1.27: canali guidati da regole.json (guidati.mjs)
const G27 = {
  lenti: [[50, 'Canale Vivo', '1'], [51, 'Lento5 buono', '1'], [52, 'Lento5 manca', '1'], [53, 'Lento5 vieta', '1'], [54, 'Lento5 muto', '1'], [55, 'Lento8 buono', '3'], [56, 'Lento8 manca', '3'], [57, 'Lento8 vieta', '3'], [58, 'Lento8 muto', '3']],
  lentitv: [[50, 'Canale Vivo', '1'], [151, 'Tv5 buono', '1'], [152, 'Tv5 manca', '1'], [153, 'Tv5 vieta', '1'], [154, 'Tv5 muto', '1'], [155, 'Tv8 buono', '3'], [156, 'Tv8 manca', '3'], [157, 'Tv8 vieta', '3'], [158, 'Tv8 muto', '3']],
  ritorno2: [[50, 'Canale Vivo', '1'], [61, 'Torna quattro', '1'], [62, 'Torna tre', '1'], [63, 'Torna corto', '1'], [64, 'Torna lungo', '1'], [65, 'Stallo inizio', '3'], [66, 'Stallo dopo', '3'], [67, 'Resta a caricare', '3']],
  ante2: [[50, 'Canale Vivo', '1'], [71, 'Ante formato', '1'], [72, 'Ante lettura', '1'], [73, 'Ante fermo', '1']],
  zapping: [[50, 'Canale Vivo', '1'], [81, 'Zap Uno', '1'], [82, 'Zap Due', '1'], [83, 'Zap Fermo', '1'], [84, 'Zap Tre', '1'], [85, 'Zap Manca', '1'], [86, 'Zap Quattro', '1'], [87, 'Zap Lento', '1']],
  // giro del 28 dicembre: visioni corte, server lento con tutti e due i formati, cambi veloci sui canali fermi (l'ordine di «zapfermi» conta: è quello dei tasti su e giù)
  corte: [[50, 'Canale Vivo', '1'], [111, 'Corte fermo', '1'], [112, 'Corte lento', '1'], [113, 'Corte guasto', '1']],
  lentidue: [[50, 'Canale Vivo', '1'], [121, 'Due fermo', '1'], [122, 'Due nero', '1']],
  zapfermi: [[50, 'Canale Vivo', '1'], [91, 'Zf Fermo uno', '1'], [92, 'Zf Taglia', '1'], [93, 'Zf Fermo due', '1'], [94, 'Zf Buono uno', '1'], [95, 'Zf Fermo manca', '1'], [96, 'Zf Buono due', '1'], [97, 'Zf Lento', '1'], [98, 'Zf Manca', '1'], [99, 'Zf Buono tre', '1']],
  // giro finale del 28 dicembre (e090155): il canale scelto non si può più aprire e quello di prima si ferma dietro la scritta. «Dietro tolto» sta
  // nella categoria «Notte Rosa», che la prova sposta nell'Area riservata a visione aperta (voce «x.areaCat» del pannello finto)
  dietro: [[50, 'Canale Vivo', '1'], [131, 'Dietro uno', '1'], [132, 'Dietro tolto', '3'], [133, 'Dietro dopo', '1']],
  // giro del 28 dicembre, «l'app lo dice» (codice di a5f214f): i canali «curato», «andato» e «fermo» hanno il TS che parte e poi si ferma
  // («mossofermo»); cambia l'HLS (segnale.py). L'ordine conta: i due «andato» hanno due canali buoni per parte, perché lì il cliente va via
  // con il tasto del telecomando mentre l'app sta passando all'HLS (e se il tasto va a vuoto si ripreme). I «bis» servono solo a rifare una
  // volta una scena non riuscita
  segnale: [[50, 'Canale Vivo', '1'], [161, 'Segnale buono uno', '1'], [162, 'Segnale andato', '1'], [163, 'Segnale buono due', '1'], [164, 'Segnale buono tre', '1'], [165, 'Segnale andato bis', '1'], [166, 'Segnale buono quattro', '1'], [167, 'Segnale buono cinque', '1'], [168, 'Segnale curato', '1'], [169, 'Segnale fermo', '1'], [170, 'Segnale curato bis', '1']],
};
G27.segnaleoff = G27.segnale; // la stessa scena con «x.fermo» spenta (segnaleoff.py)
// giro del 28 dicembre sera, «l'app lo dice» passo 4 (codice di 9d071f2), scena segnale4.py. L'ordine conta: i canali da cui si va via con
// il telecomando («nega», «poi», «errore», le versioni FHD) hanno un canale buono per parte. Le due versioni HD stanno in fondo: non si
// aprono mai a mano, ci arriva l'app da sola scendendo dalla FHD con lo stesso nome. I «bis» servono solo a rifare una volta una scena non riuscita
G27.segnale4 = [[50, 'Canale Vivo', '1'], [201, 'Quattro nega', '1'], [202, 'Quattro buono uno', '1'], [203, 'Quattro nega bis', '1'], [204, 'Quattro buono due', '1'], [205, 'Quattro poi', '1'], [206, 'Quattro buono tre', '1'],
  [207, 'Quattro poi bis', '1'], [208, 'Quattro buono quattro', '1'], [209, 'Quattro errore', '1'], [210, 'Quattro buono cinque', '1'], [211, 'Quattro errore bis', '1'], [212, 'Quattro buono sei', '1'], [213, 'Quattro pausa', '1'],
  [214, 'Quattro pausa bis', '1'], [215, 'Quattro buono sette', '1'], [216, 'Quattro versione FHD', '1'], [217, 'Quattro buono otto', '1'], [218, 'Quattro copia FHD', '1'], [219, 'Quattro buono nove', '1'], [220, 'Quattro pagina', '1'],
  [221, 'Quattro sparito', '1'], [222, 'Quattro vuota', '1'], [223, 'Quattro tace', '1'], [224, 'Quattro buono dieci', '1'], [225, 'Quattro versione HD', '1'], [226, 'Quattro copia HD', '1']];
// giro del 28 dicembre notte, «l'app lo dice» passo 5 (codice di 4b3cf95), scena segnale5.py: stessa regola, ogni canale da cui si va via con
// il telecomando ha subito prima un canale buono. Gli ultimi quattro servono solo agli appunti della domanda (si esce con «indietro»)
G27.segnale5 = [[50, 'Canale Vivo', '1'], [301, 'Cinque rifiuta', '1'], [302, 'Cinque buono uno', '1'], [303, 'Cinque rifiuta bis', '1'], [304, 'Cinque buono due', '1'], [305, 'Cinque tace', '1'], [306, 'Cinque buono tre', '1'],
  [307, 'Cinque tace bis', '1'], [308, 'Cinque buono quattro', '1'], [309, 'Cinque piano', '1'], [310, 'Cinque buono cinque', '1'], [311, 'Cinque piano bis', '1'], [312, 'Cinque buono sei', '1'], [313, 'Cinque lascia', '1'],
  [314, 'Cinque buono sette', '1'], [315, 'Cinque lascia bis', '1'], [316, 'Cinque buono otto', '1'], [317, 'Cinque tardi', '1'], [318, 'Cinque buono nove', '1'], [319, 'Cinque tardi bis', '1'], [320, 'Cinque chiede', '1'],
  [321, 'Cinque legge', '1'], [322, 'Cinque occupato', '1'], [323, 'Cinque guasto', '1'], [324, 'Cinque buono dieci', '1']];
// giro del 29 dicembre, «Formato HLS» acceso e l'HLS che non si apre (scena hlsno.py)
G27.hlsno = [[50, 'Canale Vivo', '1'], [401, 'Hls manca', '1'], [402, 'Hls vieta', '1'], [403, 'Hls muto', '1'], [404, 'Hls buono', '1'], [405, 'Hls occupato', '1'], [406, 'Hls svelto', '1'], [407, 'Hls spento', '1'], [408, 'Hls rifiuta', '1'], [409, 'Hls pieno', '1'], [410, 'Hls assente', '1']];
// giro del 29 dicembre, XC 4.1.29: uscita, posto occupato, linea piena, VLC, impostazioni durante la visione, TV spenta (stessi canali per tutti)
if (G29) G27[process.env.CASI] = [[50, 'Canale Vivo', '1'], [501, 'Canale Secondo', '1'], [502, 'Canale Tardi', '1'], [503, 'Canale Pieno', '1']];
// giro del 29 dicembre sera, «cinque secondi di nero» (nero5, nero5ante, nero5due, nero5scorta, nero5casi): che cosa fa ogni canale è scritto in comuni5.py
if (N5) G27[process.env.CASI] = [[50, 'Canale Vivo', '1'], ...['uno', 'due', 'tre', 'quattro', 'coda', 'grosso', 'goccia', 'lungo', 'tardi', 'solo', 'doppio', 'ritorna', 'cambia', 'esce', 'allarga', 'spento', 'assente', 'scorta', 'riserva', 'pieno', 'piano', 'lento', 'linea', 'vieta', 'manca', 'rifiuta', 'conta'].map((n, i) => [601 + i, 'Nero ' + n, '1'])];
// 31 dicembre, XC 4.1.38 «Lista ridotta» (ridotta.py)
if (process.env.CASI === 'ridotta') { cats.live = [['1', 'SPORT FHD'], ['2', 'CINEMA'], ['3', 'Sport'], ['4', 'Sport HD'], ['5', 'EVENTI'], ['6', 'SPORT +1']];
  G27.ridotta = [[611, 'Sport Uno FHD', '1'], [612, 'Sport Due FHD', '1'], [613, 'Cinema Uno HD', '2'], [614, 'Cinema Uno FHD', '2'], [615, 'Cinema Uno +1 HD', '2'], [616, 'Sport Uno', '3'], [617, 'Sport Tre', '3'], [618, 'Sport Uno HD', '4'], [619, 'Sport Due 4K', '4'],
    [620, 'Evento', '5'], [621, 'Evento', '5'], [622, 'Evento', '5'], [623, 'Evento', '5'], [624, 'Sport Uno +1', '6']]; }
if (G27[process.env.CASI]) L.splice(0, L.length, ...G27[process.env.CASI]);
// lunga38: una lista grande come quelle vere (seimila canali, ognuno in tre qualità), per la memoria della «lista ridotta»
if (['lunga38', 'giga', 'gigab', 'gigac', 'gigad'].includes(process.env.CASI)) for (let i = 0; i < 6000; i++) L.push([2000 + i, 'Rete ' + (1 + Math.floor(i / 3)) + ['', ' HD', ' FHD'][i % 3], i % 2 ? '1' : '3']);
const V = [[101, 'Azione Pura (2024)', '11'], [102, 'Film Riservato Uno', '12'], [103, 'Film Riservato Due', '12'], [104, 'Brazzers Infiltrato', '11'], [105, 'xXx (2002)', '11'], [106, 'Notte Calda', '13'], [107, 'Paura', '14']]; if (process.env.CASI === 'cerca41') V.push([301, 'Il Signore degli Anelli (2001)', '11'], [302, 'Città Violenta (1970)', '11'], [303, 'Anelli di Fumo (2019)', '11']); if (G29) V.push([108, 'Film Strano (2020)', '11', 'wmv']);
const S = [[201, 'Serie Normale', '21'], [202, 'Serie Riservata', '22']];
// 31 dicembre, XC 4.1.38 «film e serie si riparano da soli» (film38.py): 131, 136 e 922 = il server dice sempre «no» (453); 134 = «no» (403) nei primi
// due secondi e mezzo; 133 = stesso titolo ma un altro film (altro anno): non si deve aprire mai; «tace-135» = il film smette di arrivare
const F38 = process.env.CASI === 'film38'; let primo134 = 0;
if (F38) { V.splice(0, V.length, [131, 'Rifiutato Uno (2011)', '11'], [132, 'Rifiutato Uno FHD (2011)', '11'], [133, 'Rifiutato Uno (1990)', '11'], [134, 'Occupato Uno (2012)', '11'], [135, 'Fermo Uno (2013)', '11'], [136, 'Assente Uno (2014)', '11']);
  S.splice(0, S.length, [211, 'Serie Doppia (2015)', '21'], [212, 'Serie Doppia FHD (2015)', '21']); }
const film38 = (q, s, u) => { const m = F38 && /\/(?:movie|series)\/.*\/(\d+)\.\w+$/.exec(u.pathname); if (!m) return false;
  const id = m[1], t = Date.now(), r = /bytes=(\d+)-/.exec(q.headers.range || ''); if (id === '134' && !primo134) primo134 = t;
  const no = /^(131|136|922)$/.test(id) ? 453 : id === '134' && t - primo134 < 2500 ? 403 : 0;
  const d = readFileSync('v.mp4'); let o = r ? Math.min(+r[1], d.length) : 0; console.log('APRE', id, (t / 1000).toFixed(1), no || 'da' + Math.round(100 * o / d.length));
  if (no) { s.writeHead(no); s.end(); return true; }
  // al passo di chi guarda: 8 secondi subito, poi un secondo di film al secondo
  const step = Math.ceil(d.length / 480), tace = () => existsSync('tace-' + id);
  s.writeHead(r ? 206 : 200, { 'Content-Type': 'video/mp4', 'Accept-Ranges': 'bytes', 'Content-Length': d.length - o, ...(r ? { 'Content-Range': `bytes ${o}-${d.length - 1}/${d.length}` } : {}) });
  const manda = (n) => { s.write(d.subarray(o, Math.min(o + n, d.length))); o += n; }; if (!tace()) manda(step * 32);
  const it = setInterval(() => { if (s.destroyed) return clearInterval(it); if (tace()) return; if (o >= d.length) { clearInterval(it); return s.end(); } manda(step); }, 250); s.on('close', () => clearInterval(it)); return true; };
http.createServer((q, s) => { const u = new URL(q.url, 'http://x'), a = u.searchParams.get('action'), J = (o) => { s.writeHead(200, { 'Content-Type': 'application/json' }); s.end(JSON.stringify(o)); };
  if (existsSync('spento.txt') && u.pathname.endsWith('.php')) { console.log('SPENTO', a || ''); s.writeHead(503); return s.end(); }
  if (u.pathname.endsWith('player_api.php')) { if (!a) return J({ user_info: { auth: 1, status: 'Active', exp_date: '4070908800', active_cons: '0', max_connections: '1' }, server_info: {} });
    const C = { get_live_categories: 'live', get_vod_categories: 'vod', get_series_categories: 'series' }[a]; if (C) return J(cats[C].map(([i, n]) => ({ category_id: i, category_name: n })));
    if (a === 'get_live_streams') return J(L.map(([i, n, c]) => ({ num: i, stream_id: i, name: n, category_id: c, ...(/^giga[bcd]?$/.test(process.env.CASI) ? { stream_icon: 'http://10.0.2.2:8808/loc/' + i + '.png' } : {}) })));
    if (a === 'get_vod_streams') return J(V.map(([i, n, c, e]) => ({ num: i, stream_id: i, name: n, category_id: c, container_extension: e || 'mp4', added: String(i), stream_icon: 'http://10.0.2.2:8808/loc/' + i + '.png' })));
    if (a === 'get_series') return J(S.map(([i, n, c]) => ({ series_id: i, name: n, category_id: c, cover: 'http://10.0.2.2:8808/loc/' + i + '.png' })));
    if (a === 'get_series_info' && F38) return J({ info: {}, episodes: { 1: [1, 2].map((n) => ({ id: String((u.searchParams.get('series_id') === '212' ? 930 : 920) + n), episode_num: n, title: 'Episodio ' + n, container_extension: 'mp4', season: 1 })) } });
    if (a === 'get_series_info') return J({ info: {}, episodes: { 1: [1, 2].map((n) => ({ id: String(900 + n), episode_num: n, title: 'Episodio ' + n, container_extension: 'mp4', season: 1 })) } });
    if (a === 'get_short_epg' && existsSync('lenta.txt')) { console.log('GUIDA lenta'); return setTimeout(() => J({ epg_listings: [] }), 20000); } // ingresso del fornitore lento, come nelle partite
    return J({ info: {} }); }
  if (u.pathname.startsWith('/loc/')) { console.log('FOTO', u.pathname, q.headers['user-agent']); s.writeHead(200, { 'Content-Type': 'image/png' }); return s.end(readFileSync('loc.png')); }
  if (existsSync('guasto.txt') && /\/movie\//.test(u.pathname) && +readFileSync('guasto.txt', 'utf8') > 0) { console.log('APRE', 'guasto', (Date.now() / 1000).toFixed(1)); writeFileSync('guasto.txt', String(+readFileSync('guasto.txt', 'utf8') - 1)); s.writeHead(200, { 'Content-Type': 'text/html' }); return s.end('<html><body>errore</body></html>'); }
  if (film38(q, s, u)) return;
  /* giga*.py: «Canale Vivo» in TS lo dà il video pesante che tace (qui sotto), non quello guidato: fino al 2 gennaio 2027 rispondeva quello guidato, e il silenzio non c'era mai */
  if ((!(/^giga[bcd]?$/.test(process.env.CASI) && /\/50(\.ts)?$/.test(u.pathname)) && guidata(q, s, u)) || (G29 && filmata(q, s, u))) return;
  if (process.env.CASI === 'modi' && u.pathname.split('/').pop().split('.')[0] === '2') { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'video/mp2t' }); s.write(readFileSync('v.ts')); return; }
  // gruppo «fermo»: l'HLS di «Canale Due» va (lista e pezzi veri); quello degli altri canali no
  if (process.env.CASI === 'fermo' && /\/2\.m3u8$/.test(u.pathname)) { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); return s.end(readFileSync('h.m3u8')); }
  if (process.env.CASI === 'fermo' && /\/hs\d+\.ts$/.test(u.pathname)) { s.writeHead(200, { 'Content-Type': 'video/mp2t' }); return s.end(readFileSync(u.pathname.split('/').pop())); }
  if (process.env.CASI === 'opzioni' && /\.m3u8$/.test(u.pathname)) { console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1)); s.writeHead(200, { 'Content-Type': 'application/vnd.apple.mpegurl' }); return s.end(readFileSync('h.m3u8')); }
  if (process.env.CASI === 'opzioni' && /\/hs\d+\.ts$/.test(u.pathname)) { s.writeHead(200, { 'Content-Type': 'video/mp2t' }); return s.end(readFileSync(u.pathname.split('/').pop())); }
  const f = /\/live\/|\/\d+(\.ts)?$/.test(u.pathname) && !/mp4$/.test(u.pathname) ? 'v.ts' : 'v.mp4'; console.log('APRE', u.pathname.split('/').pop(), (Date.now() / 1000).toFixed(1));
  const ch = u.pathname.split('/').pop().split('.')[0];
  if (process.env.CASI === 'filmonde' && f === 'v.mp4') { // filmonde.py: un film FHD vero (4 Mbit/s) che arriva a ondate: ritmo.txt (secondi di film al secondo) si rilegge a ogni pezzetto
    const d = globalThis.filmO = globalThis.filmO || readFileSync('lungo.mp4'), r = /bytes=(\d+)-/.exec(q.headers.range || ''), from = r ? +r[1] : 0, sec = d.length / 600; let o = Math.min(d.length, from + Math.floor(sec * 8));
    s.writeHead(r ? 206 : 200, { 'Content-Type': 'video/mp4', 'Accept-Ranges': 'bytes', 'Content-Length': d.length - from, ...(r ? { 'Content-Range': `bytes ${from}-${d.length - 1}/${d.length}` } : {}) }); s.write(d.subarray(from, o));
    const it = setInterval(() => { if (o >= d.length || s.destroyed) { clearInterval(it); return s.end(); } if (s.writableLength > sec * 2) return; /* l'app non legge più: memoria piena */ const e = Math.min(d.length, o + Math.floor(sec * +readFileSync('ritmo.txt', 'utf8') / 4)); s.write(d.subarray(o, e)); o = e; }, 250); q.on('close', () => clearInterval(it)); return; }
  if (['lento', 'lentomet'].includes(process.env.CASI) && f === 'v.mp4') { // film che arriva più piano di quanto si guarda: 8 secondi subito, poi 0,8 secondi di film al secondo (un pezzetto ogni quarto di secondo, come un server vero)
    const d = readFileSync('lungo.mp4'), r = /bytes=(\d+)-/.exec(q.headers.range || ''), from = r ? +r[1] : 0, sec = d.length / 600, step = Math.floor(sec * (existsSync('ritmo.txt') ? +readFileSync('ritmo.txt', 'utf8') : 0.8) / 4); let o = Math.min(d.length, from + Math.floor(sec * 8));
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
  // giga.py: una diretta pesante come le FHD vere (giga.ts, 6 Mbit/s), a velocità vera con quattro secondi di vantaggio; ogni 40 secondi il server tace per «buco» secondi e poi recupera
  // gigab.py: «buco.txt» = «secondi ogni»: la diretta tace per tanti secondi ogni tanti, e poi recupera (giga.ts, nove minuti)
  if (/^giga[bcd]$/.test(process.env.CASI) && f === 'v.ts') { if (/m3u8$/.test(u.pathname)) { s.writeHead(404); return s.end(); }
    const d = globalThis.gigaTs = globalThis.gigaTs || readFileSync('giga.ts'), sec = Math.floor(d.length / (process.env.CASI === 'gigad' ? 420 : 540) / 188) * 188, [buco, ogni] = readFileSync('buco.txt', 'utf8').trim().split(' ').map(Number); let o = 0, k = 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const dai = (n) => { const e = Math.min(d.length, o + n * sec); if (e > o) s.write(d.subarray(o, e)); o = e; }; dai(4);
    const it = setInterval(() => { if (s.destroyed || o >= d.length) { clearInterval(it); return s.end(); } const r = ++k % ogni; if (buco && r >= ogni - buco) { if (r === ogni - buco) console.log('SILENZIO', buco, (Date.now() / 1000).toFixed(1)); return; } dai(buco && r === 0 ? buco + 1 : 1); }, 1000); q.on('close', () => clearInterval(it)); return; }
  if (process.env.CASI === 'giga' && f === 'v.ts') { if (/m3u8$/.test(u.pathname)) { s.writeHead(404); return s.end(); }
    const d = globalThis.gigaTs = globalThis.gigaTs || readFileSync('giga.ts'), sec = Math.floor(d.length / 240 / 188) * 188, buco = existsSync('buco.txt') ? +readFileSync('buco.txt', 'utf8') : 0; let o = 0, k = 0; s.writeHead(200, { 'Content-Type': 'video/mp2t' });
    const dai = (n) => { const e = Math.min(d.length, o + n * sec); if (e > o) s.write(d.subarray(o, e)); o = e; }; dai(4);
    const it = setInterval(() => { if (s.destroyed || o >= d.length) { clearInterval(it); return s.end(); } const q = ++k % 40; if (buco && q >= 40 - buco) return; dai(buco && q === 0 && k > 0 ? buco + 1 : 1); }, 1000); q.on('close', () => clearInterval(it)); return; }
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
