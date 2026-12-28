# F. VISIONI CORTE: lo stesso canale aperto cinque volte di fila e guardato ogni volta meno di mezzo minuto (il cliente che gira fra i canali).
# Senza la memoria dei 14 giorni ogni apertura riparte dall'indirizzo normale: qui si guarda che niente resti a rovinare le aperture dopo.
#  - «Corte fermo»: il TS mostra la prima immagine e poi resta fermo per sempre (con il peso di una TV vera), l'HLS è buono. A ogni apertura
#    si parte dal TS, si chiede l'HLS, si cambia dopo pochi secondi e il canale si vede. Nessun appunto deve spegnere il cambio la volta dopo.
#  - «Corte lento»: il TS resta fermo 8 secondi e poi parte da solo, l'HLS è buono. Si vede a ogni apertura, mai più lento della 4.1.24
#    (misurata qui, con lo stesso server finto) più [MARGINE] secondi.
#  - «Corte guasto»: il TS resta fermo 8 secondi e poi parte da solo, l'HLS dice di esserci e poi non manda niente. La prima visione la paga
#    (è scritto nelle novità); ma in quella stessa visione, anche se corta, l'appunto si deve scrivere: dalla seconda niente più HLS, e il
#    canale si vede come nella 4.1.24.
# I tempi degli appunti qui sono quelli della scorta «mt» del banco (8 secondi prima di partire, come nelle altre prove: vedi comuni27.py):
# l'appunto «l'HLS è partito piano» nasce 9,5 secondi dopo il cambio e si toglie se l'HLS si muove entro 12,5. Con la scorta di serie del
# profilo (2,5 secondi) sarebbero 4 e 7: quelli il banco non li prova.
exec(open('prova/comuni27.py').read())
MARGINE=5
CORTA=26 # secondi della visione di «Corte guasto»: il cambio arriva 7-9 secondi dopo il tocco, l'appunto 9,5-10,5 dopo il cambio
F,L,G=('Corte fermo',111),('Corte lento',112),('Corte guasto',113)
regole({50:{'ts':'vivo','hls':'ok'},111:{'ts':'rottotv','hls':'ok'},112:{'ts':'pesante8','hls':'ok'},113:{'ts':'pesante8','hls':'vuoto'}})
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'} # OK apre subito lo schermo intero: si misura dal tocco
def visione(c,n,dura): # una visione di [dura] secondi, poi si torna alla lista. I tempi sono secondi dal tocco
    p=trova(c)
    if not p: return dict(t=999,ts=[],li=[],pz=[],m=['canale non trovato'],pa=0)
    l0=len(log()); t0=tocca(p); t=partenza(t0,dura-0.5); pa=PASSO; m=brutto() if time.time()-t0<dura-4 or t==999 else []
    time.sleep(max(0,t0+dura-time.time())); w=cur(); r=dict(t=t,ts=[round(x-t0,1) for x in chiesti(l0,n)],li=[round(x-t0,1) for x in liste(l0,n)],pz=[round(x-t0,1) for x in pezzi(l0,n)],m=m,pa=pa,w=w)
    lista(); time.sleep(2); return r
radice()
# 1. la 4.1.24 di oggi: il metro
installa('v24.apk',False); start(RC); print('   metro: versione',ver()); metro={}
visione('Canale Vivo',50,12)
for c,num in (L,G):
    for v in (1,2):
        r=visione(c,num,24); print(f'   4.1.24 {c} apertura {v}: si muove dopo {r["t"]} s; TS {r["ts"]}; liste HLS {r["li"]}'); metro.setdefault(num,[]).append(r['t'])
r=visione(F[0],F[1],28); print(f'   4.1.24 {F[0]}: in 28 secondi si muove dopo {r["t"]} s (999 = mai); TS {r["ts"]}; liste HLS {r["li"]}')
for q in metro: metro[q]=max([t for t in metro[q] if t<999] or [20])
print('   metro (la più lenta delle aperture della 4.1.24):',metro)
# 2. la versione nuova, installata da zero: sul disco nessun appunto
installa('nuova.apk',False); radice(); sh('logcat -c'); start(RC); print('   prova: versione',ver())
r=visione('Canale Vivo',50,14); vivo=r['t']; print('   canale normale: si muove dopo',vivo,'s'); ok(vivo<12,'canale normale: parte',r)
# 2a. TS fermo per sempre, HLS buono: cinque visioni corte. Il cambio all'HLS (il secondo pezzo di video chiesto: il primo è della domanda)
# deve arrivare ogni volta dopo pochi secondi: se arriva dopo i 10 secondi del TS vuol dire che un appunto lo ha spento
c,num=F; presto=8.5+vivo; tempi=[]
for v,dura in enumerate((22,28,20,25,29),1):
    prima=appunti().get(str(num)); r=visione(c,num,dura); t=r['t']; dopo=appunti().get(str(num)); cambio=round(r['pz'][1]-r['ts'][0],1) if len(r['pz'])>1 and r['ts'] else 999; avvio=round(t-r['pz'][1],1) if len(r['pz'])>1 and t<999 else 999
    print(f'   {c} visione {v} di {dura} s: si muove dopo {t} s; TS {r["ts"]}; liste HLS {r["li"][:4]}; cambio all\'HLS {cambio} s dopo il TS; l\'HLS parte in {avvio} s; appunto prima «{prima or ""}» dopo «{dopo or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS, l\'indirizzo normale',r); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); ok('Player' in r['w'],f'{c} apertura {v}: resta nel lettore',r['w'])
    if prima: # l'HLS su questa macchina era partito piano e l'app se l'è scritto: questa apertura dà al TS i suoi 10 secondi. È la regola («a turno»)
        nota(False,f'{c} apertura {v}: non giudicata, c\'era l\'appunto «{prima}» della visione prima (HLS partito piano su questa macchina)',r)
    else:
        if t==999: shot(f'{num}-fermo-{v}')
        ok(t<999,f'{c} apertura {v}: il canale si vede',r); ok(len(r['ts'])==1,f'{c} apertura {v}: il TS si apre una volta sola',r['ts'])
        ok(cambio<=presto,f'{c} apertura {v}: il cambio all\'HLS arriva dopo pochi secondi (entro {presto:.1f} dall\'apertura del TS), non dopo i 10 del TS',(cambio,r)); tempi.append(t)
    # l'appunto «è partito piano» può nascere solo se l'HLS ci ha messo davvero tanto a muoversi (con la scorta del banco: più di 6 secondi)
    if dopo and avvio<=4: ok(False,f'{c} apertura {v}: nessun appunto su un HLS che è partito subito',(dopo,avvio,r))
    elif dopo: nota(False,f'{c} apertura {v}: appunto «{dopo}» scritto, l\'HLS è partito in {avvio} s',r)
ok(len(tempi)>=3,f'{c}: almeno tre aperture su cinque giudicate (senza appunto)',tempi)
if len(tempi)>1: ok(max(tempi[1:])<=tempi[0]+4,f'{c}: le aperture dopo non sono peggio della prima',tempi)
ok(not ricordi(),f'{c}: sul disco nessun ricordo di che cosa è servito',ricordi())
# 2b. TS fermo 8 secondi che poi parte da solo, HLS buono
c,num=L; lim=metro[num]+MARGINE
for v,dura in enumerate((22,20,25,21,24),1):
    r=visione(c,num,dura); t=r['t']; print(f'   {c} visione {v} di {dura} s: si muove dopo {t} s (4.1.24: {metro[num]}); TS {r["ts"]}; liste HLS {r["li"][:4]}; appunto «{appunti().get(str(num)) or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-lento-{v}')
    ok(t<999,f'{c} apertura {v}: il canale si vede',r); ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: non più lento della 4.1.24 (al massimo {lim:.1f} s)',r)
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS',r); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m'])
# 2c. TS fermo 8 secondi che poi parte da solo, HLS che dice di sì e non manda niente: la prima visione, corta, deve bastare a scrivere l'appunto
c,num=G; lim=metro[num]+3
for v in (1,2,3,4,5):
    r=visione(c,num,CORTA); t=r['t']; a=appunti().get(str(num)); print(f'   {c} visione {v} di {CORTA} s: si muove dopo {t} s (4.1.24: {metro[num]}); TS {r["ts"]}; liste HLS {r["li"][:4]}; pezzi {len(r["pz"])}; appunto «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m'])
    if v==1: ok(a=='busy-hls',f'{c}: dopo la prima visione di {CORTA} secondi l\'appunto «l\'HLS non è servito» è sul disco',(a,r)); continue
    if t==999: shot(f'{num}-guasto-{v}')
    ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: si vede come nella 4.1.24 (al massimo {lim:.1f} s)',r); ok(not r['li'] and not r['pz'],f'{c} apertura {v}: l\'HLS non si chiede più, l\'appunto vale',r); ok(len(r['ts'])==1,f'{c} apertura {v}: il TS si apre una volta sola',r['ts'])
print('   appunti alla fine',appunti()); ok(not ricordi(),'alla fine sul disco nessun ricordo di che cosa è servito',ricordi())
time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][:40])
fine('corte')
