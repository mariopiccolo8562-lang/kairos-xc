# B. IL RITORNO: con il TS fermo l'app passa da sola all'HLS. Poi l'HLS si rompe (404, 403, pochi secondi e basta) e il TS è di nuovo buono:
# si deve tornare al TS da soli, con tutti e due i profili, senza mai «Collegamento rifiutato». E un solo intoppo di 25 secondi del TS non
# deve spostare il canale sull'HLS per sempre.
# Dalla 4.1.27 senza memoria (il titolare: «Togli la memoria») l'HLS non si ricorda più da un'apertura all'altra: ogni apertura riparte dal
# TS. Per questo qui l'HLS si rompe MENTRE lo si guarda, dopo che l'app ci è passata da sola: è l'unico momento in cui un ritorno c'è ancora.
# Dal 29 dicembre 2026 («cinque secondi di nero», giudizi5.py) un canale che all'apertura resta NERO passa all'HLS dopo 5 secondi, e tornandoci si riparte
# da lì finché l'app resta aperta: vale per «Stallo inizio», che è nero per 27 secondi. Per sempre non è: chiusa e riaperta l'app si riparte dal TS.
# Il TS fermo è quello con il peso di una TV vera («rottotv»): l'app ci arriva con la domanda e il cambio dopo 4 secondi.
exec(open('prova/comuni27.py').read())
# (nome, canale, come si rompe l'HLS, entro quanti secondi, per quanto si deve muovere senza fermarsi: l'HLS «corto» e «lungo» da solo dà
# al massimo 8 e 24 secondi, quindi 45 secondi di fila vogliono dire che si è tornati al TS)
# 404 e 403: [entro] sono i secondi senza immagine, da quando si ferma a quando riparte per restare (quello che c'era già in memoria nel
# lettore si vede ancora per qualche secondo dopo la rottura, e lì il cliente non aspetta niente). Corto e lungo: i secondi dalla rottura
C=[('Torna quattro',61,'404',35,20),('Torna tre',62,'403',35,20),('Torna corto',63,'corto',60,45),('Torna lungo',64,'lungo',75,45)]
def apri(c): p=trova(c); a=nap(); return a,(tocca(p) if p else time.time())
def giri(a,n): # quante volte l'HLS è stato riaperto da capo: ogni volta richiede di nuovo il suo primo pezzo
    v=re.findall(rf'^PEZZO {n} (\d+)',log()[a:],re.M); return max([v.count(x) for x in set(v)] or [0])
def torna(t0,limite,tieni=20): # secondi prima che si muova e resti in movimento per [tieni] secondi; i messaggi visti intanto; e il buco senza immagine subito prima
    # i messaggi li legge un filo a parte (comuni27.Messaggi): leggere lo schermo può durare parecchi secondi, e nel giro 52203064952 in quei
    # secondi un buco senza immagine non si vedeva
    # una foto non riuscita non è un'immagine ferma: quella coppia non si conta (adesso le foto sono molte di più, e ne basterebbe una
    # mancata in 45 secondi per far ripartire il conto)
    da=None; visto=None; buco=0; M=Messaggi()
    while time.time()-t0<limite+tieni:
        t=time.time()-t0; a=foto(); time.sleep(1.2); b=foto()
        if a is None or b is None: continue
        s=not nero(b) and scarto(a,b)>MUOVE and t>=2.5 # prima di 2,5 secondi cambia la schermata, non il video
        if s and da is None: da=t; buco=round(t-visto,1) if visto is not None else round(t,1)
        if s: visto=t
        else: da=None
        if da is not None and time.time()-t0-da>=tieni: break
        if da is None and t>limite: break
    return (round(da,1) if da is not None else 999),M.fine(),buco
def sec(a,n,t0): return [f'{q[0]} {float(q[1])-t0:.0f}' for q in dalog(a,f'{n}.')]
def giro(nome,rc):
    global bad
    RC={**rc,'preview':'off'}; installa('nuova.apk',False); radice(); sh('logcat -c')
    R={50:{'ts':'vivo','hls':'ok'},**{n:{'ts':'rottotv','hls':'ok'} for _,n,_,_,_ in C},65:{'ts':'intoppo0','hls':'ok'},66:{'ts':'intoppo20','hls':'ok'},67:{'ts':'carica','hls':'ok'}}; regole(R,nome)
    start(RC); a,t0=apri('Canale Vivo'); t=partenza(t0,30); print(f'   {nome}: canale normale',t); ok(t<20,f'{nome}: canale normale parte',t); lista()
    # il TS dà il primo fotogramma e poi resta a caricare (non è «immagine ferma con l'audio»): l'HLS è buono e ci si deve arrivare lo stesso
    a,t0=apri('Resta a caricare'); t,m,_=torna(t0,60,14); print(f'   {nome} Resta a caricare: si muove dopo {t} s; {sec(a,67,t0)}; messaggi {m}'); nota(t<=60,f'{nome} Resta a caricare: arriva da solo all\'HLS (la 4.1.24 non ci arriva: non è un peggioramento)',(t,sec(a,67,t0))); lista()
    for c,n,h,lim,tieni in C:
        # 1. il TS è fermo: l'app passa da sola all'HLS, e lo si guarda. Qui serve il passaggio fatto dopo 4 secondi, con la domanda (è quello
        # di tutti i giorni, e da lì l'app lascia un HLS guasto prima: contano anche le fermate corte). Se il decoder ha buttato fotogrammi in
        # due secondi diversi l'app non fa la domanda e passa all'HLS dopo i 10 secondi del TS (vedi corte.py): allora si esce e si riapre il
        # canale, una volta. Con un fotogramma solo («saltati 1») dal codice di e090155 la domanda ci deve essere: lì è un errore
        for giro2 in (1,2):
            a,t0=apri(c); l0=len(log()); t,m,_=torna(t0,45,14); o=sec(a,n,t0); li=liste(l0,n); dom=len(li)>1 and li[1]-li[0]>=1.2
            print(f'   {nome} {c}: con il TS fermo si muove dopo {t} s; {o}; pezzi HLS {len(pezzi(l0,n))}; domanda {"sì" if dom else "no"}; messaggi {m}')
            ok(t<999 and len(pezzi(l0,n))>=3,f'{nome} {c}: con il TS fermo va in HLS da solo',o); ok(not m,f'{nome} {c}: nessun messaggio mentre passa all\'HLS',m)
            if dom or giro2==2: break
            b=buttati(l0,c,10)
            if b and b[0]==1: ok(False,f'{nome} {c}: un solo fotogramma buttato dal decoder non toglie più la domanda (qui niente domanda, e la riga dell\'app dice «saltati 1»)',b[1][:140])
            else: nota(False,f'{nome} {c}: passata all\'HLS senza la domanda, dopo i 10 secondi del TS: si riapre il canale',(b,righe27(l0,c)[:3]))
            lista()
        # 2. adesso, mentre si guarda, l'HLS si rompe e il TS torna buono
        R[n]={'ts':'vivo','hls':h}; regole(R,nome); a=nap(); l0=len(log()); t0=time.time(); t,m,buco=torna(t0,lim+40,tieni); o=sec(a,n,t0)
        print(f'   {nome} {c} (HLS {h}, TS buono): va per davvero {t} s dopo la rottura, dopo {buco} s senza immagine; richieste {o}; HLS riaperto {giri(l0,n)} volte; messaggi {m}; {cur()}')
        if t==999: shot(f'{nome}-{n}-bloccato')
        if h in ('404','403'): ok(t<999 and buco<=lim,f'{nome} {c}: torna al TS, senza immagine al massimo {lim} s',(t,buco,o))
        else: ok(t<=lim,f'{nome} {c}: torna al TS e si vede entro {lim} s',(t,o))
        ok(any(q.startswith(f'{n}.ts') for q in o),f'{nome} {c}: è tornato a chiedere il TS',o); ok(not m,f'{nome} {c}: nessun messaggio mentre il TS va',m)
        ok('Player' in cur(),f'{nome} {c}: resta nel lettore',cur()); A=appunti(); print('   appunti',A)
        # lasciato l'HLS, che lì non serve è scritto subito (prima solo dopo dieci secondi buoni con il TS)
        # (giro con il codice di 9d071f2) lasciato senza una prova (linea occupata, lista che non va avanti) l'appunto è «slow-hls»; fino a
        # 5fded4f era «busy-hls». Con la prova (404) resta «no-hls»
        ok(A.get(str(n)) in ('no-hls','slow-hls'),f'{nome} {c}: lasciato l\'HLS, l\'appunto «non serve» è già sul disco',A); lista()
        # 3. la volta dopo: dal TS, una sola apertura, e niente domanda (il TS va)
        a,t0=apri(c); t2,m,_=torna(t0,40,tieni); o=sec(a,n,t0); print(f'   {nome} {c} seconda apertura: {t2} s; {o}; messaggi {m}'); ok(t2<=20,f'{nome} {c}: la seconda apertura parte (entro 20 s)',(t2,o)); ok([q.split()[0] for q in o]==[f'{n}.ts'],f'{nome} {c}: la seconda apertura va subito sul TS, una volta sola',o); ok(not m,f'{nome} {c}: seconda apertura senza messaggi',m); lista()
    print('   memoria',memoria()); ok(not ricordi(),f'{nome}: sul disco nessun ricordo di che cosa è servito (solo appunti «no-» e «busy-»)',ricordi())
    # un solo intoppo del TS: 25 secondi muto all'apertura (canale 65), 25 secondi muto dopo 20 di visione (canale 66). Poi il TS è sempre buono
    for c,n in (('Stallo inizio',65),('Stallo dopo',66)):
        a,t0=apri(c); time.sleep(10 if n==65 else 25); t,m,_=torna(t0,90,20); o=sec(a,n,t0); print(f'   {nome} {c}: con l\'intoppo va dopo {t} s; {o}; messaggi {m}'); ok(t<999,f'{nome} {c}: passato l\'intoppo il canale si vede',(t,o)); lista()
        for v in (2,3):
            a,t0=apri(c); t,m,_=torna(t0,40,12); o=sec(a,n,t0); print(f'   {nome} {c} apertura {v}: {t} s; {o}'); ok(t<=20,f'{nome} {c} apertura {v}: si vede',(t,o))
            if n==65: ok(t<=6 and o and all('m3u8' in q for q in o),f'{nome} {c} apertura {v}: si riparte dal formato che andava, entro 6 s',(t,o))
            else: ok(not any('m3u8' in q for q in o),f'{nome} {c} apertura {v}: resta sul TS, non è finito sull\'HLS per sempre',(o,memoria()))
            lista()
        if n==65: # chiusa e riaperta l'app, dal TS
            start(RC); a,t0=apri(c); t,m,_=torna(t0,40,12); o=sec(a,n,t0); print(f'   {nome} {c} app riaperta: {t} s; {o}'); ok(t<=20 and [q.split()[0] for q in o]==[f'{n}.ts'],f'{nome} {c} con l\'app riaperta: di nuovo dal TS, non è finito sull\'HLS per sempre',(t,o,memoria())); lista()
    time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][-40:])
    ok(not crash(),f'{nome}: nessuna chiusura improvvisa',sh('logcat -d -b crash')[:2500])
Q=os.environ.get('PROFILO','')
if Q!='mxp': giro('MirkoTeam',MT)
if Q!='mt': giro('MaxPlayer',MXP)
fine('ritorno2')
