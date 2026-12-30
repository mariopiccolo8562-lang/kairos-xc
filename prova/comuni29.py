# attrezzi dei gruppi della 4.1.29 (uscita, posto, piena, vlcrete, interviene, tvspenta), sopra quelli di comuni27.py. Il pannello finto scrive
# ogni richiesta con l'ora (finto.mjs: BATT = battito, CHIEDE = «posso guardare?», LEGGE = lettura dello stato), il fornitore finto ogni
# collegamento aperto e chiuso (guidati.mjs: COLLEGATI): tutti e due girano su questa macchina, con lo stesso orologio di questa prova.
exec(open('prova/comuni27.py').read())
Q=os.environ.get('PROFILO','') or 'mt'; CONTRO=os.environ.get('CONTRO',''); V24=os.environ.get('CONFRONTO','')=='v24' # la 4.1.24 salta le parti che non ha; la 4.1.29 di prima («p1c») le fa tutte
LIMITE='Limite raggiunto: è ammessa una sola connessione. Esci dall\'altro dispositivo e riprova.' # parola per parola quella del pannello (worker.js, limiteTx)
N={'Canale Vivo':50,'Canale Secondo':501,'Canale Tardi':502,'Canale Pieno':503}
VIVI={n:{'ts':'vivo','hls':'ok'} for n in N.values()}
def prof(q=None,**k): # le impostazioni che il pannello manda alla TV, con la scorta vera del profilo; «no» = senza il nome del profilo e senza «x.vero». Attenzione: con «Formato TS» l'app
    # riconosce lo stesso MirkoTeam dalle voci (Modo.of); è il lettore normale solo con «Formato HLS». «nop» = nessuna di quelle voci, il lettore normale sempre
    q=q or Q; b={**O['mxp' if q=='mxp' else 'mt'],'x.vero':'on'}
    if q=='no': b={**O['mt'],'x.mode':'off'}
    if q=='nop': b={a:v for a,v in O['mt'].items() if a not in ('x.mode','o.engLive','o.adaptQ','o.drainQ','o.simple','o.plain','p.quality','p.buffer','p.start','p.solid')}
    if q=='vlc': b['o.engLive']='vlc'
    return {**b,**k}
def pannello(**k): # {} = dice sempre sì; no='scritta' = posto occupato; errore=503 = il pannello non ce la fa
    json.dump(k,open('pannello.tmp','w')); os.replace('pannello.tmp','pannello.json')
def ev29(l0=0,che=None):
    r=[]
    for m in re.finditer(r'^(BATT|CHIEDE|LEGGE) (\S+) (\{.*\})$',log()[l0:],re.M):
        if che is None or m[1]==che: r.append({'che':m[1],'t':float(m[2]),**json.loads(m[3])})
    return r
def sta(e): return e['che']=='BATT' and e['vis'] is not False and e['state'] not in ('','idle') # questo battito dice «sta guardando»
def saluti(l0,sid=''): return [e for e in ev29(l0,'BATT') if e['vis'] is False and (not sid or e['sid']==sid)]
def visioni(l0): return [e for e in ev29(l0,'BATT') if sta(e)]
def chiede(l0): return ev29(l0,'CHIEDE')
def invista(da,a): # i pezzi di tempo fra [da] e [a] in cui nel pannello la TV risulta «sta guardando» (righe PRESENZA di finto.mjs): (quanti secondi dopo [da], quanto dura)
    r=[]; su=None
    for t,s in re.findall(r'^PRESENZA (\S+) (si|no) ',log(),re.M):
        if s=='si': su=float(t) if su is None else su
        elif su is not None: r.append((su,float(t))); su=None
    if su is not None: r.append((su,a))
    return [(round(max(x,da)-da,1),round(min(y,a)-max(x,da),1)) for x,y in r if min(y,a)>max(x,da)]
def colleg(l0,n=None): # collegamenti con il fornitore: (quando, «+» o «-», nome, quanti aperti, numero del collegamento)
    return [(float(t),s,m,int(k),num) for k,s,m,t,num in re.findall(r'^COLLEGATI (\d+) ([+-])(\S+) (\S+) (#\d+)',log()[l0:],re.M) if n is None or m.startswith(f'{n}.')]
def vivo29(n): # il numero dell'ultimo collegamento aperto per il canale [n]
    return next((x[4] for x in reversed(colleg(0,n)) if x[1]=='+'),None)
def chiusura(num): return next((x[0] for x in colleg(0) if x[1]=='-' and x[4]==num),None) # quando si è chiuso
def tocchi(l0,n): return sorted(chiesti(l0,n)+liste(l0,n)) # ogni richiesta al fornitore per il canale [n], TS o HLS
def insieme(l0): # quanti collegamenti nello stesso momento. Un decimo di secondo è il tempo che ci mette questo server ad accorgersi di una chiusura già
    # arrivata (prima legge la richiesta nuova, poi scrive che la vecchia è chiusa): sotto quel tempo non è una sovrapposizione. La 4.1.24 ne ha da 0,3 a 8 secondi
    c=colleg(l0); r=[0]
    for i,x in enumerate(c):
        fine=next((y[0] for y in c[i+1:] if y[3]<x[3]),None)
        if x[3]<=1 or fine is None or fine-x[0]>0.1: r.append(x[3])
    return max(r)
def ricerca_wifi(da,a): # la TV simulata, mentre cerca le reti Wi-Fi, non fa passare più niente (da 5 a 11 secondi, misurati). Quando è finita una ricerca fra [da] e [a]? Lo dice Android
    v=[float(x) for x in re.findall(r'^ *(\d+\.\d+).*WifiNative: Scan result ready',sh('logcat -d -v epoch'),re.M)]; return [round(x-da,1) for x in v if da-2<=x<=a+2]
def fino(f,lim,passo=0.4): # aspetta che [f] dia qualcosa, al massimo [lim] secondi
    t=time.time()
    while True:
        r=f()
        if r or time.time()-t>lim: return r
        time.sleep(passo)
def sidora(): return next((e['sid'] for e in reversed(ev29()) if e['vis'] is not False),'')
def sidi(l0): return list(dict.fromkeys(e['sid'] for e in ev29(l0) if e['vis'] is not False and e['sid']))
def davanti(): return sh('dumpsys activity activities | grep -m1 -E "ResumedActivity|mResumedActivity"')
def simuove29(z): # come [simuove], ma anche la prima foto deve essere un'immagine: dal nero al primo fotogramma non è ancora un video che si muove
    a=foto(z); time.sleep(1.2); b=foto(z); PROVE.append('dal nero' if a is not None and b is not None and nero(a) and not nero(b) else detto(a,b)); del PROVE[:-60]; return not nero(a) and not nero(b) and scarto(a,b)>MUOVE
def muove(t0,lim,z=ZONA): # secondi da [t0] a quando il video si muove e continua: tre coppie di foto di fila (999 = mai). Vale anche per VLC
    s=0; da=None; inizio=time.time(); fine=max(t0+lim,inizio+15) # adb rimasto appeso un minuto (Android 7.1 simulato): il tempo era già finito e non si guardava niente
    if inizio-t0>lim-15: print(f'   (si comincia a guardare {inizio-t0:.0f} s dopo, adb era appeso: i secondi di questa misura non valgono, conta solo se si muove)')
    while time.time()<fine:
        a=time.time()-t0
        if simuove29(z):
            s+=1; da=a if da is None else da
            if s>=3: return round(da,1)
        else: s=0; da=None
    print(f'   (foto: mai tre coppie di fila in movimento in {lim} s; ultimi scarti {PROVE[-12:]})'); return 999
def zona(): # dentro il riquadro dell'anteprima, a destra e sotto (come in hlsno.py): al centro gira la rotellina
    b=next((a[2] for a in nodes() if a[1]=='pvideo'),None) or next((a[2] for a in nodes() if a[1]=='pbox'),None); d=adb('exec-out','screencap'); w,h=struct.unpack('<II',d[:8])
    if not b: return None
    x=b[2]-b[0]; y=b[3]-b[1]; return ((b[0]+x*.64)/w,(b[1]+y*.32)/h,(b[0]+x*.95)/w,(b[1]+y*.88)/h)
def scritte(t=None): return [q for q in (txt() if t is None else t) if any(b in q.lower() for b in BRUTTI+('non risponde','connessione assente','limite raggiunto','posto si è liberato','visione in pausa'))]
def righe29(l0,titolo=None): # righe mandate dall'app al pannello: (azione, esito, motivo, titolo)
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[(i.get('action',''),i.get('outcome',''),i.get('err',''),i.get('title','')) for i in json.loads(x.split(' ',1)[1]).get('items',[]) if titolo is None or i.get('title')==titolo]
        except Exception: pass
    return r
def orari29(l0,inizio,titolo): # quando l'app ha scritto le righe che cominciano così (secondi, orologio della TV: è quello di questa macchina)
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[i['t']/1000 for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('title')==titolo and i.get('action','').startswith(inizio)]
        except Exception: pass
    return sorted(r)
def guardo(c,nome,z=ZONA,lim=45,battito=True): # apre il canale dalla lista e aspetta che si veda e (se [battito]) che il pannello lo sappia
    l0=len(log()); p=trova(c); t0=tocca(p) if p else time.time(); t=muove(t0,lim,z); ok(t<999,f'{nome}: il canale si vede',(cur(),scritte()))
    b=fino(lambda:visioni(l0),40) if battito else None
    if battito: ok(b,f'{nome}: il pannello sa che sta guardando',ev29(l0)[-3:])
    print(f'   {nome}: «{c}» si vede dopo {t} s; «sta guardando» dopo {round(b[0]["t"]-t0,1) if b else "MAI"} s; {cur()}'); return l0
def icona(): sh(f'am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {P}/com.kairos.xc.ActivationActivity') # come toccare l'icona dell'app
def recenti(): # si torna all'app com'era rimasta, con il tasto «app recenti»: due volte, e se non basta si tocca la scheda al centro. Vero = l'app è davanti
    for k in range(2):
        sh('input keyevent KEYCODE_APP_SWITCH'); time.sleep(1.5)
        if P in davanti(): return True
    for y in (900,800,1000):
        sh(f'input tap 540 {y}'); time.sleep(2)
        if P in davanti(): return True
    return False
def sveglia(): sh('input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard')
def prepara(): # app da zero, root, registro pulito, niente schermata di blocco al risveglio
    radice(); installa('nuova.apk',False); radice(); sh('logcat -c; locksettings set-disabled true; settings put system screen_off_timeout 1800000'); pannello(); regole(VIVI,'avvio')
    print('   prova: versione',ver(),'; profilo',Q,'; Android',sh('getprop ro.build.version.release').strip(),'; controprova' if CONTRO else '')
def rete(su): # la rete della TV: Wi-Fi e dati tutti e due
    sh('svc wifi enable; svc data enable' if su else 'svc wifi disable; svc data disable')
def inrete(): return ' 1 received' in sh('ping -c 1 -W 1 10.0.2.2') # la TV raggiunge questa macchina
MISURE=[]
def misura29(nome,**k): MISURE.append((nome,k)); print('   MISURA',nome,'·','; '.join(f'{a} {b}' for a,b in k.items()))
def chiudi29(nome):
    if Q=='nop': ok(not re.search(r'come (MirkoTeam|MaxPlayer)',log()),'la scena è vera: l\'app non ha riconosciuto nessun profilo')
    print('   MISURE:'); [print('     ',n,'·','; '.join(f'{a} {b}' for a,b in k.items())) for n,k in MISURE]; fine(nome)
