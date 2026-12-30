# T. I CANALI TS, UN'IMMAGINE ALLA VOLTA (4.1.34; il titolare: «trova la causa, sistema tutto una volta per sempre»). La stessa diretta in quattro
# modi: con il separatore fra le immagini, senza, con molti pezzi per immagine, e con molti pezzi e senza separatore. Ognuna si deve vedere presto e
# continuare a muoversi, con un'apertura sola: niente rimedi, niente passaggio all'HLS. A schermo intero e nell'anteprima. Poi la regola del
# pannello «ts.sep» a 0 (la lettura di prima) e di nuovo 1. Quello che si pianta davvero dipende dal decoder: qui si guarda che niente peggiori.
exec(open('prova/comuni29.py').read())
C=[('Canale Vivo',50,'vivo'),('Canale Secondo',501,'vivono'),('Canale Tardi',502,'vivosei'),('Canale Pieno',503,'vivoseino')]
R={n:{'ts':t,'hls':'ok'} for _,n,t in C}
def manda(v,r=None): json.dump({'v':v,'r':r or {}},open('regs.tmp','w')); os.replace('regs.tmp','regs.json')
def rg(l0=0):
    v=None
    for x in log()[l0:].splitlines():
        if x.startswith('/api/player/heartbeat'):
            try: c=json.loads(x.split(' ',1)[1]).get('cfg') or {}
            except Exception: continue
            if '_rg' in c: v=str(c['_rg'])
    return v
def giro(nome,canali,quanto=25,giudica=True):
    for c,n,t in canali:
        l0=len(log()); p=trova(c)
        if not p: ok(False,f'{nome}, {t}: il canale è in lista'); continue
        # con più di 3 secondi di nero (TV simulata lenta, primo canale dopo l'avvio) l'app chiede una volta l'indice HLS per sapere se c'è, e resta sul TS: non è un rimedio
        t0=tocca(p); s=muove(t0,40); a,b=guarda(quanto) if s<999 else (0,1); k=len(chiesti(l0,n)); h=len(pezzi(l0,n)); m=scritte()
        print(f'   {nome}, {t}: si vede dopo {s} s, si muove {a} volte su {b}, aperture TS {k}, pezzi HLS {h}, scritte {m}')
        if not giudica: # la lettura di prima si pianta davvero sui decoder che lo fanno: si guarda soltanto che l'app resti in piedi
            ok('Player' in cur(),f'{nome}, {t}: l\'app resta sul canale',cur()); lista(); time.sleep(2); continue
        if s==999: shot(f'{nome}-{n}'.replace(' ','-'))
        ok(s<12,f'{nome}, {t}: il canale si vede presto',s); ok(a>=b-1,f'{nome}, {t}: continua a muoversi',(a,b)); ok(k==1 and h<=(1 if s>3 else 0),f'{nome}, {t}: un\'apertura sola, nessun rimedio',(k,h)); ok(not m,f'{nome}, {t}: nessun messaggio',m); lista(); time.sleep(2)
        r=[x for x in righe29(l0,c) if 'ferma' in (x[0]+x[2]).lower()]; ok(not r,f'{nome}, {t}: nessuna riga «immagine ferma»',r)
radice(); installa('nuova.apk',False); radice(); sh('logcat -c'); pannello(); regole(R); print('   === versione',ver(),'; profilo',Q)
start(prof(preview='off')); giro('schermo intero',C)
# la seconda volta sullo stesso canale, e i cambi veloci: il lettore riusato non si porta dietro niente
giro('seconda volta',C[1:3],12)
manda(3,{'ts.sep':0}); l0=len(log()); ok(fino(lambda:rg(l0)=='3',210,1),'regola «ts.sep» a 0: l\'app la usa',rg(l0)); giro('lettura di prima',C[:2],15,False)
manda(0); l0=len(log()); ok(fino(lambda:(rg(l0) or '').split('|')[0]=='0',210,1),'regola tolta',rg(l0)); giro('di nuovo la nuova',C[:2],15)
os.remove('regs.json')
# anteprima: un OK apre il riquadro, il secondo lo allarga senza riaprire
start(prof()); 
for c,n,t in C:
    l0=len(log()); p=trova(c); t0=tocca(p); z=None
    for _ in range(5):
        z=zona()
        if z: break
        time.sleep(1)
    s=muove(t0,40,z) if z else 999; ok(s<15,f'anteprima, {t}: si vede',(s,z)); tocca(p); time.sleep(3); a,b=guarda(12); k=len(chiesti(l0,n)); print(f'   anteprima, {t}: {s} s, allargata si muove {a} su {b}, aperture {k}')
    ok(a>=b-1,f'anteprima allargata, {t}: continua a muoversi',(a,b)); ok(k==1,f'anteprima allargata, {t}: un\'apertura sola',k); lista(); time.sleep(2)
ok(not crash(),'nessuna chiusura',sh('logcat -d -b crash')[:2000]); fine('pezzi34')
