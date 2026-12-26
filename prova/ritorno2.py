# B. IL RITORNO: il canale ha imparato l'HLS (il suo TS si fermava). Poi l'HLS si rompe (404, 403, pochi secondi e basta) e il TS è di nuovo
# buono: si deve tornare al TS da soli, con tutti e due i profili, senza mai «Collegamento rifiutato». E un solo intoppo di 25 secondi del
# TS non deve spostare il canale sull'HLS per sempre.
exec(open('prova/comuni27.py').read())
# (nome, canale, come si rompe l'HLS, entro quanti secondi, per quanto si deve muovere senza fermarsi: l'HLS «corto» e «lungo» da solo dà
# al massimo 8 e 24 secondi, quindi 45 secondi di fila vogliono dire che si è tornati al TS)
C=[('Torna quattro',61,'404',35,20),('Torna tre',62,'403',35,20),('Torna corto',63,'corto',60,45),('Torna lungo',64,'lungo',75,45)]
def apri(c): p=trova(c); a=nap(); return a,(tocca(p) if p else time.time())
def giri(a,n): # quante volte l'HLS è stato riaperto da capo: ogni volta richiede di nuovo il suo primo pezzo
    v=re.findall(rf'^PEZZO {n} (\d+)',log()[a:],re.M); return max([v.count(x) for x in set(v)] or [0])
def torna(t0,limite,tieni=20): # secondi prima che si muova e resti in movimento per [tieni] secondi; e i messaggi visti intanto
    da=None; m=[]; giri=0
    while time.time()-t0<limite+tieni:
        t=time.time()-t0; s=simuove() and t>=2.5; giri+=1 # prima di 2,5 secondi cambia la schermata, non il video
        da=(t if da is None else da) if s else None
        if da is not None and time.time()-t0-da>=tieni: break
        if da is None and t>limite: break
        if giri%3==0: m+=[q for q in brutto() if q not in m]
    return (round(da,1) if da is not None else 999),m
def sec(a,n,t0): return [f'{q[0]} {float(q[1])-t0:.0f}' for q in dalog(a,f'{n}.')]
def giro(nome,rc):
    global bad
    RC={**rc,'preview':'off'}; installa('nuova.apk',False); radice(); sh('logcat -c')
    regole({50:{'ts':'vivo','hls':'ok'},**{n:{'ts':'rotto27','hls':'ok'} for _,n,_,_,_ in C},65:{'ts':'intoppo0','hls':'ok'},66:{'ts':'intoppo20','hls':'ok'},67:{'ts':'carica','hls':'ok'}},nome)
    start(RC); a,t0=apri('Canale Vivo'); t=partenza(t0,30); print(f'   {nome}: canale normale',t); ok(t<20,f'{nome}: canale normale parte',t); lista()
    # impara l'HLS
    # se è passata all'HLS dopo una prova sola del TS, l'app scrive «once-hls» (poteva essere un attimo del server) e lo ricorda se succede di
    # nuovo almeno 10 minuti dopo (FermoMemo.GAP_MS): in quel caso si aspetta e si riapre il canale, come il cliente che ci torna più tardi
    def impara(c,n,giro):
        a,t0=apri(c); t,m=torna(t0,45,14); time.sleep(3); print(f'   {nome} {c}: impara{giro}, si muove dopo {t} s; {sec(a,n,t0)}'); ok(t<999 and any('m3u8' in q for q in sec(a,n,t0)),f'{nome} {c}: con il TS fermo va in HLS da solo',sec(a,n,t0)); lista()
    def ricorda(n): return f'"p1:{n}":"fmt-hls' in memoria()
    for c,n,h,_,_ in C: impara(c,n,'')
    dopo=[(c,n) for c,n,_,_,_ in C if not ricorda(n) and f'"p1:{n}":"once-hls' in memoria()]
    if dopo: print('   una prova sola, si torna fra più di 10 minuti:',dopo,memoria()); time.sleep(630)
    for c,n in dopo: impara(c,n,' (seconda volta)')
    print('   memoria',memoria()); ok(memoria().count('fmt-hls')>=4,f'{nome}: i quattro canali ricordano l\'HLS',memoria())
    # il TS dà il primo fotogramma e poi resta a caricare (non è «immagine ferma con l'audio»): l'HLS è buono e ci si deve arrivare lo stesso
    a,t0=apri('Resta a caricare'); t,m=torna(t0,60,14); print(f'   {nome} Resta a caricare: si muove dopo {t} s; {sec(a,67,t0)}; messaggi {m}'); nota(t<=60,f'{nome} Resta a caricare: arriva da solo all\'HLS (la 4.1.24 non ci arriva: non è un peggioramento)',(t,sec(a,67,t0))); lista()
    # l'HLS si rompe, il TS è buono
    regole({50:{'ts':'vivo','hls':'ok'},**{n:{'ts':'vivo','hls':h} for _,n,h,_,_ in C},65:{'ts':'intoppo0','hls':'ok'},66:{'ts':'intoppo20','hls':'ok'},67:{'ts':'carica','hls':'ok'}},nome)
    for c,n,h,lim,tieni in C:
        a,t0=apri(c); l0=len(log()); t,m=torna(t0,lim+30,tieni); o=sec(a,n,t0); print(f'   {nome} {c} (HLS {h}, TS buono): va per davvero dopo {t} s; richieste {o}; HLS riaperto {giri(l0,n)} volte; messaggi {m}; {cur()}')
        if t==999: shot(f'{nome}-{n}-bloccato')
        ok(t<=lim,f'{nome} {c}: torna al TS e si vede entro {lim} s',(t,o)); ok(any(q.startswith(f'{n}.ts') for q in o),f'{nome} {c}: è tornato a chiedere il TS',o)
        ok(not m,f'{nome} {c}: nessun messaggio mentre il TS va',m)
        # la 4.1.27 dimentica l'HLS quando il TS è andato bene per 10 secondi, o per 60 se quell'HLS un po' di immagine la dava (FermoFmt.need):
        # si resta a guardare, come un cliente, e la volta dopo deve bastare una sola apertura
        v=[float(q[1]) for q in dalog(a,f'{n}.ts')]; time.sleep(max(0,v[-1]+85-time.time()) if v and h in ('corto','lungo') else 0)
        ok('Player' in cur(),f'{nome} {c}: resta nel lettore',cur()); print('   memoria',memoria()); lista()
        a,t0=apri(c); t2,m=torna(t0,40,tieni); o=sec(a,n,t0); print(f'   {nome} {c} seconda apertura: {t2} s; {o}; messaggi {m}'); ok(t2<=20,f'{nome} {c}: la seconda apertura parte (entro 20 s)',(t2,o)); ok([q.split()[0] for q in o]==[f'{n}.ts'],f'{nome} {c}: la seconda apertura va subito sul TS, una volta sola',o); ok(not m,f'{nome} {c}: seconda apertura senza messaggi',m); lista()
    print('   memoria',memoria())
    # un solo intoppo del TS: 25 secondi muto all'apertura (canale 65), 25 secondi muto dopo 20 di visione (canale 66). Poi il TS è sempre buono
    for c,n in (('Stallo inizio',65),('Stallo dopo',66)):
        a,t0=apri(c); time.sleep(10 if n==65 else 25); t,m=torna(t0,90,20); o=sec(a,n,t0); print(f'   {nome} {c}: con l\'intoppo va dopo {t} s; {o}; messaggi {m}'); ok(t<999,f'{nome} {c}: passato l\'intoppo il canale si vede',(t,o)); lista()
        for v in (2,3):
            a,t0=apri(c); t,m=torna(t0,40,12); o=sec(a,n,t0); print(f'   {nome} {c} apertura {v}: {t} s; {o}'); ok(t<=20,f'{nome} {c} apertura {v}: si vede',(t,o)); ok(not any('m3u8' in q for q in o),f'{nome} {c} apertura {v}: resta sul TS, non è finito sull\'HLS per sempre',(o,memoria())); lista()
    time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][-40:])
    ok(not crash(),f'{nome}: nessuna chiusura improvvisa',sh('logcat -d -b crash')[:2500])
Q=os.environ.get('PROFILO','')
if Q!='mxp': giro('MirkoTeam',MT)
if Q!='mt': giro('MaxPlayer',MXP)
fine('ritorno2')
