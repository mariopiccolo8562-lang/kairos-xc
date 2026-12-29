# G. SERVER LENTO A PARTIRE CON TUTTI E DUE I FORMATI: il canale parte da solo, ma piano, e l'HLS non è più svelto del TS.
#  - «Due fermo»: il TS mostra la prima immagine, resta fermo 8 secondi e poi parte da solo. L'HLS dice di esserci (la lista e l'inizio di un
#    pezzo arrivano subito) ma il resto arriva solo 6 secondi dopo. Qui il cambio a 4 secondi non fa guadagnare niente: è il prezzo scritto
#    nelle novità (13-16 secondi al posto di 9). Si pretende che il canale si veda sempre, mai oltre la 4.1.24 più [PREZZO] secondi, senza
#    messaggi, e che un'apertura dopo non sia peggio della prima.
#  - «Due nero»: il TS tace 6 secondi (schermo nero, nessuna immagine) e poi parte; l'HLS è lento uguale. Fino al 29 dicembre 2026 con lo schermo nero
#    non si chiedeva e non si cambiava niente. Con i «cinque secondi di nero» (giudizi5.py) a 3 secondi si chiede e a 5 si cambia: qui non fa
#    guadagnare niente, ed è il prezzo della regola (al massimo la 4.1.24 più [PREZZO] secondi). Il TS non si riapre, nessun messaggio; e dalla
#    seconda apertura si parte dal formato che è andato, entro la 4.1.24 più 3 secondi.
# Se nei secondi fermi il decoder butta fotogrammi in due secondi diversi l'app non chiede l'HLS (vedi corte.py; fino a 8dbd58b ne bastava
# uno): allora il TS parte da solo, come nella 4.1.24.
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
    l0=len(log()); t0=tocca(p); t=partenza2(t0,limite); pa=PASSO; s,k=guarda(poi) if poi and t<999 else (0,0); m=brutto(); w=cur()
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
# 2a. prima immagine ferma, poi parte da solo; HLS lento. Un'apertura fuori tempo si rifà una volta (comuni27.rifare)
c,num=A; lim=metro[num]+PREZZO; chiesto=[]; prima=None; rifatta=False; v=0; fatte=0
while fatte<3:
    v+=1; r=misura(apri,c,num,75,16); t=r['t']; a=appunti().get(str(num)); pa1=max(0,r['pa']-1)
    print(f'   {c} apertura {v}: si muove dopo {t} s (4.1.24: {metro[num]}); poi si muove {r["s"]} volte su {r["k"]}; TS {r["ts"]}; liste HLS {r["li"][:4]}; pezzi {len(r["pz"])}; appunto prima «{prima or ""}» dopo «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-fermo-{v}')
    ok(t==999 or r['s']>=min(r['k']-1,r['k']*0.75),f'{c} apertura {v}: poi continua a muoversi',(r['s'],r['k'])); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); ok('Player' in r['w'],f'{c} apertura {v}: resta nel lettore',r['w'])
    ok(bool(r['ts']) and (not r['li'] or r['ts'][0]<=r['li'][0]),f'{c} apertura {v}: si parte dal TS, l\'indirizzo normale',r)
    # con l'appunto, niente più HLS: il TS ha i suoi 10 secondi e parte da solo, come nella 4.1.24
    if prima: ok(not r['li'],f'{c} apertura {v}: con l\'appunto «{prima}» niente HLS',r)
    come24=not r['li']; limq=(metro[num]+3 if come24 else lim)+pa1 # senza HLS (appunto, o niente domanda) i tempi sono quelli della 4.1.24
    # fra un'apertura e l'altra il momento del cambio balla di un secondo e la partenza dell'HLS di tre o quattro (pezzi da 4 secondi; nel
    # giro 52243060522, dalla domanda all'immagine: 6,8, 7,4 e 10,3 secondi, l'ultima con una rotellina subito dopo la partenza): per questo
    # sei. Un appunto che spegne il cambio non passa di qui: lì l'HLS non si chiede, e valgono i tempi della 4.1.24
    fuori=t<999 and (t>limq or (not come24 and bool(chiesto) and t>chiesto[0]+6+pa1))
    if rifare(rifatta,fuori,f'{c} apertura {v}: {t} s (4.1.24: {metro[num]}; le altre con il cambio: {chiesto})',r): rifatta=True; prima=a; continue
    ok(t<999,f'{c} apertura {v}: il canale si vede',r)
    if come24:
        if not prima: nota(False,f'{c} apertura {v}: l\'app non ha chiesto l\'HLS e non c\'era nessun appunto (può essere il decoder che ha buttato fotogrammi in due secondi diversi, vedi corte.py: uno solo non basta più. Qui il TS riparte da solo prima dei 10 secondi e l\'app non manda nessuna riga che lo dica)',r)
        ok(t<=limq,f'{c} apertura {v}: senza HLS si vede con i tempi della 4.1.24 (al massimo {limq:.1f} s)',r)
    else:
        ok(t<=limq,f'{c} apertura {v}: non oltre il prezzo scritto nelle novità (4.1.24 più {PREZZO} s: al massimo {limq:.1f} s)',r)
        if chiesto: ok(t<=chiesto[0]+6+pa1,f'{c} apertura {v}: non peggio della prima con il cambio all\'HLS (al massimo 6 s in più)',(t,chiesto))
        chiesto.append(t)
    fatte+=1; prima=a
print(f'   {c}: aperture con il cambio all\'HLS {chiesto}')
# 2b. schermo nero per 6 secondi, poi partirebbe da solo; HLS lento uguale
c,num=B; imparato=False; rifatta=False; v=0; fatte=0
while fatte<3:
    v+=1; r=misura(apri,c,num,60,12); t=r['t']; a=appunti().get(str(num))
    print(f'   {c} apertura {v}: si muove dopo {t} s (4.1.24: {metro[num]}); poi si muove {r["s"]} volte su {r["k"]}; TS {r["ts"]}; liste HLS {r["li"]}; appunto «{a or ""}»; messaggi {r["m"]}; una foto ogni {r["pa"]} s')
    if t==999: shot(f'{num}-nero-{v}')
    lim=metro[num]+(3 if imparato else PREZZO)
    if imparato: ok(r['li'] and not r['ts'],f'{c} apertura {v}: si riparte dall\'HLS, che l\'altra volta è andato, e il TS non si chiede',r)
    else:
        ok(len(r['ts'])==1 and r['li'] and r['ts'][0]<=r['li'][0],f'{c} apertura {v}: si parte dal TS, e non si riapre',r)
        dom=round(r['li'][0]-r['ts'][0],1) if r['li'] and r['ts'] else None; ok(dom is not None and 2.5<=dom<=4.4,f'{c} apertura {v}: con lo schermo nero si chiede l\'HLS verso i 3 s',(dom,r))
        dop=[x for x in r['li'] if r['ts'] and x-r['ts'][0]>4.5]; ok(dop and dop[0]-r['ts'][0]<=8,f'{c} apertura {v}: e si cambia dopo 5 s',(r['ts'],r['li']))
    ok(t==999 or r['s']>=min(r['k']-1,r['k']*0.75),f'{c} apertura {v}: poi continua a muoversi',(r['s'],r['k'])); ok(not r['m'],f'{c} apertura {v}: nessun messaggio di errore',r['m']); nota(not a,f'{c} apertura {v}: nessun appunto',a)
    imp=imparato; imparato=imparato or (t<999 and bool(r['li'])) # si è guardato più di dieci secondi con l'HLS
    if rifare(rifatta,t<999 and t>lim+max(0,r['pa']-1),f'{c} apertura {v}: {t} s (4.1.24: {metro[num]})',r): rifatta=True; continue
    ok(t<=lim+max(0,r['pa']-1),f'{c} apertura {v}: si vede entro {lim:.1f} s (4.1.24: {metro[num]}{"" if imp else f", più {PREZZO} di prezzo"})',r); fatte+=1
print('   appunti alla fine',appunti()); ok(not ricordi(),'sul disco nessun ricordo di che cosa è servito',ricordi())
time.sleep(20); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][:40])
fine('lentidue')
