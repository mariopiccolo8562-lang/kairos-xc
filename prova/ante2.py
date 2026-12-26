# C. DALL'ANTEPRIMA ALLO SCHERMO INTERO su un canale con un rimedio ricordato: se nel riquadro l'immagine si muove, lo schermo intero deve
# continuare con quella, senza aprire un secondo collegamento. Se invece nel riquadro è ferma, il rimedio ci vuole ancora.
exec(open('prova/comuni27.py').read())
C=[('Ante formato',71),('Ante lettura',72),('Ante fermo',73)]
def zona(): # il riquadro dell'anteprima, in frazioni dello schermo
    b=next((a[2] for a in nodes() if a[1]=='pvideo'),None) or next((a[2] for a in nodes() if a[1]=='pbox'),None); d=adb('exec-out','screencap'); w,h=struct.unpack('<II',d[:8])
    if not b: return None
    x=(b[2]-b[0])*0.2; y=(b[3]-b[1])*0.2; return ((b[0]+x)/w,(b[1]+y)/h,(b[2]-x)/w,(b[3]-y)/h)
def giro(nome,rc):
    installa('nuova.apk',False); radice(); sh('logcat -c')
    buono={50:{'ts':'vivo','hls':'ok'}}
    # impara: 71 e 73 l'HLS (TS fermo), 72 la lettura semplice (il TS si ferma alla prima e va dopo; l'HLS non c'è)
    regole({**buono,71:{'ts':'rotto27','hls':'ok'},72:{'ts':['rotto27','rotto27','vivo'],'hls':'404'},73:{'ts':'rotto27','hls':'ok'}},nome)
    start({**rc,'preview':'off'}); 
    # con una prova sola del TS l'app scrive «once-hls» e ricorda l'HLS se succede di nuovo almeno 10 minuti dopo: in quel caso si torna più tardi
    def impara(c,n):
        p=trova(c); a=nap(); t0=tocca(p); t=partenza(t0,70); time.sleep(16); print(f'   {nome} {c}: impara, si muove dopo {t} s; {[(q[0],q[2]) for q in dalog(a,f"{n}.")]}'); ok(t<999,f'{nome} {c}: il rimedio fa partire il canale',t); lista()
    for c,n in C: impara(c,n)
    dopo=[(c,n) for c,n in C if f'"p1:{n}":"once-hls' in memoria()]
    if dopo: print('   una prova sola, si torna fra più di 10 minuti:',dopo,memoria()); time.sleep(630)
    for c,n in dopo: impara(c,n)
    m=memoria(); print('   memoria',m); ok(m.count('fmt-hls')>=2,f'{nome}: due canali ricordano l\'HLS',m); ok('ts-plain' in m or 'soft' in m or 'ts-special' in m,f'{nome}: un canale ricorda una lettura diversa del TS',m)
    regole({**buono,71:{'ts':'vivo','hls':'ok'},72:{'ts':'vivo','hls':'404'},73:{'ts':'rotto27','hls':'ok'}},nome); start(rc)
    # prima il canale normale: è il metro del passaggio
    for c,n in [('Canale Vivo',50)]+C[:2]:
        for v in (1,2):
            p=trova(c); a=nap(); t0=tocca(p); time.sleep(4); z=zona()
            if not z: ok(False,f'{nome} {c}: il riquadro dell\'anteprima c\'è',txt()[:20]); continue
            t=partenza(t0,40,z); o=[q[0] for q in dalog(a,f'{n}.')]; print(f'   {nome} {c} {v}: anteprima si muove dopo {t} s; {o}'); ok(t<999,f'{nome} {c} {v}: l\'anteprima si muove',o)
            a=nap(); f=log().count('\nCOLLEGATI'); t0=tocca(p); s=0; w=''; k=[]
            for i in range(9): k.append(int(simuove())); w=w if 'Player' in w else cur()
            o=[(q[0],round(float(q[1])-t0,1)) for q in dalog(a,f'{n}.')]; print(f'   {nome} {c} {v}: schermo intero {w}, in movimento {k}, aperture nuove {o}, collegamenti {log().count(chr(10)+"COLLEGATI")-f}, aperti {aperti()}')
            ok('Player' in w,f'{nome} {c} {v}: schermo intero',w); ok(not o,f'{nome} {c} {v}: nessuna seconda apertura (l\'immagine nel riquadro si muoveva)',o); ok(sum(k)>=8,f'{nome} {c} {v}: l\'immagine non si ferma nel passaggio',k); ok(aperti()<=1,f'{nome} {c} {v}: un solo collegamento',aperti()); lista(); time.sleep(4)
            tap('Canale Vivo',4) if n!=50 else tap('Ante fermo',4) # si cambia riga: la volta dopo l'anteprima riparte da capo
    # riquadro FERMO (TS che non va mai) e rimedio ricordato: a schermo intero si deve vedere
    p=trova('Ante fermo'); a=nap(); tocca(p); time.sleep(7); t0=tocca(p); t=partenza(t0,40); o=[(q[0],round(float(q[1])-t0,1)) for q in dalog(a,'73.')]; print(f'   {nome} Ante fermo: riquadro fermo, a schermo intero si muove dopo {t} s; {o}'); ok(t<=20,f'{nome}: riquadro fermo, lo schermo intero usa il rimedio ricordato',(t,o)); lista()
    ok(not crash(),f'{nome}: nessuna chiusura improvvisa',sh('logcat -d -b crash')[:2500])
giro('MirkoTeam',MT); giro('MaxPlayer',MXP); fine('ante2')
