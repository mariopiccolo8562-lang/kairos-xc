# G. SERVER LENTO A PARTIRE CON TUTTI E DUE I FORMATI: il canale parte da solo, ma piano, e l'HLS non è più svelto del TS.
#  - «Due fermo»: il TS mostra la prima immagine, resta fermo 8 secondi e poi parte da solo. L'HLS dice di esserci (la lista e l'inizio di un
#    pezzo arrivano subito) ma il resto arriva solo 6 secondi dopo. Qui il cambio a 4 secondi non fa guadagnare niente: è il prezzo scritto
#    nelle novità (13-16 secondi al posto di 9). Si pretende che il canale si veda sempre, mai oltre la 4.1.24 più [PREZZO] secondi, senza
#    messaggi, e che un'apertura dopo non sia peggio della prima.
#  - «Due nero»: il TS tace 6 secondi (schermo nero, nessuna immagine) e poi parte; l'HLS è lento uguale. Con lo schermo nero non si chiede
#    e non si cambia niente: tempi della 4.1.24, un solo collegamento, nessuna richiesta HLS.
# Con la scorta «mt» del banco (8 secondi prima di partire) un HLS che si muove entro 12,5 secondi dal cambio non lascia l'appunto «è partito
# piano»: qui quindi il prezzo si paga a ogni apertura. Con la scorta di serie del profilo (2,5 secondi) resterebbe l'appunto e dalla seconda
# apertura il canale sarebbe come nella 4.1.24: quello il banco non lo prova.
exec(open('prova/comuni27.py').read())
PREZZO=8
A,B=('Due fermo',121),('Due nero',122)
regole({50:{'ts':'vivo','hls':'ok'},121:{'ts':'pesante8','hls':'piano6'},122:{'ts':'tardi6','hls':'piano6'}})
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'}
def apri(c,n,limite,poi=0): # tocco, da quando si muove, e [poi] secondi di visione dopo
    p=trova(c)
    if not p: return dict(t=999,ts=[],li=[],pz=[],m=['canale non trovato'],pa=0,s=0,k=1,w='')
    l0=len(log()); t0=tocca(p); t=partenza(t0,limite); pa=PASSO; s,k=guarda(poi) if poi and t<999 else (0,0); m=brutto(); w=cur()
    r=dict(t=t,ts=[round(x-t0,1) for x in chiesti(l0,n)],li=[round(x-t0,1) for x in liste(l0,n)],pz=[round(x-t0,1) for x in pezzi(l0,n)],m=m,pa=pa,s=s,k=k,w=w)
    lista(); time.sleep(2); return r
radice()
# 1. la 4.1.24 di oggi: il metro
installa('v24.apk',False); start(RC); print('   metro: versione',ver()); metro={}
apri('Canale Vivo',50,30)
for c,num in (A,B):
    for v in (1,2):
        r=apri(c,num,60); print(f'   4.1.24 {c} apertura {v}: si muove dopo {r["t"]} s; TS {r["ts"]}; liste HLS {r["li"]}'); metro.setdefault(num,[]).append(r['t'])
for q in metro: metro[q]=max([t for t in metro[q] if t<999] or [20])
print('   metro (la più lenta delle aperture della 4.1.24):',metro)
# 2. la versione nuova, installata da zero
installa('nuova.apk',False); radice(); sh('logcat -c'); start(RC); print('   prova: versione',ver())
r=apri('Canale Vivo',50,30); print('   canale normale',r['t'],r['ts']); ok(r['t']<15,'canale normale: parte',r)
# 2a. prima immagine ferma, poi parte da solo; HLS lento
c,num=A; lim=metro[num]+PREZZO; tempi=[]
for v in (1,2,3):
    r=apri(c,num,75,16); t=r['t']; a=appunti().get(str(num))
    print(f'   {c} apertura {v}: si muove dopo {t} s (4.1.24: {metro[num]}); poi si muove {r["s"]} volte su {r["k"]}; TS {r["ts"]}; liste HLS {r["li"][:4]}; pezzi {len(r["pz"])}; appunto «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-fermo-{v}')
    ok(t<999,f'{c} apertura {v}: il canale si vede',r); ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: non oltre il prezzo scritto nelle novità (4.1.24 più {PREZZO} s: al massimo {lim:.1f} s)',r)
    ok(t==999 or r['s']>=min(r['k']-1,r['k']*0.75),f'{c} apertura {v}: poi continua a muoversi',(r['s'],r['k'])); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); ok('Player' in r['w'],f'{c} apertura {v}: resta nel lettore',r['w'])
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS, l\'indirizzo normale',r); tempi.append(t)
    # con l'appunto, niente più HLS: il TS ha i suoi 10 secondi e parte da solo, come nella 4.1.24
    if v>1 and prima: ok(not r['li'] and t<=metro[num]+3+max(0,r['pa']-1),f'{c} apertura {v}: con l\'appunto «{prima}» niente HLS e tempi della 4.1.24',r)
    prima=a
ok(max(tempi[1:])<=tempi[0]+3+max(0,r['pa']-1),f'{c}: le aperture dopo non sono peggio della prima',tempi)
# 2b. schermo nero per 6 secondi, poi parte da solo; HLS lento uguale
c,num=B; lim=metro[num]+3
for v in (1,2,3):
    r=apri(c,num,60,12); t=r['t']; a=appunti().get(str(num))
    print(f'   {c} apertura {v}: si muove dopo {t} s (4.1.24: {metro[num]}); poi si muove {r["s"]} volte su {r["k"]}; TS {r["ts"]}; liste HLS {r["li"]}; appunto «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-nero-{v}')
    ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: si vede con i tempi della 4.1.24 (al massimo {lim:.1f} s)',r); ok(not r['li'] and not r['pz'],f'{c} apertura {v}: con lo schermo nero l\'HLS non si chiede',r)
    ok(len(r['ts'])==1,f'{c} apertura {v}: un solo collegamento, il TS non si riapre',r['ts']); ok(t==999 or r['s']>=min(r['k']-1,r['k']*0.75),f'{c} apertura {v}: poi continua a muoversi',(r['s'],r['k']))
    ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); ok(not a,f'{c} apertura {v}: nessun appunto su un canale mai interrogato',a)
print('   appunti alla fine',appunti()); ok(not ricordi(),'sul disco nessun ricordo di che cosa è servito',ricordi())
time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][:40])
fine('lentidue')
