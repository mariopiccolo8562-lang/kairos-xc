# 4.1.26 «Immagine ferma: rimedi veri» (Fermo.kt): con «Come MirkoTeam» la prima immagine ferma con l'audio che va si riapre come prima
# (il controllo); se si ferma di nuovo ogni riapertura cambia una cosa, e un canale già visto non finisce in «Canale non disponibile» né in
# VLC. Dalla 4.1.27 il rimedio che funziona non si ricorda più: ogni apertura riparte dall'indirizzo normale (punto 2).
# Il server finto resta com'è (elenco di serie: «Canale Due» = v.ts, «Canale Fermo» = fermo.ts, mandati interi): i file li cambia questa prova.
# «rotto.ts» = video per i primi 3 secondi, poi un'immagine ogni 20 secondi con l'audio che continua. Per il lettore è proprio «immagine
# ferma con l'audio»: i fotogrammi dopo ci sono ma arrivano molto più tardi (lo stesso trucco di fermo.ts, che di video ne ha 8 secondi).
# Sulla TV simulata il decoder è software e non si blocca mai da solo: qui si prova che cosa fa l'app quando l'immagine si ferma, non
# perché si ferma su una TV vera.
import json,re,sys,time,os,shutil,threading
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
APP=os.environ.get('APP','xc'); P=os.environ.get('PKG',P); O=json.load(open('prova/opzioni.json'))[APP]
RIMEDI=('lettura semplice del video','lettura speciale del video','decodifica software','altro formato')
STESSO='riaperto lo stesso canale'
def volte(l): # aperture vere: il lettore fa più richieste dello stesso file per ogni apertura (inizio, fine, di nuovo l'inizio), a meno di 3 s una dall'altra
    out=[]
    for name,t in l:
        t=float(t)
        if not out or t-out[-1][-1]>3: out.append([name,t,t])
        else: out[-1][-1]=t
    return [(x[0],x[1]) for x in out]
def aspetta(pref,n,quale): # quando il server ha finito di servire la [n]-esima apertura del canale [pref] si rimette il file buono al posto di [quale]
    a=len(apre()); fatto=threading.Event(); basta=threading.Event()
    def g():
        while not basta.is_set():
            v=volte([q for q in apre()[a:] if q[0].startswith(pref)])
            if len(v)>=n and time.time()-v[n-1][1]>4: shutil.copy('buono.ts',quale); fatto.set(); return
            time.sleep(0.3)
    threading.Thread(target=g,daemon=True).start(); return a,fatto,basta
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
    if APP=='portal': sh(f'am start -n {P}/com.kairos.xc.LiveActivity'); time.sleep(5) # la Home della STB è disegnata: la lista si apre da root
    else: tap('live',5)
def entra(c): tap(c,6); tap(c,6)

# il flusso che resta fermo: stesso comando di fermo.ts del banco, con 3 secondi di video invece di 8 e un'immagine ogni 20 secondi
r=sp.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','lavfi','-i','testsrc2=size=640x360:rate=25','-f','lavfi','-i','sine=440','-t','120',
    '-vf',"select='lt(t,3)+not(mod(n,500))'",'-fps_mode','vfr','-c:v','libx264','-preset','ultrafast','-bf','0','-g','1','-pix_fmt','yuv420p','-c:a','aac','rotto.ts'],capture_output=True)
if r.returncode!=0 or not os.path.exists('rotto.ts'): print('ERRORE non riesco a preparare rotto.ts',r.stderr[-800:]); sys.exit(1)
shutil.copy('v.ts','buono.ts'); shutil.copy('fermo.ts','fermo0.ts')
# «tardi.ts» = 25 secondi di video buono, poi un'immagine ogni 20 secondi: l'immagine si ferma dopo un po' di visione
r=sp.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','lavfi','-i','testsrc2=size=640x360:rate=25','-f','lavfi','-i','sine=440','-t','120',
    '-vf',"select='lt(t,25)+not(mod(n,500))'",'-fps_mode','vfr','-c:v','libx264','-preset','ultrafast','-bf','0','-g','1','-pix_fmt','yuv420p','-c:a','aac','tardi.ts'],capture_output=True)
if r.returncode!=0 or not os.path.exists('tardi.ts'): print('ERRORE non riesco a preparare tardi.ts',r.stderr[-800:]); sys.exit(1)
MT={**O['mt'],'x.vero':'on','p.buffer':'mt'} # com'è su tutte le XC dal 20 dicembre; le stesse voci anche sulla STB (sulla TV simulata solo così il flusso finto dà «immagine ferma con l'audio»: senza, il lettore resta in attesa, che è la strada di sempre). «x.fermo» non c'è: accesa di serie
if APP=='portal': adb('root'); time.sleep(5)
shot('avvio'); home(); time.sleep(15)

# 0. un singhiozzo dopo un po' di visione: solo la prima volta il server manda un flusso che dopo 25 secondi si ferma. Basta la
#    riapertura di prima (il controllo), e l'app non impara niente
shutil.copy('tardi.ts','fermo.ts'); start(MT); r0=len(righe(None)); a,rimesso,fine=aspetta('7.',1,'fermo.ts')
entra('Canale Fermo'); ok('Player' in cur(),'singhiozzo: schermo intero',cur())
t0=time.time(); visto=False; o=[]
while time.time()-t0<90:
    if nd(): visto=True
    o=[q[0] for q in volte([q for q in apre()[a:] if q[0].startswith('7.')])]
    if len(o)>=2: break
    time.sleep(2)
fine.set(); time.sleep(8); k=[]
for i in range(3):
    d,_=moving('singhiozzo'); k.append(int(d>1))
print('   singhiozzo: richieste',o,'dopo',round(time.time()-t0,1),'s; in movimento',k,'messaggio',visto)
ok(len(o)==2,'singhiozzo: UNA riapertura sola (anteprima, poi il controllo)',o); ok(sum(k)>=2,'singhiozzo: l\'immagine torna a muoversi da sola',k)
ok(not visto and not nd(),'singhiozzo: mai «Canale non disponibile»',txt()[:8]); ok(not any('m3u8' in q for q in o),'singhiozzo: stesso formato',o)
time.sleep(8); back(); time.sleep(25); e=righe(None)[r0:]; f=[q for q in e if q.get('problem')=='freeze']; print('   ',f)
ok(any(q.get('action','').startswith(STESSO) and q.get('outcome')=='applicato' for q in f),'singhiozzo: riaperto lo stesso canale, come prima',f)
ok(not any(q.get('action','').startswith(RIMEDI) for q in f),'singhiozzo: nessun rimedio provato e niente da ricordare',f)
ok(not [q for q in e if q.get('outcome')=='non risolto'],'singhiozzo: nessun «non risolto»',e); ok(not crash(),'singhiozzo: nessuna chiusura',sh('logcat -d -b crash')[:1500])
shutil.copy('fermo0.ts','fermo.ts')

# 1. il TS di «Canale Due» si ferma appena aperto, sempre; il suo HLS va. L'app deve passare DA SOLA all'altro formato, subito
#    (il titolare: «se cerca ts e non va passa a hls»), dirlo al pannello e ricordarselo
shutil.copy('rotto.ts','v.ts'); start(MT); r0=len(righe(None)); a=len(apre())
entra('Canale Due'); ok('Player' in cur(),'rotto: schermo intero',cur())
t0=time.time(); visto=False; buoni=0; torna=999; o=[]
while time.time()-t0<90:
    if nd(): visto=True
    o=[q[0] for q in volte([q for q in apre()[a:] if q[0].startswith('2.')])]
    d,_=moving('rotto'); buoni=buoni+1 if (d>1 and any('m3u8' in q for q in o)) else 0
    if buoni>=3: torna=time.time()-t0; break
print('   rotto: in movimento dopo',round(torna,1),'s; richieste',o,'messaggio',visto)
ok(torna<90,'rotto: l\'immagine torna a muoversi da sola',(torna,o)); ok(not visto,'rotto: mai «Canale non disponibile»',txt()[:8])
ok(any('m3u8' in q for q in o),'rotto: è passata da sola all\'HLS',o); ok(len(o)<=3,'rotto: senza giri inutili (anteprima, poi subito l\'altro formato)',o)
time.sleep(14); ok('Player' in cur(),'rotto: si guarda ancora con ExoPlayer',cur()); back(); time.sleep(25); e=righe(None)[r0:]; f=[q for q in e if q.get('problem')=='freeze']; print('   ',f)
ris=[q for q in f if q.get('outcome')=='risolto' and q.get('action','').startswith(RIMEDI)]; app=[q for q in f if q.get('outcome')=='applicato']
az=[q.get('action','') for q in app]
ok(len(az)>=1 and az[0].startswith('altro formato (HLS)'),'rotto: il primo rimedio è l\'altro formato',az)
ok(len(ris)==1 and ris[0].get('action','').startswith('altro formato (HLS)'),'rotto: UNA riga «risolto: altro formato (HLS)»',f)
ok(all(q.get('err','').startswith(('immagine ferma','video nero')) and ' · fotogrammi ' in q.get('err','') for q in app+ris),'rotto: ogni riga porta le prove (fotogrammi, coda, saltati, riattacchi)',f)
ok(not [q for q in e if q.get('outcome')=='non risolto' or 'non disponibile' in q.get('action','')],'rotto: nessun «non risolto»',e)
ok(not crash(),'rotto: nessuna chiusura',sh('logcat -d -b crash')[:1500])

# 2. lo stesso canale un'altra volta (il TS si ferma ancora). Dalla 4.1.27 senza memoria (il titolare: «Togli la memoria») l'app non si
#    ricorda più l'HLS: riparte dal TS e ci arriva di nuovo da sola, come la prima volta, e lo ridice al pannello (le righe «risolto» dicono
#    al titolare per quali canali serve «Formato HLS»). Prima qui si pretendeva il contrario: subito in HLS e nessuna riga
r1=len(righe(None)); a=len(apre()); entra('Canale Due'); t0=time.time(); visto=False; buoni=0; torna=999; o=[]
while time.time()-t0<90:
    if nd(): visto=True
    o=[q[0] for q in volte([q for q in apre()[a:] if q[0].startswith('2.')])]
    d,_=moving('di-nuovo'); buoni=buoni+1 if (d>1 and any('m3u8' in q for q in o)) else 0
    if buoni>=3: torna=time.time()-t0; break
print('   di nuovo: in movimento dopo',round(torna,1),'s; richieste',o,'messaggio',visto,cur())
ok(o[:1]==['2.ts'],'di nuovo: si riparte dal TS, niente memoria',o); ok(any('m3u8' in q for q in o),'di nuovo: ci arriva ancora da sola all\'HLS',o); ok(torna<90,'di nuovo: il canale va',(torna,o))
ok(len(o)<=3,'di nuovo: senza giri inutili',o); ok(not visto and not nd(),'di nuovo: nessun messaggio',txt()[:8]); time.sleep(14); back(); time.sleep(25)
e=righe(None)[r1:]; f=[q for q in e if q.get('problem')=='freeze']; print('   ',f); ris=[q for q in f if q.get('outcome')=='risolto' and q.get('action','').startswith(RIMEDI)]
ok(len(ris)==1 and ris[0].get('action','').startswith('altro formato (HLS)'),'di nuovo: UNA riga «risolto: altro formato (HLS)», come la prima volta',f)
ok(not [q for q in e if q.get('outcome')=='non risolto' or 'non disponibile' in q.get('action','')],'di nuovo: nessun «non risolto»',e)
shutil.copy('buono.ts','v.ts')

# 3. «Canale Fermo»: il TS resta sempre senza immagine dopo i primi fotogrammi e il suo HLS non c'è. In 100 secondi mai il messaggio
#    e mai VLC: altro formato (non va, si torna al TS), lettura del TS, decodifica software, poi il riposo
shutil.copy('rotto.ts','fermo.ts'); start(MT); r2=len(righe(None)); a=len(apre()); entra('Canale Fermo'); ok('Player' in cur(),'sempre fermo: schermo intero',cur())
t0=time.time(); visto=False
vlc=False
while time.time()-t0<100:
    if nd(): visto=True; break
    if 'Vlc' in cur(): vlc=True
    time.sleep(3)
w=cur(); o=[q[0] for q in volte(apre()[a:])]; print('   sempre fermo: dopo 100 s',w,o); shot('sempre-fermo')
ok(not visto,'sempre fermo: in 100 secondi mai «Canale non disponibile»',txt()[:8]); ok('Player' in w and not vlc,'sempre fermo: il canale resta aperto, e non passa a VLC',(w,vlc))
ok(len(o)<=8,'sempre fermo: il server non viene martellato',o)
back(); time.sleep(25); e=righe(None)[r2:]; print('   ',[(q.get('problem'),q.get('action'),q.get('outcome')) for q in e])
ok(not [q for q in e if 'canale non disponibile' in q.get('action','')],'sempre fermo: nessuna riga «canale non disponibile»',e)
ok(any(q.get('problem')=='freeze' and q.get('action','').startswith(RIMEDI) for q in e),'sempre fermo: i rimedi sono stati provati',e)
nr=[q for q in e if q.get('outcome')=='non risolto']
ok(len(nr)==1 and nr[0].get('action','').startswith('il canale continua a fermarsi'),'sempre fermo: UNA riga «non risolto»: il pannello lo sa',nr)
ok(not [q for q in e if q.get('outcome')=='risolto' and q.get('action','').startswith(RIMEDI)],'sempre fermo: nessun rimedio dato per buono',e)
ok(not crash(),'sempre fermo: nessuna chiusura',sh('logcat -d -b crash')[:1500])

# 4. con «x.fermo» spenta è la 4.1.25: stessa riapertura quattro volte, poi il messaggio
start({**MT,'x.fermo':'off'}); r3=len(righe(None)); entra('Canale Fermo'); t0=time.time(); visto=False
while time.time()-t0<130:
    if nd(): visto=True; break
    time.sleep(3)
print('   spenta: messaggio dopo',round(time.time()-t0,1),'s',cur()); ok(visto,'voce spenta: come la 4.1.25, dopo quattro riaperture uguali c\'è il messaggio',txt()[:8])
back(); time.sleep(25); e=righe(None)[r3:]
ok(not any(q.get('action','').startswith(RIMEDI) for q in e) and not [q for q in e if q.get('action','').startswith('il canale continua a fermarsi')],'voce spenta: nessun rimedio nuovo',e); ok(not crash(),'voce spenta: nessuna chiusura',sh('logcat -d -b crash')[:1500])

shutil.copy('buono.ts','v.ts'); shutil.copy('fermo0.ts','fermo.ts')
open('logcat.log','w').write(sh('logcat -d -t 8000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
