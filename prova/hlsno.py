# O. «FORMATO HLS» ACCESO E L'HLS CHE NON SI APRE (29 dicembre 2026; il titolare, con il video di un'anteprima nera: «già attivato hls e non
# va»). Il pannello finto ha «Formato HLS» acceso; ogni canale ha il TS buono (tranne «Hls spento») e un HLS diverso:
#  «Hls manca» 404, «Hls vieta» 403, «Hls muto» (risponde e poi tace), «Hls buono», «Hls occupato» (458 per 3 secondi, poi buono),
#  «Hls svelto» 403 ma con due OK di fila (lo schermo intero arriva mentre l'anteprima sta ancora provando), «Hls spento» 404 in tutti e due,
#  «Hls rifiuta» 403 in tutti e due (non è il formato, è la linea), «Hls pieno» 458 per sempre: dopo 5 secondi si passa al TS.
# (29 dicembre 2026 sera, «cinque secondi di nero», giudizi5.py: l'HLS muto e la linea occupata si lasciano dopo 5 secondi e non più 15; e un canale andato
# con il TS per dieci secondi riparte da lì finché l'app resta aperta. Per questo dove si riapre un canale già visto prima si riavvia l'app)
#  «Hls assente» 404 in HLS e 403 in TS: la linea è in uso altrove e l'HLS non c'è: deve uscire «Collegamento rifiutato» (prima la rotellina non finiva mai).
# Per ognuno: anteprima e poi OK per lo schermo intero (primo giro), poi direttamente a schermo intero (secondo giro, anteprima spenta).
#  - manca, vieta, muto, svelto: l'app passa da sola al TS, il canale si vede, allargando non si ricomincia dall'HLS, un collegamento alla volta;
#  - buono e occupato: mai una richiesta del TS;
#  - spento: poche prove del TS, niente avanti e indietro senza fine;
#  - rifiuta: il TS si prova una volta, poi il messaggio di sempre («Collegamento rifiutato», «Anteprima non disponibile») e la riga «non risolto»;
#  - le righe per il pannello: il rifiuto dell'HLS si vede («riaperto con l'altro formato», fmt hls, HTTP 404) e poi c'è «risolto»; mai «non risolto».
#  - con «x.fermo» spenta è come nella 4.1.24: resta sull'HLS.
# Controprova con la 4.1.24: con «Hls manca» e «Hls vieta» il canale resta nero, in anteprima e a schermo intero, e l'HLS buono si vede.
exec(open('prova/comuni27.py').read())
CONTRO=os.environ.get('CONTRO',''); Q=os.environ.get('PROFILO','mt')
RC={**O['mxp' if Q=='mxp' else 'mt'],'x.vero':'on','o.liveFmt':'hls'} # la scorta è quella vera del profilo
N={'Canale Vivo':50,'Hls manca':401,'Hls vieta':402,'Hls muto':403,'Hls buono':404,'Hls occupato':405,'Hls svelto':406,'Hls spento':407,'Hls rifiuta':408,'Hls pieno':409,'Hls assente':410}
R={50:{'ts':'vivo','hls':'ok'},401:{'ts':'vivo','hls':'404'},402:{'ts':'vivo','hls':'403'},403:{'ts':'vivo','hls':'muto'},404:{'ts':'vivo','hls':'ok'},405:{'ts':'vivo','hls':'occupato3'},406:{'ts':'vivo','hls':'403'},407:{'ts':'404','hls':'404'},408:{'ts':'403','hls':'403'},409:{'ts':'vivo','hls':'occupato600'},410:{'ts':'403','hls':'404'}}
# secondi, visti dal server, fra la prima richiesta dell'HLS e la prima del TS: 404 subito; 403 al secondo rifiuto di fila (il primo ha i tentativi
# di sempre del lettore, tre secondi, e la pausa del profilo, fino a due); muto 5 secondi più 0,8 di pausa; occupato 5 secondi più la pausa in corso
CAMBIO={'Hls manca':2.5,'Hls vieta':8,'Hls svelto':8,'Hls muto':8,'Hls pieno':10.5}
VOLTO={'Hls manca':('error','HTTP 404'),'Hls vieta':('error','HTTP 403'),'Hls svelto':('error','HTTP 403'),'Hls muto':('stall','non parte in 5 s'),'Hls pieno':('error','HTTP 458')}
MIS={}
def chieste(l0,n,t0): # le richieste per il canale [n] dal punto [l0] del registro: (formato, secondi dal tocco, risposta)
    return [(f,round(float(t)-t0,1),c) for f,t,c in re.findall(rf'^(?:APRE|LISTA) {n}\.(ts|m3u8) (\S+) ?(\S*)',log()[l0:],re.M)]
def corta(q): # l'elenco in poche parole: «m3u8 404 x4 (0.4-3.6)»
    g=[]
    for f,t,c in q:
        if g and g[-1][0]==(f,c): g[-1][2]=t; g[-1][3]+=1
        else: g.append([(f,c),t,t,1])
    return ', '.join(f'{k[0]} {k[1]} x{x} ({a}-{b})' if x>1 else f'{k[0]} {k[1]} ({a})' for k,a,b,x in g) or 'nessuna'
def cambio(q): # secondi fra la prima richiesta dell'HLS e la prima del TS
    h=next((t for f,t,_ in q if f=='m3u8'),None); s=next((t for f,t,_ in q if f=='ts'),None); return None if h is None or s is None else round(s-h,1)
def giri(q): return sum(1 for a,b in zip(q,q[1:]) if a[0]=='m3u8' and b[0]=='ts') # quante volte si passa dall'HLS al TS
def insieme(l0): return max([int(x) for x in re.findall(r'^COLLEGATI (\d+)',log()[l0:],re.M)] or [0]) # collegamenti TS aperti nello stesso momento
def righe(l0,titolo):
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('title')==titolo]
        except Exception: pass
    return r
def zona(): # dentro il riquadro, a destra e sotto: al centro gira la rotellina (nel giro 52413389164 la prova la prendeva per un video che va), in alto c'è la scritta
    b=next((a[2] for a in nodes() if a[1]=='pvideo'),None) or next((a[2] for a in nodes() if a[1]=='pbox'),None); d=adb('exec-out','screencap'); w,h=struct.unpack('<II',d[:8])
    if not b: return None
    x=b[2]-b[0]; y=b[3]-b[1]; return ((b[0]+x*.64)/w,(b[1]+y*.32)/h,(b[0]+x*.95)/w,(b[1]+y*.88)/h)
def segna(dove,c,t,q): MIS[(dove,c)]=(t,cambio(q)); print(f'   {dove} «{c}»: immagine dopo {t if t<999 else "MAI"} s; dall\'HLS al TS {cambio(q)} s; richieste: {corta(q)}')
def giudica(dove,c,t,q,l0,t0):
    if CONTRO: return
    n=N[c]; dopo=[x for x in q if x[0]=='ts']; k=insieme(l0)
    ok(t<999,f'{dove} {c}: il canale si vede',corta(q))
    if c in CAMBIO:
        ok(cambio(q) is not None and cambio(q)<=CAMBIO[c],f'{dove} {c}: dall\'HLS al TS entro {CAMBIO[c]} s',cambio(q))
        if dopo: ok(t>=dopo[0][1]-0.5,f'{dove} {c}: la misura è vera (nessuna immagine prima del TS)',(t,dopo[0][1])); ok(t-dopo[0][1]<=10,f'{dove} {c}: l\'immagine entro 10 s dalla richiesta del TS',(t,dopo[0][1])); ok(not [x for x in q if x[0]=='m3u8' and x[1]>dopo[0][1]],f'{dove} {c}: dal TS non si torna all\'HLS',corta(q))
    else: ok(not dopo,f'{dove} {c}: il TS non si chiede mai',corta(q))
    if c=='Hls muto' and dopo:
        ch=[float(x)-t0 for x in re.findall(rf'^MUTOCHIUSO {n}\.m3u8 (\S+)',log()[l0:],re.M)]; ok(ch and min(ch)<=dopo[0][1]+0.1,f'{dove} {c}: l\'HLS muto è chiuso prima di aprire il TS',(ch,dopo[0][1]))
    ok(k<=1,f'{dove} {c}: un collegamento alla volta',k)
def anteprima(c,lim,svelto=False,testo='anteprima'):
    n=N[c]; p=trova(c); l0=len(log()); t0=tocca(p)
    if svelto: time.sleep(1.2); tocca(p); t=partenza2(t0,lim)
    else: t=partenza2(t0,lim,Z)
    q=chieste(l0,n,t0); dove='due OK svelti' if svelto else testo; segna(dove,c,t,q); giudica(dove,c,t,q,l0,t0); shot(dove.replace(' ','-')+'-'+c.replace(' ','-'))
    if svelto: ok(CONTRO or 'Player' in cur(),f'{dove} {c}: schermo intero',cur()); time.sleep(12); lista(); return
    l1=len(log()); t1=tocca(p)
    if t>=999: # nero nel riquadro: a schermo intero?
        t=partenza2(t1,lim); q=chieste(l1,n,t1); segna('dal riquadro nero',c,t,q); lista(); return
    k=[int(simuove()) for _ in range(6)]; w=cur(); q=chieste(l1,n,t1); ap=[x for x in re.findall(rf'^APRE {n}\.\S+ \S+ ?\S*',log()[l1:],re.M)]
    print(f'   allargata «{c}»: {w}, in movimento {k}, aperture nuove {ap}')
    if not CONTRO: ok('Player' in w,f'allargata {c}: schermo intero',w); ok(not ap,f'allargata {c}: si continua con lo stesso collegamento',ap); ok(sum(k)>=5,f'allargata {c}: l\'immagine continua',k); ok(insieme(l1)<=1,f'allargata {c}: un collegamento alla volta',insieme(l1))
    time.sleep(12); lista() # dieci secondi buoni: la riga «risolto»
def muto_allargato(c='Hls muto'): # anteprima muta allargata dopo 2 secondi e mezzo: i 5 secondi continuano, non ricominciano
    start({**RC,'preview':'click'}); n=N[c]; p=trova(c); l0=len(log()); t0=tocca(p); time.sleep(2.5); tocca(p); t=partenza2(t0,LIM); q=chieste(l0,n,t0); segna('muta allargata',c,t,q)
    ok(cambio(q) is not None and cambio(q)<=CAMBIO[c]+1,f'muta allargata {c}: dall\'HLS al TS entro {CAMBIO[c]+1} s',cambio(q)); ok(t<999,f'muta allargata {c}: il canale si vede',corta(q)); ok(insieme(l0)<=1,f'muta allargata {c}: un collegamento alla volta',insieme(l0)); time.sleep(12); lista()
def intero(c,lim,testo='schermo intero'):
    n=N[c]; p=trova(c); l0=len(log()); t0=tocca(p); t=partenza2(t0,lim); q=chieste(l0,n,t0); segna(testo,c,t,q); giudica(testo,c,t,q,l0,t0); time.sleep(12)
    if not CONTRO: b=brutto(); ok(not b,f'{testo} {c}: nessun messaggio di errore',b)
    lista()
def pannello(dove,l0,quali): # le righe arrivate al pannello finto in questo giro
    time.sleep(25)
    for c in quali:
        r=righe(l0,c); print(f'   righe {dove} «{c}»:',[(i.get('problem'),i.get('fmt'),i.get('action'),i.get('outcome'),i.get('err')) for i in r])
        if CONTRO: continue
        g=[i for i in r if (i.get('action') or '').startswith("riaperto con l'altro formato")]; s=[i for i in r if i.get('action')=='altro formato (TS)' and i.get('outcome')=='risolto']
        ok(not [i for i in r if i.get('outcome')=='non risolto'],f'righe {dove} {c}: mai «non risolto»',r)
        if c in VOLTO:
            k,e=VOLTO[c]; ok(len(g)==1 and g[0].get('problem')==k and g[0].get('fmt')=='hls' and e in (g[0].get('err') or ''),f'righe {dove} {c}: l\'HLS che non va si vede ({k}, hls, {e})',g); ok(len(s)==1,f'righe {dove} {c}: poi «risolto», una volta',s)
        else: ok(not g and not s,f'righe {dove} {c}: nessun cambio di formato',g+s)
def spento(dove,c,secondi):
    n=N[c]; p=trova(c); l0=len(log()); t0=tocca(p)
    if dove=='anteprima': time.sleep(secondi)
    else:
        fino_a=t0+secondi; m=Messaggi(); time.sleep(max(0,fino_a-time.time())); print('   messaggi',m.fine())
    q=chieste(l0,n,t0); print(f'   {dove} «{c}»: richieste in {secondi} s: {corta(q)}'); ok(1<=giri(q)<=2,f'{dove} {c}: il TS si prova una volta, e di nuovo solo dopo un minuto',giri(q))
    if dove=='anteprima':
        l1=len(log()); t1=tocca(p); time.sleep(40); q=chieste(l1,n,t1); print(f'   dal riquadro spento allo schermo intero, 40 s: {corta(q)}'); ok(giri(q)<=2,f'allargata {c}: niente avanti e indietro',giri(q)); ok('Player' in cur(),f'allargata {c}: schermo intero',cur())
    lista()
def dopo_spento(dove): # si esce da un canale spento, dove l'app ha appena lasciato anche il TS, e si apre «Hls vieta»: i suoi due 403 valgono lo stesso. Nel
    # giro 52417540802 un canale così aspettava 30 secondi sull'HLS: per 40 secondi un 403 valeva come «linea ancora occupata»
    start({**RC,'preview':'click' if dove=='anteprima' else 'off'}) # «Hls vieta» si è già visto con il TS: senza riavviare si ripartirebbe da lì
    l0=len(log()); p=trova('Hls spento'); t0=tocca(p); time.sleep(10); lista(); q=chieste(l0,407,t0); print(f'   {dove}, canale spento prima: {corta(q)}'); ok(giri(q)==1,f'{dove}: sul canale spento il TS è stato provato e lasciato',giri(q))
    if dove=='anteprima': anteprima('Hls vieta',LIM,testo='anteprima dopo un canale spento')
    else: intero('Hls vieta',LIM,testo='schermo intero dopo un canale spento')
def rifiuta(dove,c='Hls rifiuta',secondi=60): # il server rifiuta la linea con tutti e due i formati: ci si ferma con il messaggio, come sempre
    n=N[c]; p=trova(c); l0=len(log()); t0=tocca(p); v=None; frase='anteprima non disponibile' if dove=='anteprima' else 'collegamento rifiutato'
    while v is None and time.time()-t0<secondi: v=round(time.time()-t0,1) if any(frase in x.lower() for x in txt()) else None; time.sleep(1)
    q=chieste(l0,n,t0); print(f'   {dove} «{c}»: «{frase}» dopo {v} s; richieste: {corta(q)}'); ok(v is not None,f'{dove} {c}: esce il messaggio di sempre',v); ok(giri(q)==1,f'{dove} {c}: il TS si prova una volta',giri(q)); shot(dove.replace(' ','-')+'-Hls-rifiuta')
    if dove!='anteprima':
        # l'app manda le righe col battito, o entro un minuto: si aspetta quello (nel giro 52431265858 la riga è arrivata appena dopo i 25 secondi fissi di prima)
        fino_a=time.time()+80; r=[]
        while time.time()<fino_a and not [i for i in r if i.get('outcome')=='non risolto']: time.sleep(5); r=righe(l0,c)
        time.sleep(10); r=righe(l0,c); print('   righe',[(i.get('problem'),i.get('fmt'),i.get('action'),i.get('outcome'),i.get('err')) for i in r]); ok(len([i for i in r if i.get('outcome')=='non risolto'])==1,f'{dove} {c}: una riga «non risolto»',r)
    lista()
radice(); installa('nuova.apk',False); radice(); sh('logcat -c'); LIM=40
# --- primo giro: anteprima, poi OK
regole(R,'anteprima'); start({**RC,'preview':'click'}); print('   prova: versione',ver(),'; profilo',Q,'; controprova' if CONTRO else '')
p=trova('Canale Vivo'); tocca(p); time.sleep(6); Z=zona(); ok(Z,'il riquadro dell\'anteprima c\'è',txt()[:20]); print('   riquadro',Z); tap('Hls buono',6) # si cambia riga: poi «Canale Vivo» riparte da capo
g0=len(log()); GIRO=['Canale Vivo','Hls manca','Hls vieta','Hls muto','Hls buono','Hls occupato']+([] if CONTRO else ['Hls pieno'])
regole(R,'anteprima 2')
for c in GIRO: anteprima(c,LIM)
anteprima('Hls svelto',LIM,svelto=True); pannello('anteprima',g0,GIRO+['Hls svelto'])
if not CONTRO: spento('anteprima','Hls spento',75); rifiuta('anteprima'); dopo_spento('anteprima'); muto_allargato()
# --- secondo giro: subito schermo intero
regole(R,'intero'); start({**RC,'preview':'off'}); g1=len(log())
for c in GIRO: intero(c,LIM)
pannello('schermo intero',g1,GIRO)
if not CONTRO:
    spento('schermo intero','Hls spento',75); rifiuta('schermo intero'); rifiuta('schermo intero','Hls assente'); dopo_spento('schermo intero')
    # --- con «x.fermo» spenta è come nella 4.1.24: si resta sull'HLS
    for dove,pv in (('anteprima','click'),('schermo intero','off')):
        start({**RC,'preview':pv,'x.fermo':'off'}); p=trova('Hls manca'); l0=len(log()); t0=tocca(p); time.sleep(20); q=chieste(l0,401,t0); print(f'   x.fermo spenta, {dove}: {corta(q)}'); ok(q and not [x for x in q if x[0]=='ts'],f'x.fermo spenta, {dove}: mai il TS, come nella 4.1.24',corta(q)); lista()
print('   SECONDI (prima immagine dal tocco; dall\'HLS al TS):'); [print(f'     {d} · {c}: {t if t<999 else "mai"} s; {x if x is not None else "-"}') for (d,c),(t,x) in MIS.items()]
if CONTRO:
    nere=[(d,c) for (d,c),(t,_) in MIS.items() if c in ('Hls manca','Hls vieta') and t>=999]; buone=[(d,c) for (d,c),(t,_) in MIS.items() if c=='Hls buono' and t<999]; ts=chiesti(g0,401)
    if len(nere)==6 and len(buone)==2 and not ts: print(f'ERRORE controprova completa {ver()}: con l\'HLS che manca o vietato il canale resta nero in anteprima e a schermo intero, il TS non si chiede mai')
    else: print('CONTROPROVA INCOMPLETA: nere',nere,'; HLS buono visto',buone,'; TS chiesto',ts)
    bad+=1
fine('hlsno')
