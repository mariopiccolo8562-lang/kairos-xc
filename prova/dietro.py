# I. IL CANALE SCELTO NON SI PUÒ APRIRE, E QUELLO DI PRIMA SI FERMA DIETRO LA SCRITTA (ritocchi del 28 dicembre, codice di e090155).
# Il cliente guarda «Dietro uno». Intanto il pannello sposta nell'Area riservata la categoria del canale dopo, «Dietro tolto» (voce
# «x.areaCat»: arriva con il battito, e l'app rilegge le liste che ha già, senza riscaricarle). Il cliente preme «avanti»: il canale scelto
# non si può più aprire, esce la scritta «Canale non più disponibile: scegline un altro» e sotto resta a video «Dietro uno», che va.
# Poi «Dietro uno» si ferma: immagine ferma con l'audio che va, come sui canali guasti.
#  - la 4.1.24 dopo 10 secondi lo riapre da sola, e il canale torna a vedersi;
#  - la 4.1.27 della seconda revisione (8dbd58b) no: lo prendeva per «il canale che il cliente ha già lasciato», non lo riapriva più e
#    restava fermo sotto la scritta finché il cliente non sceglieva un altro canale;
#  - da e090155 si riapre di nuovo, come nella 4.1.24 (PlayerActivity: fermoGone; Fermo.changing).
# Si misura prima la 4.1.24 (il metro) e poi la versione nuova, con lo stesso server finto: la nuova deve fare come lei. La controprova gira
# con la 4.1.27 di 8dbd58b: lì la prova deve trovare l'errore, se no non vede il difetto.
# Il flusso «poifermo» (guidati.mjs, file27.sh): 112 secondi di video buono, poi due immagini ogni 14 secondi con l'audio che continua. La
# riapertura trova una diretta buona («vivo»).
# Alla fine la stessa scena con «x.fermo» spenta dal pannello: lì tutto deve restare com'era nella 4.1.24.
# Che cosa NON prova: l'altro ritocco di e090155 (niente domanda sull'HLS mentre il canale nuovo si prepara, e una risposta lenta che non
# passa per quella del canale nuovo). Fra il tasto e l'apertura del canale nuovo sulla TV simulata passano pochi centesimi di secondo: il
# banco non riesce a far cadere lì dentro una domanda. Qui il canale scelto non si prepara affatto: esce la scritta.
exec(open('prova/comuni27.py').read())
BUONI=112 # secondi di video buono di «poifermo» prima che l'immagine si fermi
SOTTO=(0.60,0.66,0.90,0.90) # in basso a destra: la scritta sta al centro e non la copre, e lì il video di prova si muove sempre (c'è il contatore)
A,B,C=('Dietro uno',131),('Dietro tolto',132),('Dietro dopo',133)
PAROLA='notte rosa' # la categoria di «Dietro tolto» si chiama «Notte Rosa» (finto.mjs)
SCRITTA='non più disponibile'
R0={50:{'ts':'vivo','hls':'ok'},131:{'ts':'vivo','hls':'ok'},132:{'ts':'vivo','hls':'ok'},133:{'ts':'vivo','hls':'ok'}}
R1={**R0,131:{'ts':['poifermo','vivo'],'hls':'ok'}}
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'}
def rc(x): json.dump(x,open('rc.tmp','w')); os.replace('rc.tmp','rc.json') # si scrive a parte e si rinomina: il pannello finto non legge mai un file a metà
def regola(): # la regola dell'Area che l'app ha applicato alle liste, com'è scritta sul suo disco («2|notte rosa»)
    return (re.findall(r'name="areaSig">([^<]*)<',sh(f'cat /data/data/{P}/shared_prefs/*.xml')) or [''])[0]
def tasto(k): a=time.time(); sh('input keyevent '+k); return a,time.time()
def scritta(t): return any(SCRITTA in q.lower() for q in t)
def scena(nome,giro,RC=RC): # tutta la scena con l'app installata adesso; i secondi sono dal tocco su «Dietro uno», quelli di «riapre» da quando l'immagine si ferma
    r=dict(t=999,regola=None,scritta=False,testi=[],chiesto=[],sotto=(0,0),ferma=None,riapre=None,ap=[],dopo=(0,0),scritta_dopo=None,brutti=[],poi=None,righe=[])
    # quale tasto va avanti nell'elenco: da «Canale Vivo» si preme «su» e si guarda dal server quale canale chiede l'app
    regole(R0,giro+'0'); p=trova('Canale Vivo'); t0=tocca(p) if p else time.time(); t=partenza2(t0,30); print(f'   {nome}: canale normale, si muove dopo {t} s'); ok(t<20,f'{nome}: il canale normale parte',t)
    a,b=tasto('19'); time.sleep(6); v=[int(k) for k,q in re.findall(r'^APRE (\d+)\.ts (\S+)',log(),re.M) if float(q)>=a]; primo=v[-1] if v else 0
    avanti='19' if primo==A[1] else '20'; print(f'   {nome}: con «su» si apre {primo}: per andare avanti il tasto {avanti}')
    ok(primo in (A[1],C[1]),f'{nome}: i tasti su e giù cambiano canale',(primo,v)); lista()
    # 1. si apre «Dietro uno» dalla lista e lo si guarda
    regole(R1,giro); p=trova(A[0])
    if not p: ok(False,f'{nome}: «{A[0]}» è nella lista',txt()[:12]); return r
    l0=len(log()); t0=tocca(p); t=partenza2(t0,30); r['t']=t; ok(t<20,f'{nome}: «{A[0]}» parte',t)
    if t>=20: lista(); return r
    fermo_da=t0+t+BUONI # più o meno da qui l'immagine di «Dietro uno» è ferma
    # 2. il pannello sposta «Notte Rosa» nell'Area riservata: la regola arriva con il battito e l'app se la scrive. Nel giro di prova
    # 52268009097 i battiti durante la visione sono stati tre in 96 secondi (uno ogni 40 circa, con la 4.1.24 e con la nuova), e la regola
    # era sul disco 46-47 secondi dopo il tocco. Si aspetta fino a 78
    rc({**RC,'x.areaCat':PAROLA})
    visto=False
    while time.time()-t0<78:
        if PAROLA in regola(): visto=True; break
        time.sleep(2)
    r['regola']=round(time.time()-t0,1) if visto else None
    nota(visto,f'{nome}: la regola del pannello risulta scritta sul disco dell\'app (dopo {r["regola"]} s)','in 78 secondi no: si prova lo stesso, la scritta dirà se è arrivata'); time.sleep(1.5)
    # 3. «avanti»: il canale scelto adesso è nell'Area riservata e non si può aprire. Esce la scritta, e al server non si chiede niente
    ta,tb=tasto(avanti); time.sleep(3.5); T=txt(); r['scritta']=scritta(T); r['testi']=T[:8]
    r['chiesto']=[f'TS {x-ta:.1f}' for x in chiesti(l0,B[1])]+[f'HLS {x-ta:.1f}' for x in liste(l0,B[1])]
    # 4. sotto la scritta «Dietro uno» va ancora? Si guarda subito, per una dozzina di secondi, e di nuovo negli ultimi prima che si fermi
    s=k=0; fin=time.time()+12
    while time.time()<min(fin,fermo_da-7): s+=simuove(SOTTO); k+=1
    time.sleep(max(0,fermo_da-25-time.time()))
    while time.time()<fermo_da-7: s+=simuove(SOTTO); k+=1
    r['sotto']=(s,k)
    # 5. adesso l'immagine si ferma (l'audio continua). Si aspetta dal server finto la seconda richiesta del TS di «Dietro uno»: è l'app che lo
    # riapre. Intanto le foto dicono se l'immagine si è fermata davvero (se la visione ha avuto qualche intoppo si ferma un po' dopo)
    time.sleep(max(0,fermo_da+1.5-time.time())); r['ferma']=False
    while time.time()<fermo_da+45 and len(chiesti(l0,A[1]))<2:
        if not simuove(SOTTO): r['ferma']=True
    ap=chiesti(l0,A[1]); r['ap']=[round(x-t0,1) for x in ap]; r['riapre']=round(ap[1]-fermo_da,1) if len(ap)>=2 else None
    # 6. dopo la riapertura (o dopo averla aspettata per niente): si vede? La scritta c'è ancora?
    time.sleep(5); r['dopo']=guarda(9,SOTTO); T2=txt(); r['scritta_dopo']=scritta(T2); r['brutti']=brutto(T2); r['ap']=[round(x-t0,1) for x in chiesti(l0,A[1])]
    # 7. il cliente va avanti di un altro canale: si deve aprire, una volta sola, e vedersi, senza scritte
    l1=len(log()); tc,td=tasto(avanti); time.sleep(7); s3=simuove(SOTTO) or simuove(SOTTO); T3=txt()
    r['poi']=dict(ap=[round(x-tc,1) for x in chiesti(l1,C[1])],altri=[q for q in re.findall(r'^APRE (\d+)\.ts',log()[l1:],re.M) if int(q)!=C[1]],muove=bool(s3),scritta=scritta(T3),brutti=brutto(T3),dove=cur())
    lista(); rc(RC); time.sleep(22) # le righe dell'app arrivano al pannello finto con il battito
    r['righe']=[(x[0],)+tuple(str(y)[:80] for y in q) for x in (A,B,C) for q in righe27(l0,x[0])][-8:] # (canale, azione, esito, motivo), solo quelle di questa scena
    print(f'   {nome}: «{A[0]}» si muove dopo {r["t"]} s; regola sul disco dopo {r["regola"]} s; dopo il tasto: scritta {"sì" if r["scritta"] else "NO"} {r["testi"]}; richieste di «{B[0]}» {r["chiesto"]}')
    print(f'   {nome}: sotto la scritta si muove {r["sotto"][0]} volte su {r["sotto"][1]}; poi l\'immagine è ferma: {"sì" if r["ferma"] else "NO"}; aperture del TS di «{A[0]}» {r["ap"]}; riaperto {r["riapre"]} s dopo che si è fermata (None = mai, in 45 s)')
    print(f'   {nome}: dopo, si muove {r["dopo"][0]} volte su {r["dopo"][1]}; scritta ancora a video: {r["scritta_dopo"]}; messaggi di errore {r["brutti"]}; canale dopo: {r["poi"]}')
    print(f'   {nome}: righe al pannello {r["righe"]}')
    return r
def scena2(nome,giro,RC=RC): # se la regola del pannello non risulta applicata la scena della riapertura non ha misurato niente: si rifà UNA volta da
    # capo. ATTENZIONE, non è il banco: è un difetto dell'app, già nella 4.1.24 (giri 52401365117 e 52411841576). La regola viene CONSEGNATA
    # (riga «CONSEGNA» del pannello finto, 46 secondi dopo il tocco) e l'app la salva, ma ogni tanto non ricontrolla le liste fino al battito
    # dopo: Remote.rc() scrive «cacheRaw» prima di «cache», e un altro filo che passa in mezzo legge ancora le impostazioni di prima. Finché
    # non è corretto qui resta una NOTA, da riportare. Quello che si pretende non cambia: due volte di seguito resta rosso
    r=scena(nome,giro,RC)
    if r['t']>=20 or r['scritta'] or r['regola'] is not None: return r
    nota(False,f'{nome}: l\'app non ha applicato la regola del pannello in 78 secondi (difetto dell\'app, anche nella 4.1.24: vedi scena2), qui non si è misurato niente: la scena si rifà una volta',{k:r[k] for k in ('regola','testi','chiesto','ap')}); start(RC); fin=time.time()+60
    while time.time()<fin and PAROLA in regola(): time.sleep(3) # la regola di prima, arrivata tardi, dev'essere tolta
    return scena(nome,giro+'b',RC)
def va(x): return x[1]>0 and x[0]>=min(x[1]-1,x[1]*0.75) # si muove in quasi tutte le coppie di foto
radice()
# 1. la 4.1.24 di oggi: il metro. Se qui la scena non riesce (niente scritta, immagine che non si ferma, canale non riaperto) non misura niente
installa('v24.apk',False); start(RC); print('   metro: versione',ver()); m=scena2('4.1.24','m')
ok(m['scritta'],'metro: con la 4.1.24 esce la scritta «Canale non più disponibile»',m['testi']); ok(bool(m['ferma']),'metro: l\'immagine del canale di prima si ferma davvero',m['ferma'])
ok(m['riapre'] is not None,'metro: la 4.1.24 riapre da sola il canale di prima fermo dietro la scritta (se no qui non si misura niente)',m['ap'])
# 2. la versione nuova, installata da zero
installa('nuova.apk',False); radice(); sh('logcat -c'); start(RC); print('   prova: versione',ver()); r=scena2('nuova','n'); c=A[0]
ok(r['scritta'],'scelto il canale che non si può più aprire: esce la scritta «Canale non più disponibile»',r['testi'])
ok(not r['chiesto'],'il canale che non si può aprire non si chiede al server',r['chiesto'])
if va(m['sotto']): ok(va(r['sotto']),f'sotto la scritta «{c}» continua ad andare, come nella 4.1.24',(r['sotto'],m['sotto']))
else: nota(va(r['sotto']),f'sotto la scritta «{c}» continua ad andare (con la 4.1.24 qui non si è visto muovere: non si giudica)',(r['sotto'],m['sotto']))
ok(bool(r['ferma']),f'poi l\'immagine di «{c}» si ferma davvero (se no la scena non vale)',r['ferma'])
# la riapertura si giudica solo se la scena è riuscita con tutte e due le app (la scritta, l'immagine che si ferma, e la 4.1.24 che riapre): se
# no l'errore è già scritto qui sopra, e questa riga direbbe una cosa non misurata (conta per la controprova, che cerca proprio questa)
if m['riapre'] is not None and m['scritta'] and r['scritta'] and r['ferma']:
    ok(r['riapre'] is not None and r['riapre']<=m['riapre']+8,f'«{c}», fermo dietro la scritta, si riapre da solo come nella 4.1.24 (lì {m["riapre"]} s dopo che si è fermato; qui al massimo 8 in più)',(r['riapre'],r['ap'],r['righe']))
else: print('   riapertura non giudicata: la scena non è riuscita (vedi gli errori qui sopra)')
if r['riapre'] is not None:
    ok(va(r['dopo']),f'riaperto, «{c}» si vede di nuovo',r['dopo']); ok(len(r['ap'])<=max(2,len(m['ap'])),f'«{c}» non si riapre più volte che nella 4.1.24',(r['ap'],m['ap']))
    nota(r['scritta_dopo']==m['scritta_dopo'],f'dopo la riapertura la scritta è a video come nella 4.1.24 (lì: {m["scritta_dopo"]})',r['scritta_dopo'])
ok(not r['brutti'],'nessun messaggio di errore al posto del canale',r['brutti'])
q=r['poi'] or {}
ok(len(q.get('ap',[]))==1 and not q.get('altri'),f'il canale dopo («{C[0]}») si apre, una volta sola',q); ok(bool(q.get('muove')),f'«{C[0]}» si vede',q); ok(not q.get('scritta') and not q.get('brutti'),f'su «{C[0]}» non resta nessuna scritta',q)
ok(not ricordi(),'sul disco nessun ricordo di che cosa è servito',ricordi()); print('   appunti alla fine',appunti())
# 3. la stessa versione con «x.fermo» spenta dal pannello: lì deve restare tutto com'era nella 4.1.24, anche questa riapertura
# (nella controprova non serve: con «x.fermo» spenta anche la 4.1.27 di 8dbd58b riapriva)
if not os.environ.get('CONTRO'):
    SPENTA={**RC,'x.fermo':'off'}; installa('nuova.apk',False); radice(); start(SPENTA); print('   prova con «x.fermo» spenta: versione',ver()); f=scena2('spenta','s',SPENTA)
    ok(f['scritta'],'«x.fermo» spenta: esce la scritta «Canale non più disponibile»',f['testi']); ok(bool(f['ferma']),f'«x.fermo» spenta: l\'immagine di «{c}» si ferma davvero',f['ferma'])
    if m['riapre'] is not None and m['scritta'] and f['scritta'] and f['ferma']:
        ok(f['riapre'] is not None and f['riapre']<=m['riapre']+8,f'«x.fermo» spenta: «{c}» sotto la scritta si riapre da solo come nella 4.1.24 (lì {m["riapre"]} s dopo che si è fermato)',(f['riapre'],f['ap'],f['righe']))
        if f['riapre'] is not None: ok(va(f['dopo']),f'«x.fermo» spenta: riaperto, «{c}» si vede di nuovo',f['dopo'])
    else: print('   «x.fermo» spenta: riapertura non giudicata, la scena non è riuscita (vedi gli errori qui sopra)')
    q=f['poi'] or {}; ok(len(q.get('ap',[]))==1 and not q.get('altri') and bool(q.get('muove')) and not q.get('scritta') and not q.get('brutti'),f'«x.fermo» spenta: il canale dopo («{C[0]}») si apre una volta sola e si vede',q)
fine('dietro')
