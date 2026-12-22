# 4.1.26 «Immagine ferma: rimedi veri» (Fermo.kt): con «Come MirkoTeam» l'immagine ferma con l'audio che va non si riapre più allo stesso
# modo, e un canale già visto non finisce in «Canale non disponibile».
# Il server finto resta com'è (elenco di serie: «Canale Due» = v.ts, «Canale Fermo» = fermo.ts, mandati interi): i file li cambia questa prova.
# «rotto.ts» = video per i primi 3 secondi, poi un'immagine ogni 20 secondi con l'audio che continua. Per il lettore è proprio «immagine
# ferma con l'audio»: i fotogrammi dopo ci sono ma arrivano molto più tardi (lo stesso trucco di fermo.ts, che di video ne ha 8 secondi).
# Sulla TV simulata il decoder è software e non si blocca mai da solo: qui si prova che cosa fa l'app quando l'immagine si ferma, non
# perché si ferma su una TV vera.
import json,re,sys,time,os,shutil,threading
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
APP=os.environ.get('APP','xc'); P=os.environ.get('PKG',P); O=json.load(open('prova/opzioni.json'))[APP]
RIMEDI=('lettura semplice del video','lettura speciale del video','decodifica software','altro formato')
def apre(): return re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M)
def righe(kind='freeze'):
    out=[]
    for x in open('srv.log').read().splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: out+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if kind is None or i.get('problem')==kind]
        except Exception: print('   riga non letta',x[:200])
    return out
def back():
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def crash(): return P in sh('logcat -d -b crash')
def nd(): return any('non disponibile' in q.lower() for q in txt())
def start(x):
    json.dump(x,open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(12)
    t=[y.upper() for y in txt()]
    if 'DOPO' in t: tap('DOPO',3)
    tap('live',5)
def entra(c): tap(c,6); tap(c,6)

# il flusso che resta fermo: stesso comando di fermo.ts del banco, con 3 secondi di video invece di 8 e un'immagine ogni 20 secondi
r=sp.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','lavfi','-i','testsrc2=size=640x360:rate=25','-f','lavfi','-i','sine=440','-t','120',
    '-vf',"select='lt(t,3)+not(mod(n,500))'",'-fps_mode','vfr','-c:v','libx264','-preset','ultrafast','-bf','0','-g','1','-pix_fmt','yuv420p','-c:a','aac','rotto.ts'],capture_output=True)
if r.returncode!=0 or not os.path.exists('rotto.ts'): print('ERRORE non riesco a preparare rotto.ts',r.stderr[-800:]); sys.exit(1)
shutil.copy('v.ts','buono.ts'); shutil.copy('fermo.ts','fermo0.ts')
MT={**O['mt'],'x.vero':'on'} # com'è su tutte le XC dal 20 dicembre; «x.fermo» non c'è: accesa di serie
if APP=='portal': adb('root'); time.sleep(5)
shot('avvio'); home(); time.sleep(15)

# 1. le prime due volte il server manda il flusso che si ferma, dalla terza quello buono: l'immagine deve tornare da sola
shutil.copy('rotto.ts','v.ts'); start(MT); r0=len(righe(None)); a=len(apre())
rimesso=threading.Event(); fine=threading.Event()
def guardia(): # appena parte la seconda richiesta del canale si rimette il file buono: dalla terza il server manda il canale che va
    while not fine.is_set():
        if len([q for q in apre()[a:] if q[0].startswith('2.')])>=2: shutil.copy('buono.ts','v.ts'); rimesso.set(); return
        time.sleep(0.3)
threading.Thread(target=guardia,daemon=True).start()
entra('Canale Due'); ok('Player' in cur(),'rotto: schermo intero',cur())
t0=time.time(); visto=False; buoni=0; torna=999; o=[]
while time.time()-t0<110:
    if nd(): visto=True
    d,_=moving('rotto'); buoni=buoni+1 if (d>1 and rimesso.is_set()) else 0
    if buoni>=3: torna=time.time()-t0; break
fine.set(); o=[q[0] for q in apre()[a:] if q[0].startswith('2.')]
print('   rotto: in movimento dopo',round(torna,1),'s; richieste',o,'messaggio',visto)
ok(torna<110,'rotto: l\'immagine torna a muoversi da sola',(torna,o)); ok(not visto,'rotto: mai «Canale non disponibile»',txt()[:8])
ok(len(o)>=3,'rotto: riaperto finché l\'immagine è tornata',o); ok(not any('m3u8' in q for q in o),'rotto: i rimedi vanno in ordine, l\'altro formato non è servito',o)
time.sleep(14); ok('Player' in cur(),'rotto: si guarda ancora con ExoPlayer',cur()); back(); time.sleep(25); e=righe(None)[r0:]; f=[q for q in e if q.get('problem')=='freeze']; print('   ',f)
ris=[q for q in f if q.get('outcome')=='risolto']; app=[q for q in f if q.get('outcome')=='applicato']
az=[q.get('action','') for q in app]
ok(len(az)>=1 and az[0].startswith('lettura semplice del video') and len(set(az))==len(az) and all(x.startswith(RIMEDI) for x in az),'rotto: un rimedio diverso a ogni riapertura, per prima la lettura semplice',az)
ok(len(ris)==1 and ris[0].get('action') in RIMEDI and len(az)>=1 and az[-1].startswith(ris[0].get('action','?')),'rotto: UNA riga «risolto», con il rimedio che ha funzionato (l\'ultimo provato)',f)
ok(all(q.get('err','').startswith(('immagine ferma','video nero')) and ' · fotogrammi ' in q.get('err','') for q in app+ris),'rotto: ogni riga porta le prove (fotogrammi, coda, saltati, riattacchi)',f)
ok(not [q for q in e if q.get('outcome')=='non risolto' or 'non disponibile' in q.get('action','')],'rotto: nessun «non risolto»',e)
ok(not crash(),'rotto: nessuna chiusura',sh('logcat -d -b crash')[:1500])

shutil.copy('buono.ts','v.ts') # comunque vada, da qui il canale è quello buono
# 2. lo stesso canale, adesso buono: l'app se lo ricorda e parte già dal rimedio, senza dire niente
r1=len(righe()); entra('Canale Due'); time.sleep(8); k=[]
for i in range(4):
    d,_=moving('ricordato'); k.append(int(d>1))
print('   ricordato',k,cur()); ok(sum(k)>=3,'ricordato: il canale va',k); ok(not nd(),'ricordato: nessun messaggio',txt()[:8]); back(); time.sleep(25)
ok(len(righe())==r1,'ricordato: nessuna riga in più (parte in silenzio)',righe()[r1:])

# 3. il flusso resta sempre senza immagine dopo i primi fotogrammi: in 90 secondi mai il messaggio (rimedi, poi VLC o il riposo)
shutil.copy('rotto.ts','fermo.ts'); start(MT); r2=len(righe(None)); a=len(apre()); entra('Canale Fermo'); ok('Player' in cur() or 'Vlc' in cur(),'sempre fermo: schermo intero',cur())
t0=time.time(); visto=False
while time.time()-t0<90:
    if nd(): visto=True; break
    time.sleep(3)
w=cur(); o=[q[0] for q in apre()[a:]]; print('   sempre fermo: dopo 90 s',w,o); shot('sempre-fermo')
ok(not visto,'sempre fermo: in 90 secondi mai «Canale non disponibile»',txt()[:8]); ok('Player' in w or 'Vlc' in w,'sempre fermo: il canale resta aperto',w)
back(); time.sleep(25); e=righe(None)[r2:]; print('   ',[(q.get('problem'),q.get('action'),q.get('outcome')) for q in e])
ok(not [q for q in e if 'canale non disponibile' in q.get('action','')],'sempre fermo: nessuna riga «canale non disponibile»',e)
ok(any(q.get('problem')=='freeze' and q.get('action','').startswith(RIMEDI) for q in e),'sempre fermo: i rimedi sono stati provati',e)
ok(not crash(),'sempre fermo: nessuna chiusura',sh('logcat -d -b crash')[:1500])

# 4. con «x.fermo» spenta è la 4.1.25: stessa riapertura quattro volte, poi il messaggio
start({**MT,'x.fermo':'off'}); r3=len(righe(None)); entra('Canale Fermo'); t0=time.time(); visto=False
while time.time()-t0<130:
    if nd(): visto=True; break
    time.sleep(3)
print('   spenta: messaggio dopo',round(time.time()-t0,1),'s',cur()); ok(visto,'voce spenta: come la 4.1.25, dopo quattro riaperture uguali c\'è il messaggio',txt()[:8])
back(); time.sleep(25); e=righe(None)[r3:]
ok(not any(q.get('action','').startswith(RIMEDI) for q in e),'voce spenta: nessun rimedio nuovo',e); ok(not crash(),'voce spenta: nessuna chiusura',sh('logcat -d -b crash')[:1500])

shutil.copy('buono.ts','v.ts'); shutil.copy('fermo0.ts','fermo.ts')
open('logcat.log','w').write(sh('logcat -d -t 8000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
