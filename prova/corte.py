# F. VISIONI CORTE: lo stesso canale aperto cinque volte di fila e guardato ogni volta meno di mezzo minuto (il cliente che gira fra i canali).
# Senza la memoria dei 14 giorni ogni apertura riparte dall'indirizzo normale: qui si guarda che niente resti a rovinare le aperture dopo.
#  - «Corte fermo»: il TS mostra la prima immagine e poi resta fermo (con il peso di una TV), l'HLS è buono. A ogni apertura si parte dal
#    TS, l'app chiede l'HLS, cambia dopo pochi secondi e il canale si vede. Nessun appunto deve spegnere il cambio la volta dopo.
#  - «Corte lento»: il TS resta fermo 8 secondi e poi parte da solo, l'HLS è buono. Si vede a ogni apertura, mai più lento della 4.1.24
#    (misurata qui, con lo stesso server finto) più [MARGINE] secondi.
#  - «Corte guasto»: il TS resta fermo 8 secondi e poi parte da solo, l'HLS dice di esserci e poi non manda niente. La visione in cui l'app
#    prova l'HLS la paga (è scritto nelle novità); ma in quella stessa visione, anche se corta, l'appunto si deve scrivere: da quella dopo
#    niente più HLS, e il canale si vede come nella 4.1.24.
# I tempi degli appunti qui sono quelli della scorta «mt» del banco (8 secondi prima di partire, come nelle altre prove: vedi comuni27.py):
# l'appunto «l'HLS è partito piano» nasce 9,5 secondi dopo il cambio e si toglie se l'HLS si muove entro 12,5. Con la scorta di serie del
# profilo (2,5 secondi) sarebbero 4 e 7: quelli il banco non li prova.
# Trovato nel giro 52203064952, con il codice di 8dbd58b: se dal primo secondo fermo in poi il decoder buttava anche un solo fotogramma,
# l'app non faceva la domanda e non cambiava dopo 4 secondi: dava al TS i suoi 10 e poi passava all'HLS con la scala (3 aperture su 65 dei
# canali con il TS fermo; righe «immagine ferma da 10 s … saltati 1» o «saltati 2»). Il banco lo segnava come NOTA.
# Dal codice di e090155 la regola è cambiata (Fermo.dropping): il decoder «butta fotogrammi» solo se lo fa in due secondi fermi diversi.
# Quindi qui (comuni27.buttati): niente domanda con «saltati 1» è un ERRORE, perché un fotogramma solo non la deve più togliere; con
# «saltati 2» o più resta una NOTA (possono essere due secondi diversi: è ancora la regola). Più di due aperture su cinque senza domanda, o
# una sola senza una riga che dica perché, è un errore come prima.
exec(open('prova/comuni27.py').read())
MARGINE=5
CORTA=26 # secondi della visione di «Corte guasto»: il cambio arriva 6-9 secondi dopo il tocco, l'appunto 9,5-10,5 dopo il cambio
F,L,G=('Corte fermo',111),('Corte lento',112),('Corte guasto',113)
regole({50:{'ts':'vivo','hls':'ok'},111:{'ts':'rottotv','hls':'ok'},112:{'ts':'pesante8','hls':'ok'},113:{'ts':'pesante8','hls':'vuoto'}})
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'} # OK apre subito lo schermo intero: si misura dal tocco
def visione(c,k,dura): # una visione di [dura] secondi del canale [c] (numero [k]), poi si torna alla lista. I tempi sono secondi dal tocco
    p=trova(c)
    if not p: return dict(t=999,ts=[],li=[],pz=[],m=['canale non trovato'],pa=0,w='',dom=None,hls=None,l0=len(log()))
    l0=len(log()); t0=tocca(p); t=partenza2(t0,dura-0.5); pa=PASSO; m=brutto() if time.time()-t0<dura-4 or t==999 else []
    time.sleep(max(0,t0+dura-time.time())); w=cur(); li=[round(x-t0,1) for x in liste(l0,k)]
    # la domanda «c'è l'HLS?» è una lista e un pezzo solo, e il lettore arriva più di un secondo dopo; il lettore da solo chiede la lista due volte di fila
    dom=li[0] if len(li)>1 and li[1]-li[0]>=1.2 else None; hls=(li[1] if dom is not None else li[0]) if li else None
    r=dict(t=t,ts=[round(x-t0,1) for x in chiesti(l0,k)],li=li,pz=[round(x-t0,1) for x in pezzi(l0,k)],m=m,pa=pa,w=w,dom=dom,hls=hls,l0=l0)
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
# 2a. TS fermo, HLS buono: cinque visioni corte. A ogni apertura la domanda e subito dopo il cambio: se l'HLS arriva senza la domanda
# (dopo i 10 secondi del TS) vuol dire che qualcosa ha spento il cambio dopo 4 secondi
c,num=F; tempi=[]; senza=0; durate=[22,28,21,25,29]; rifatta=False; v=0
while v<len(durate):
    dura=durate[v]; v+=1; prima=appunti().get(str(num)); r=misura(visione,c,num,dura); t=r['t']; dopo=appunti().get(str(num)); avvio=round(t-r['hls'],1) if r['hls'] is not None and t<999 else 999
    print(f'   {c} visione {v} di {dura} s: si muove dopo {t} s; TS {r["ts"]}; domanda {r["dom"]}; HLS aperto a {r["hls"]} (liste {r["li"][:4]}); l\'HLS parte in {avvio} s; appunto prima «{prima or ""}» dopo «{dopo or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS, l\'indirizzo normale',r); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); ok('Player' in r['w'],f'{c} apertura {v}: resta nel lettore',r['w'])
    ok(r['hls'] is not None,f'{c} apertura {v}: nella visione l\'app arriva da sola all\'HLS',r)
    if prima: # l'HLS su questa macchina era partito piano e l'app se l'è scritto: questa apertura dà al TS i suoi 10 secondi. È la regola («a turno»)
        nota(False,f'{c} apertura {v}: non giudicata, c\'era l\'appunto «{prima}» della visione prima (HLS partito piano su questa macchina)',r); senza+=1
    elif r['dom'] is None:
        b=buttati(r['l0'],c); senza+=1
        if b and b[0]>=2: nota(False,f'{c} apertura {v}: niente domanda e niente cambio dopo 4 secondi, l\'app ha dato al TS i suoi 10: il decoder ha buttato {b[0]} fotogrammi, che possono essere in due secondi diversi («{b[1][:90]}»). HLS aperto dopo {r["hls"]} s, immagine dopo {t} s')
        elif b and b[0]==1: ok(False,f'{c} apertura {v}: un solo fotogramma buttato dal decoder non toglie più la domanda e il cambio dopo 4 secondi (qui niente domanda, e la riga dell\'app dice «saltati 1»)',(b[1][:140],r))
        else: ok(False,f'{c} apertura {v}: l\'app chiede l\'HLS e cambia dopo pochi secondi (qui niente domanda, e le sue righe non dicono perché)',(r,righe27(r['l0'],c)[:4]))
    else:
        if t==999: shot(f'{num}-fermo-{v}')
        ok(r['hls']-r['dom']<=4,f'{c} apertura {v}: dopo il sì del server il cambio arriva subito (entro 4 s dalla domanda)',r); ok(len(r['ts'])==1,f'{c} apertura {v}: il TS si apre una volta sola',r['ts'])
        # per dire «si muove» servono 6 secondi di foto: se il lettore è partito tardi e l'HLS si è aperto a meno di 12 secondi dalla fine della
        # visione, il tempo per vederlo non c'era. Si rifà una volta, con la visione più lunga (comuni27.rifare)
        if rifare(rifatta,t==999 and dura-r['hls']<12,f'{c} apertura {v}: domanda dopo {r["dom"]} s, HLS aperto dopo {r["hls"]} s in una visione di {dura}',r): rifatta=True; durate.append(29); continue
        ok(t<999,f'{c} apertura {v}: il canale si vede',r)
        if t<999: tempi.append(round(t-r['dom'],1))
    # l'appunto «è partito piano» può nascere solo se l'HLS ci ha messo davvero tanto a muoversi (con la scorta del banco: più di 6 secondi)
    if dopo and avvio<=4: ok(False,f'{c} apertura {v}: nessun appunto su un HLS che è partito subito',(dopo,avvio,r))
    elif dopo: nota(False,f'{c} apertura {v}: appunto «{dopo}» scritto, l\'HLS è partito in {avvio} s',r)
ok(senza<=2,f'{c}: il cambio dopo 4 secondi c\'è in almeno tre aperture su cinque',(senza,tempi))
# le aperture dopo non devono essere peggio della prima. Si contano i secondi dalla domanda all'immagine che si muove (quelli dal tocco alla
# domanda sono la partenza del lettore, che sulla TV simulata balla di qualche secondo). Un appunto o un ricordo che rovinano le aperture
# dopo le rovinano tutte: una sola più lenta, fra le altre uguali, è la TV simulata e resta come NOTA; due sono un errore
# (sei secondi: l'HLS finto è una diretta con pezzi da 4 secondi, e secondo il momento in cui lo si apre parte subito o aspetta il pezzo dopo;
# nel giro 52243060522 è partito da 0,2 a 3,6 secondi dopo l'apertura. Un appunto che spegne il cambio non passa di qui: lì la domanda manca)
peggio=[x for x in tempi[1:] if x>tempi[0]+6]; print(f'   {c}: secondi dalla domanda all\'immagine che si muove, apertura per apertura: {tempi}')
ok(len(peggio)<=1,f'{c}: le aperture dopo non sono peggio della prima (dalla domanda all\'immagine, al massimo 6 s in più)',tempi)
if len(peggio)==1: nota(False,f'{c}: una sola apertura più lenta della prima di oltre 6 s, le altre no',tempi)
ok(not ricordi(),f'{c}: sul disco nessun ricordo di che cosa è servito',ricordi())
# 2b. TS fermo 8 secondi che poi parte da solo, HLS buono. Un'apertura fuori tempo si rifà una volta (comuni27.rifare)
c,num=L; lim=metro[num]+MARGINE; durate=[24,22,27,23,26]; rifatta=False; v=0
while v<len(durate):
    dura=durate[v]; v+=1; r=misura(visione,c,num,dura); t=r['t']; print(f'   {c} visione {v} di {dura} s: si muove dopo {t} s (4.1.24: {metro[num]}); TS {r["ts"]}; domanda {r["dom"]}; liste HLS {r["li"][:4]}; appunto «{appunti().get(str(num)) or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-lento-{v}')
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS',r); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m'])
    if rifare(rifatta,t<999 and t>lim+max(0,r['pa']-1),f'{c} apertura {v}: {t} s (4.1.24: {metro[num]})',r): rifatta=True; durate.append(25); continue
    ok(t<999,f'{c} apertura {v}: il canale si vede',r); ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: non più lento della 4.1.24 (al massimo {lim:.1f} s)',r)
# 2c. TS fermo 8 secondi che poi parte da solo, HLS che dice di sì e non manda niente. La visione in cui l'app lo prova deve bastare, anche
# se corta, a scrivere l'appunto; da quella dopo niente più HLS e il canale si vede come nella 4.1.24
# (di solito cinque visioni: una che prova l'HLS e quattro con l'appunto; se in qualcuna l'app non fa la domanda se ne aggiungono, fino a otto)
c,num=G; lim=metro[num]+3; buone=0; quante=5; rifatta=False; v=0
while v<quante or (buone<3 and v<8):
    v+=1; prima=appunti().get(str(num)); r=misura(visione,c,num,CORTA); t=r['t']; a=appunti().get(str(num))
    print(f'   {c} visione {v} di {CORTA} s: si muove dopo {t} s (4.1.24: {metro[num]}); TS {r["ts"]}; domanda {r["dom"]}; liste HLS {r["li"][:4]}; pezzi {len(r["pz"])}; appunto prima «{prima or ""}» dopo «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m'])
    if prima: # con l'appunto: come la 4.1.24, senza più chiedere l'HLS
        if t==999: shot(f'{num}-guasto-{v}')
        ok(not r['li'] and not r['pz'],f'{c} apertura {v}: l\'HLS non si chiede più, l\'appunto vale',r); ok(len(r['ts'])==1,f'{c} apertura {v}: il TS si apre una volta sola',r['ts'])
        if rifare(rifatta,t<999 and t>lim+max(0,r['pa']-1),f'{c} apertura {v}: {t} s (4.1.24: {metro[num]})',r): rifatta=True; quante+=1; continue
        ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: con l\'appunto si vede come nella 4.1.24 (al massimo {lim:.1f} s)',r); buone+=1
    # (giro con il codice di 9d071f2) l'appunto dell'HLS messo dopo pochi secondi che non si muove ha un nome suo, «slow-hls» («oggi qui
    # l'HLS dell'app non ce l'ha fatta»): fino a 5fded4f era «busy-hls», lo stesso di «non si sa». È lo stesso fatto, scritto con il nome nuovo
    elif r['li']: ok(a=='slow-hls',f'{c} apertura {v}: provato l\'HLS guasto, dopo la visione di {CORTA} secondi l\'appunto «l\'HLS non è servito» è sul disco',(a,r))
    else: # niente domanda (può essere il decoder che butta fotogrammi in due secondi diversi, vedi in testa: qui il TS riparte da solo prima dei 10 secondi e l'app non manda nessuna riga che lo dica): il TS parte da solo, come nella 4.1.24
        nota(False,f'{c} apertura {v}: l\'app non ha chiesto l\'HLS, il TS è partito da solo dopo {t} s',(r,righe27(r['l0'],c)[:3]))
        if rifare(rifatta,t<999 and t>lim+max(0,r['pa']-1),f'{c} apertura {v}: {t} s (4.1.24: {metro[num]})',r): rifatta=True; quante+=1; continue
        ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: senza domanda si vede come nella 4.1.24 (al massimo {lim:.1f} s)',r)
ok(buone>=3,f'{c}: almeno tre aperture fatte con l\'appunto, senza più HLS',buone)
print('   appunti alla fine',appunti()); ok(not ricordi(),'alla fine sul disco nessun ricordo di che cosa è servito',ricordi())
time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][:40])
fine('corte')
