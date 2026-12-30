# attrezzi dei gruppi della 4.1.27 (lenti, ritorno2, ante2, zapping, aggiorna): sopra quelli di blocchi.py e fermo.py.
# L'app si legge solo da fuori: lo schermo, le richieste che arrivano al server finto (srv.log) e logcat.
import struct,atexit,threading
src=open('prova/fermo.py').read(); exec(src[:src.index('# il flusso che resta fermo')]) # blocchi.py + start, entra, back, righe, volte, crash
MT={**O['mt'],'x.vero':'on','p.buffer':'mt'}   # «Come MirkoTeam», come in fermo.py
MXP={**O['mxp'],'x.vero':'on','p.buffer':'mt'} # «Come MaxPlayer»: la scorta «mt» serve solo a far uscire l'immagine ferma sulla TV simulata
# scritte con cui l'app si è fermata (il cliente resta senza canale). «Riprovo da solo» non è fra queste: non è un errore
BRUTTI=('non disponibile','collegamento rifiutato','per riprovare','impossibile')
def nota(c,nome,extra=''): print(('OK   ' if c else 'NOTA ')+nome,'' if c else extra) # si vede nel registro ma non fa fallire il gruppo
def nodi(): # come nodes() di blocchi.py, ma fuori dalla scheda di memoria: le TV simulate più vecchie non ce l'hanno sempre
    t=''
    for _ in range(4):
        sh('rm /data/local/tmp/u.xml; uiautomator dump /data/local/tmp/u.xml'); t=adb('exec-out','cat','/data/local/tmp/u.xml').decode('utf8','ignore')
        if '<node' in t: break
        time.sleep(1)
    r=[]
    for x in re.findall(r'<node [^>]+>',t):
        g=lambda k:(re.search(r' '+k+r'="([^"]*)"',x) or [0,''])[1]
        r.append((g('text'),g('resource-id').split('/')[-1],[int(v) for v in re.findall(r'\d+',g('bounds'))],g('class')))
    return r
def nodes(): # la prima volta a schermo intero le TV simulate più vecchie mostrano un avviso di Android («Viewing full screen»): si chiude
    for _ in range(3):
        t=nodi(); b=next((a[2] for a in t if a[0].upper()=='GOT IT' or (a[0]=='OK' and any('full screen' in q[0] for q in t))),None)
        if not b: return t
        sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(2)
    return t
def brutto(t=None): return [q for q in (txt() if t is None else t) if any(b in q.lower() for b in BRUTTI)]
def radice(): adb('root'); time.sleep(4); adb('wait-for-device'); sh('logcat -G 4M') # più posto al registro della TV: serve a capire che cosa è successo
def regole(r,giro=''): # si scrive a parte e si rinomina: il server finto non legge mai un file a metà
    json.dump({'giro':giro,**{str(k):v for k,v in r.items()}},open('regole.tmp','w')); os.replace('regole.tmp','regole.json')
def log(): return open('srv.log').read()
def dalog(a,pref=''): # aperture dalla riga [a] in poi: (nome, quando, come)
    return [q for q in re.findall(r'^APRE (\S+) (\S+)(?: (\S+))?',log(),re.M)[a:] if q[0].startswith(pref)]
def nap(): return len(re.findall(r'^APRE ',log(),re.M))
def aperti(): # collegamenti TS aperti adesso verso il server finto
    v=re.findall(r'^COLLEGATI (\d+)',log(),re.M); return int(v[-1]) if v else 0
def sudisco(): # i dati dell'app sul disco. Il comando ogni tanto torna vuoto, senza nemmeno un errore: si rilegge
    for _ in range(5):
        t=sh(f'cat /data/data/{P}/shared_prefs/*.xml')
        if '<map' in t: break
        time.sleep(1)
    return t.replace('&quot;','"')
def memoria(): # i rimedi ricordati per canale, com'è scritto sul disco dell'app
    t=sudisco(); return ' '.join(x for x in re.findall(r'name="fermo\w*">([^<]*)<',t))
# dalla 4.1.27 sul disco restano solo gli appunti di che cosa NON serve («no-hls» per tre giorni, «busy-hls» per uno): niente ricordi di che
# cosa è servito l'altra volta (il titolare: «Togli la memoria»)
def _fermo(): # se i dati non si sono letti si dice: un «nessun ricordo» trovato in una lettura vuota non vale niente
    t=sudisco(); return re.findall(r'name="(fermo\w*)">([^<]*)<',t) if '<map' in t else [('dati dell\'app non letti',t[:80])]
def appunti(): # {numero del canale: appunto}
    r={}
    for nome,v in _fermo():
        if nome!='fermoNotes': continue
        try: r.update({k.split(':')[-1]:str(x).split('|')[0] for k,x in json.loads(v).items()})
        except Exception: print('   appunti non letti',v[:120])
    return r
def ricordi(): # i ricordi di che cosa è servito («fmt-hls», «ts-plain», «soft»…, o la vecchia voce «fermoMemo»): non ce ne devono essere
    r=[]
    for nome,v in _fermo():
        try: r+=[f'{nome} {k} {x}' for k,x in json.loads(v).items() if nome!='fermoNotes' or str(x).startswith(('fmt-','ts-','soft'))]
        except Exception: r.append(f'{nome} {v[:80]}')
    return r
# le richieste arrivate al server finto per il canale [n], dal punto [l0] del registro (len(log())), con l'ora
def chiesti(l0,n): return [float(t) for t in re.findall(rf'^APRE {n}\.ts (\S+)',log()[l0:],re.M)] # aperture del TS
def liste(l0,n): return [float(t) for t in re.findall(rf'^(?:APRE|LISTA) {n}\.m3u8 (\S+)',log()[l0:],re.M)] # la lista HLS: la prima può essere solo la domanda «c'è l'HLS?»
def pezzi(l0,n): return [float(t) for t in re.findall(rf'^PEZZO {n} \d+ (\S+)',log()[l0:],re.M)] # pezzi di video HLS: la domanda ne chiede uno solo, il lettore tanti
# --- l'immagine: si guarda lo schermo grezzo in 48x27 punti; una differenza fra due momenti a più di un secondo = il video si muove
# (la striscia a destra: la rotellina dell'app gira al centro e non deve sembrare un video che va)
ZONA=(0.62,0.12,0.95,0.62)
def foto(z=ZONA):
    for prova in range(4): # con Android 7.1 il comando a volte torna vuoto, o a metà: una foto che manca non è un'immagine ferma, si rifà
        d=adb('exec-out','screencap'); w,h=struct.unpack('<II',d[:8]) if len(d)>=16 else (0,0); o=len(d)-w*h*4
        if w and o in (12,16): break
        time.sleep(0.2)
    else: return None
    r=[]
    for j in range(27):
        yy=z[1]+(z[3]-z[1])*(j+.5)/27
        for i in range(48):
            xx=z[0]+(z[2]-z[0])*(i+.5)/48; x,y=(int(xx*w),int(yy*h)) if w>h else (int((1-yy)*w),int(xx*h)) # Android 5: la foto non è girata come lo schermo
            p=o+(y*w+x)*4; r.append((d[p]*3+d[p+1]*6+d[p+2])//10)
    return r
def nero(a): return a is None or (max(a)-min(a)<12)
def scarto(a,b): return 0 if a is None or b is None else diff(a,b)
MUOVE=1.6
PROVE=[] # che cosa hanno visto le ultime coppie di foto, solo per spiegare un rosso: scarto, «nera», «niente foto» (nessuna attesa cambia)
def detto(a,b): return 'niente foto' if a is None or b is None else 'nera' if nero(b) else round(scarto(a,b),2)
def simuove(z=ZONA): # una coppia di foto a 1,2 secondi
    a=foto(z); time.sleep(1.2); b=foto(z); PROVE.append(detto(a,b)); del PROVE[:-60]; return not nero(b) and scarto(a,b)>MUOVE
def guarda(secondi,z=ZONA): # quante volte si muove in [secondi]: (sì, prove)
    t0=time.time(); s=k=0
    while time.time()-t0<secondi: s+=simuove(z); k+=1
    if s<k: print(f'   (foto: {s} su {k} in movimento, serve uno scarto sopra {MUOVE}; scarti {PROVE[-k:]})')
    return s,k
PASSO=0.5 # ogni quanti secondi si è riusciti a fotografare nell'ultima [partenza]: sulle macchine lente di GitHub può diventare di qualche secondo
def conta(l): # [l] = foto (secondi, punti): da quando il video si muove e non smette più. None = non ancora
    v=[]
    for i,(ta,fa) in enumerate(l): # ogni foto con la prima di almeno un secondo dopo, per quanto tardi sia arrivata
        c=next(((tb,fb) for tb,fb in l[i+1:] if tb-ta>=1.0),None)
        v.append(None if c is None else (not nero(fa) and not nero(c[1]) and scarto(fa,c[1])>MUOVE,c[0]))
    # cinque secondi: nei primi tre l'apertura del lettore cambia da sola più volte lo schermo (lista, nero, primo fotogramma)
    for i in range(len(v)):
        w=[x for x in v[i:] if x is not None]
        if v[i] and v[i][0] and len(w)>=4 and all(x[0] for x in w) and l[-1][0]-l[i][0]>=5: return round(max(l[i][0],v[i][1]-2.4),1)
    return None
def partenza(t0,limite,z=ZONA): # secondi dal tocco [t0] al primo momento in cui il video si muove e continua a muoversi (999 = mai)
    global PASSO
    l=[]; r=None
    while r is None and time.time()-t0<limite:
        w=cur(); t=time.time()-t0; q=foto(z)
        # prima che si apra il lettore a schermo c'è la lista: il passaggio dalla lista al video non è un video che si muove
        if 'Player' in w or 'Live' in w and z!=ZONA: l.append((t,q))
        PASSO=round((time.time()-t0-l[0][0])/len(l),1) if l else 0.5; r=conta(l); time.sleep(0.1)
    if r is None: print('   (foto: mai cinque secondi di seguito in movimento; secondi dal tocco e scarto con la foto di almeno un secondo dopo:',[(round(ta,1),detto(fa,next((fb for tb,fb in l[i+1:] if tb-ta>=1.0),None))) for i,(ta,fa) in enumerate(l)][-45:],')')
    return 999 if r is None else r
# --- misura più robusta, per i gruppi del 28 dicembre (corte, lentidue). partenza() vuole che da un certo punto in poi TUTTE le coppie di foto
# siano diverse: basta una foto non riuscita, o un attimo fermo, e l'inizio si sposta di secondi (visto nel giro 52203064952: 9,6 e 17,6
# secondi per due aperture che per l'app erano uguali: la riga «risolto» era partita tutte e due le volte 20,7 secondi dopo l'apertura).
# Qui le foto non riuscite si saltano e nei 5 secondi dopo basta che 4 coppie su 5 si muovano (con le foto rade, una ogni 1,5-2 secondi,
# le prime quattro coppie, tutte). Un cambio solo (dall'immagine ferma del TS alla prima dell'HLS, un avviso che compare) non basta: sono
# una o due coppie
def conta2(l): # [l] = foto riuscite (secondi, punti)
    v=[]
    for i,(ta,fa) in enumerate(l):
        c=next(((tb,fb) for tb,fb in l[i+1:] if tb-ta>=0.9),None)
        v.append(None if c is None else (not nero(fa) and not nero(c[1]) and scarto(fa,c[1])>MUOVE,c[0]))
    for i in range(len(v)):
        if not (v[i] and v[i][0]) or l[-1][0]-l[i][0]<6: continue
        w=[x[0] for (t,_),x in zip(l[i:],v[i:]) if x is not None and t<=l[i][0]+5]
        if len(w)<4: w=[x[0] for x in v[i:] if x is not None][:4]
        if len(w)>=4 and sum(w)>=0.8*len(w): return round(max(l[i][0],v[i][1]-1.0),1)
    return None
def partenza2(t0,limite,z=ZONA): # secondi dal tocco [t0] a quando il video comincia a muoversi e continua (999 = mai)
    global PASSO
    l=[]; r=None
    while r is None and time.time()-t0<limite:
        w=cur(); t=time.time()-t0; q=foto(z)
        if q is not None and ('Player' in w or 'Live' in w and z!=ZONA): l.append((t,q))
        PASSO=round((time.time()-t0-l[0][0])/len(l),1) if l else 0.5; r=conta2(l); time.sleep(0.1)
    return 999 if r is None else r
def righe27(l0,titolo): # le righe che l'app ha mandato al pannello finto per il canale [titolo], dal punto [l0] del registro: (azione, esito, motivo)
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[(i.get('action',''),i.get('outcome',''),i.get('err','')) for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('title')==titolo]
        except Exception: pass
    return r
# Dal giro finale del 28 dicembre (codice di e090155) un fotogramma buttato dal decoder nel momento in cui l'immagine si ferma non toglie più la
# domanda sull'HLS e il cambio dopo 4 secondi: per l'app il decoder «butta fotogrammi» solo se lo fa in almeno due secondi fermi diversi
# (Fermo.dropSec, Fermo.dropping). Fino a 8dbd58b bastava un fotogramma solo, e il banco lo segnava come NOTA. La riga dell'app «immagine ferma
# da 10 s … saltati N» dice quanti ne ha buttati da quando l'immagine si è fermata: con N = 1 i secondi diversi non possono essere due, e
# la domanda ci doveva essere (adesso è un ERRORE); con N = 2 o più possono esserlo: è ancora la regola scritta, e resta una NOTA
def buttati(l0,titolo,aspetta=20): # (N, motivo) dalla riga «altro formato … immagine ferma da 10 s … saltati N» del canale [titolo]; None se non c'è
    for _ in range(max(1,aspetta//2)): # le righe arrivano al pannello finto qualche secondo dopo
        for a,e,why in righe27(l0,titolo):
            m=re.search(r'immagine ferma da 10 s.*saltati (\d+)',why)
            if a.startswith('altro formato') and m: return int(m[1]),why
        time.sleep(2)
    return None
def fermate(): # per il rapporto: le righe «immagine ferma» mandate dall'app in tutta la prova, per secondi aspettati e fotogrammi buttati
    c={}
    for x in log().splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: it=json.loads(x.split(' ',1)[1]).get('items',[])
        except Exception: continue
        for i in it:
            m=re.search(r'immagine ferma da (\d+) s.*saltati (\d+)',i.get('err') or '')
            if m and i.get('outcome')=='applicato': k=f'{m[1]} s, saltati {min(int(m[2]),3)}{"+" if int(m[2])>=3 else ""}'; c[k]=c.get(k,0)+1
    return dict(sorted(c.items()))
class Messaggi: # i messaggi di errore a schermo, letti in un filo a parte: leggere lo schermo può durare parecchi secondi (Android aspetta che
    # l'app stia ferma, e con la rotellina non lo è mai), e intanto le foto devono continuare, se no un buco senza immagine non si vede
    def __init__(s): s.m=[]; s.basta=threading.Event(); s.f=threading.Thread(target=s.gira,daemon=True); s.f.start()
    def gira(s):
        while not s.basta.is_set():
            try: s.m+=[q for q in brutto() if q not in s.m]
            except Exception as e: print('   (schermo non letto)',e)
            s.basta.wait(4)
    def fine(s): s.basta.set(); s.f.join(30); return s.m
# Un'apertura fuori tempo si rifà UNA volta per canale, e si giudica quella rifatta: la TV simulata ogni tanto resta ferma per qualche secondo
# (nel giro 52203064952, «Tv5 buono» seconda apertura con «Come MaxPlayer»: nel registro della TV il decoder nasce 5,2 secondi dopo il tocco e
# non dopo 0,6, mentre Android avviava un suo programma; il canale si è mosso dopo 12,4 secondi al posto di 8,9). Se il ritardo è dell'app
# succede anche la volta dopo, ed è un errore. Vale solo per i secondi:
# un canale che non si vede mai, un messaggio, un'apertura in più sono errori subito. Ogni apertura rifatta resta nel registro come NOTA
def rifare(fatta,fuori,nome,dati=''): # True = fuori tempo e per questo canale non se n'è ancora rifatta nessuna: non si giudica, si rifà
    if not fuori or fatta: return False
    nota(False,nome+': fuori tempo, si rifà una volta (se è la TV simulata che è rimasta ferma la volta dopo va; se è l\'app no, ed è un errore)',dati); return True
# Se durante un'apertura il collegamento con la TV simulata (adb) resta appeso, per un minuto e più non arrivano foto: la misura non vale
# (giro 52243060522, «aggiorna» su Android 9: «parte dopo 999 s» con le stesse richieste al server delle altre volte, TS, TS dopo 9 secondi,
# HLS dopo 25). Si torna alla lista e si rifà, una volta
def misura(f,*a):
    k=APPESO[0]; r=f(*a)
    if APPESO[0]==k: return r
    nota(False,'il collegamento con la TV simulata (adb) è rimasto appeso durante la misura: non vale, si rifà una volta',str(r)[:300]); lista(); time.sleep(3); return f(*a)
def trova(c,quante=4): # centro della riga del canale [c] nella lista, scorrendola se serve
    for giro in ('800 300','300 800'):
        for _ in range(quante):
            for a in nodes():
                if a[0]==c and a[1]=='name': b=a[2]; return (b[0]+b[2])//2,(b[1]+b[3])//2
            y=giro.split(); sh(f'input swipe 900 {y[0]} 900 {y[1]} 400'); time.sleep(1.2)
    print('   NON TROVO',c,'in',txt()[:40]); return None
def tocca(p): sh(f'input tap {p[0]} {p[1]}'); return time.time()
def lista(): # dalla visione alla lista dei canali
    back(); time.sleep(2)
    if 'Live' not in cur(): home(); tap('live',5)
def anr(): return [q for q in sh('logcat -d').splitlines() if 'ANR in '+P in q]
def salva():
    # senza le righe del nocciolo di Android (sulla TV simulata sono migliaia, tutte uguali, e si mangiavano il registro: ne restavano due minuti)
    try: open('logcat.log','w').write(sh('logcat -d -b main -b system -b crash -t 30000')); open('crash.log','w').write(sh('logcat -d -b crash'))
    except Exception as e: print('   logcat non salvato',e)
atexit.register(salva) # anche se la prova si interrompe a metà
def fine(nome):
    # quante volte il decoder ha buttato fotogrammi mentre l'immagine era ferma, e se il cambio è arrivato lo stesso dopo 4 secondi
    print('   righe «immagine ferma» dell\'app (secondi aspettati, fotogrammi buttati: quante):',fermate())
    ok(not crash(),nome+': nessuna chiusura improvvisa',sh('logcat -d -b crash')[:2500]); ok(not anr(),nome+': mai «l\'app non risponde»',anr()[:3])
    print('ERRORI:',bad); sys.exit(1 if bad else 0)
APPESO=[0] # quante volte adb è rimasto appeso
def adb(*a): # se il collegamento con la TV simulata non risponde per un minuto si riapre e si riprova una volta: non è l'app
    try: return sp.run(['adb',*a],capture_output=True,timeout=60).stdout
    except sp.TimeoutExpired:
        APPESO[0]+=1; print('   (adb non risponde: ricollego)',str(a)[:120]); sp.run(['adb','kill-server'],capture_output=True,timeout=60); sp.run(['adb','wait-for-device'],capture_output=True,timeout=180)
        return sp.run(['adb',*a],capture_output=True,timeout=90).stdout
def installa(apk,sopra=True):
    if not sopra: adb('uninstall',P)
    o=''
    for v in range(3): # si copia il file e lo installa Android: con «adb install» diretto Android 7.1 simulato resta appeso (è adb, non l'app)
        try:
            sp.run(['adb','push',apk,'/data/local/tmp/prova.apk'],capture_output=True,timeout=180)
            r=sp.run(['adb','shell','pm install '+('-r ' if sopra or v else '')+'/data/local/tmp/prova.apk'],capture_output=True,timeout=240); o=(r.stdout+r.stderr).decode('utf8','ignore')
        except sp.TimeoutExpired: o='appeso'; sp.run(['adb','kill-server'],capture_output=True,timeout=60)
        if 'Success' in o: break
        print('   installazione',v+1,o[-300:]); time.sleep(10)
    ok('Success' in o,('sopra: ' if sopra else 'da zero: ')+apk+' si installa',o[-400:]); return 'Success' in o
def ver(): return (re.findall(r'versionName=(\S+)',sh(f'dumpsys package {P}')) or ['?'])[0]
