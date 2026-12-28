# A. canali LENTI A PARTIRE: il TS dà i primi fotogrammi, poi l'immagine resta ferma 5 o 8 secondi con l'audio che va, e poi parte DA SOLA,
# a ogni apertura. L'HLS del canale: buono, 404, 403, muto. Il canale si deve vedere sempre, mai più lento della 4.1.24 (misurata qui, con
# lo stesso server finto) più [MARGINE] secondi, e la seconda apertura non deve essere peggio della prima.
exec(open('prova/comuni27.py').read())
MARGINE=5
C=[('Lento5 buono',51,5,'ok'),('Lento5 manca',52,5,'404'),('Lento5 vieta',53,5,'403'),('Lento5 muto',54,5,'muto'),('Lento8 buono',55,8,'ok'),('Lento8 manca',56,8,'404'),('Lento8 vieta',57,8,'403'),('Lento8 muto',58,8,'muto')]
TV=os.environ.get('CASI')=='lentitv' or os.path.basename(sys.argv[0])=='lentitv.py'
if TV: C=[(c.replace('Lento','Tv'),n+100,g,h) for c,n,g,h in C]
regole({n:{'ts':f'{"pesante" if TV else "lento"}{g}','hls':h} for _,n,g,h in C}|{50:{'ts':'vivo','hls':'ok'}})
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'} # OK apre subito lo schermo intero: si misura dal tocco
def apri(c,n,limite):
    p=trova(c)
    if not p: return 999,[],''
    # partenza2, la misura più solida (comuni27): con quella di prima, nel giro 52243060522, «Lento8 muto» dava 10,3 secondi a un'apertura e
    # 14,6 a quella dopo, dove la riga dell'app («ferma, ripartito», 9 secondi) è di 12,1 secondi dopo l'apertura
    a=nap(); t0=tocca(p); t=partenza2(t0,limite); return t,[f'{q[0]} {float(q[1])-t0:.1f}' for q in dalog(a,f'{n}.')],cur()
radice()
# 1. la 4.1.24 di oggi: il metro
installa('v24.apk',False); start(RC); print('   metro: versione',ver()); metro={}
apri('Canale Vivo',50,30); lista()
for c,n,g,h in C:
    if h not in ('ok','404'): continue
    for v in (1,2):
        t,o,w=apri(c,n,60); print(f'   4.1.24 {c} apertura {v}: si muove dopo {t} s; richieste {o}; {w}'); metro.setdefault(g,[]).append(t); lista()
for g in metro: metro[g]=max([t for t in metro[g] if t<999] or [g+12])
print('   metro (la più lenta delle aperture della 4.1.24):',metro)
# 2. la versione nuova
installa('nuova.apk'); sh('logcat -c'); start(RC); print('   prova: versione',ver())
t,o,w=apri('Canale Vivo',50,30); print('   canale normale',t,o,w); ok(t<15,'canale normale: parte',(t,o)); lista()
for c,num,g,h in C: # («n» è il contatore delle foto di shot(): qui il numero del canale ha un altro nome, se no dopo una foto saliva di uno)
    lim=metro[g]+MARGINE; r=[]; rifatta=False
    while len(r)<2: # un'apertura fuori tempo si rifà una volta (comuni27.rifare)
        v=len(r)+1; t,o,w=misura(apri,c,num,75); pa=PASSO; s,k=guarda(18) if t<999 else (0,1); m=brutto()
        print(f'   {c} (HLS {h}) apertura {v}: si muove dopo {t} s (4.1.24: {metro[g]}); poi si muove {s} volte su {k}; richieste {o}; messaggi {m}; una foto ogni {pa} s')
        if t==999: shot(f'{num}-fermo-{v}')
        ok(t==999 or s>=min(k-1,k*0.75),f'{c} apertura {v}: poi continua a muoversi',(s,k)); ok(not m,f'{c} apertura {v}: nessun messaggio di errore',m); ok('Player' in cur(),f'{c} apertura {v}: resta nel lettore',cur()); lista()
        fuori=t<999 and (t>lim+max(0,pa-1) or (v==2 and t>max(r[0],metro[g])+3+max(0,pa-1)))
        if rifare(rifatta,fuori,f'{c} apertura {v}: {t} s (4.1.24: {metro[g]}, la prima {r[0] if r else t})',o): rifatta=True; continue
        ok(t<999,f'{c} apertura {v}: il canale si vede',o); ok(t<=lim+max(0,pa-1),f'{c} apertura {v}: non più lento della 4.1.24 (al massimo {lim:.1f} s)',(t,o)); r.append(t)
    ok(r[1]<=max(r[0],metro[g])+3+max(0,pa-1),f'{c}: la seconda apertura non è peggio della prima (né della 4.1.24)',(r,metro[g]))
print('   memoria',memoria()); time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][:40])
fine('lentitv' if TV else 'lenti')
