# attrezzi dei gruppi della 4.1.27 (lenti, ritorno2, ante2, zapping, aggiorna): sopra quelli di blocchi.py e fermo.py.
# L'app si legge solo da fuori: lo schermo, le richieste che arrivano al server finto (srv.log) e logcat.
import struct,atexit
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
def radice(): adb('root'); time.sleep(4); adb('wait-for-device')
def regole(r,giro=''): # si scrive a parte e si rinomina: il server finto non legge mai un file a metà
    json.dump({'giro':giro,**{str(k):v for k,v in r.items()}},open('regole.tmp','w')); os.replace('regole.tmp','regole.json')
def log(): return open('srv.log').read()
def dalog(a,pref=''): # aperture dalla riga [a] in poi: (nome, quando, come)
    return [q for q in re.findall(r'^APRE (\S+) (\S+)(?: (\S+))?',log(),re.M)[a:] if q[0].startswith(pref)]
def nap(): return len(re.findall(r'^APRE ',log(),re.M))
def aperti(): # collegamenti TS aperti adesso verso il server finto
    v=re.findall(r'^COLLEGATI (\d+)',log(),re.M); return int(v[-1]) if v else 0
def memoria(): # i rimedi ricordati per canale, com'è scritto sul disco dell'app
    t=sh(f'cat /data/data/{P}/shared_prefs/*.xml').replace('&quot;','"'); return ' '.join(x for x in re.findall(r'name="fermo\w*">([^<]*)<',t))
# dalla 4.1.27 sul disco restano solo gli appunti di che cosa NON serve («no-hls» per tre giorni, «busy-hls» per uno): niente ricordi di che
# cosa è servito l'altra volta (il titolare: «Togli la memoria»)
def _fermo(): return re.findall(r'name="(fermo\w*)">([^<]*)<',sh(f'cat /data/data/{P}/shared_prefs/*.xml').replace('&quot;','"'))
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
    d=adb('exec-out','screencap')
    if len(d)<16: return None
    w,h=struct.unpack('<II',d[:8]); o=len(d)-w*h*4
    if o not in (12,16): return None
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
def simuove(z=ZONA): # una coppia di foto a 1,2 secondi
    a=foto(z); time.sleep(1.2); b=foto(z); return not nero(b) and scarto(a,b)>MUOVE
def guarda(secondi,z=ZONA): # quante volte si muove in [secondi]: (sì, prove)
    t0=time.time(); s=k=0
    while time.time()-t0<secondi: s+=simuove(z); k+=1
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
    return 999 if r is None else r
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
    try: open('logcat.log','w').write(sh('logcat -d -t 15000')); open('crash.log','w').write(sh('logcat -d -b crash'))
    except Exception as e: print('   logcat non salvato',e)
atexit.register(salva) # anche se la prova si interrompe a metà
def fine(nome):
    ok(not crash(),nome+': nessuna chiusura improvvisa',sh('logcat -d -b crash')[:2500]); ok(not anr(),nome+': mai «l\'app non risponde»',anr()[:3])
    print('ERRORI:',bad); sys.exit(1 if bad else 0)
def adb(*a): # se il collegamento con la TV simulata non risponde per un minuto si riapre e si riprova una volta: non è l'app
    try: return sp.run(['adb',*a],capture_output=True,timeout=60).stdout
    except sp.TimeoutExpired:
        print('   (adb non risponde: ricollego)',str(a)[:120]); sp.run(['adb','kill-server'],capture_output=True,timeout=60); sp.run(['adb','wait-for-device'],capture_output=True,timeout=180)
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
