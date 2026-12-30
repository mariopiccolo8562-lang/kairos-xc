# 4.1.24: con «x.vero» i due profili fanno come un lettore semplice (stesso indirizzo, mai fermarsi, partenza senza code)
import json,re,sys,time,os
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
APP=os.environ.get('APP','xc'); P=os.environ.get('PKG',P); O=json.load(open('prova/opzioni.json'))[APP]
def apre(): return re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M)
def back():
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def crash(): return P in sh('logcat -d -b crash')
def start(x):
    json.dump(x,open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(12)
    t=[y.upper() for y in txt()]
    if 'DOPO' in t: tap('DOPO',3)
    if APP=='portal': sh(f'am start -n {P}/com.kairos.xc.LiveActivity'); time.sleep(5)
    else: tap('live',5)
def guarda(nm,sec):
    k=[]; avvisi=0; t0=time.time()
    while time.time()-t0<sec:
        d,_=moving(nm); k.append(int(d>1))
    return k
def entra(c): tap(c,6); tap(c,7)
def giro(tag,rc,vero):
    start(rc); nd=lambda: any('non disponibile' in q.lower() for q in txt())
    # 1. il server chiude il collegamento ogni 12 secondi
    a=len(apre()); entra('Canale Chiude'); ok('Player' in cur(),tag+' chiude: schermo intero',cur()); k=guarda(tag+'-chiude',75); o=[q[0] for q in apre()[a:]]; print('  ',tag,'chiude',k,o)
    if vero: ok(sum(k)>=len(k)-1,tag+': il server chiude ogni 12 s e non si vede niente',k); ok([i for i,q in enumerate(o) if 'm3u8' in q] in ([],[1]),tag+': stesso indirizzo, niente altro formato (al massimo la domanda dei 3 secondi di nero, 4.1.29, alla prima apertura: è il primo canale su una TV appena accesa)',o); ok(len(o)<=14,tag+': un collegamento alla volta, senza martellare',o)
    else: ok(sum(k[-4:])>=1,tag+': alla fine va',k)
    ok(not nd(),tag+' chiude: nessun messaggio',txt()[:8]); back()
    # 2. il server dice «occupato» per 20 secondi, come a inizio partita
    time.sleep(3); a=len(apre()); t0=time.time(); entra('Canale Occupato'); visto=False; parte=999; buoni=0
    while time.time()-t0<75:
        if nd(): visto=True
        d,_=moving(tag+'-occupato'); buoni=buoni+1 if d>1 else 0
        if buoni==2: parte=time.time()-t0; break
    o=[q[0] for q in apre()[a:]]; print('  ',tag,'occupato: in movimento dopo',round(parte,1),'s; messaggio',visto,o)
    if vero: ok(parte<60,tag+': dopo 20 s di «occupato» il canale parte da solo',parte); ok(not visto,tag+': mai «Canale non disponibile»',txt()[:8]); ok(sum('m3u8' in q for q in o)<=1 and 'ts' in o[-1],tag+' occupato: stesso indirizzo (per l\'HLS solo la domanda dei 3 secondi di nero, 4.1.29: qui il server dice che non c\'è)',o); ok(len(o)<=30,tag+' occupato: riprova con calma',len(o))
    back()
    # 3. il server tace dopo 20 secondi tenendo aperto il collegamento
    time.sleep(3); a=len(apre()); entra('Canale Muto'); time.sleep(16); k=guarda(tag+'-muto',55); o=[q for q in apre()[a:]]; print('  ',tag,'muto',k,o)
    ok(k[-1]==1 and k[-2]==1,tag+': canale muto, torna da solo',k)
    if vero and len(o)>=2: ok(float(o[1][1])-float(o[0][1])<20+16,tag+': riaperto entro circa 15 s dal silenzio',(o[0][1],o[1][1]))
    ok(not nd(),tag+' muto: nessun messaggio',txt()[:8]); back()
    # 4. ingresso del fornitore lento (guida TV): il canale deve partire lo stesso subito
    open('lenta.txt','w').write('1'); time.sleep(2)
    for kk in ('KEYCODE_DPAD_DOWN','KEYCODE_DPAD_UP','KEYCODE_DPAD_DOWN'): key(kk,1.2)
    a=len(apre()); t0=time.time(); sh('input keyevent KEYCODE_DPAD_CENTER'); dt=999
    while time.time()-t0<32:
        if len(apre())>a: dt=time.time()-t0; break
        time.sleep(0.4)
    print('  ',tag,'guida lenta: canale chiesto dopo',round(dt,1),'s',apre()[a:a+2]); os.remove('lenta.txt')
    ok(dt<6,tag+': con la guida lenta il canale si chiede subito',dt); time.sleep(6); key('KEYCODE_DPAD_CENTER',6); d,_=moving(tag+'-guida'); ok(d>1,tag+': e si vede a schermo intero',(d,cur()))
    back(); ok(not crash(),tag+': nessuna chiusura',sh('logcat -d -b crash')[:1500])
if APP=='portal': adb('root'); time.sleep(5)
shot('avvio'); home(); time.sleep(15)
giro('mt-vero',{**O['mt'],'x.vero':'on'},True); giro('mxp-vero',{**O['mxp'],'x.vero':'on'},True); giro('mt',O['mt'],False)
open('logcat.log','w').write(sh('logcat -d -t 8000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
