# 2 gennaio 2027 (il titolare: la soluzione definitiva per le chiavette da 1 GB, che si attivi da sola). La diretta tace ogni minuto e poi recupera, come la sera: otto secondi, poi dodici.
# Quanti blocchi vede il cliente con l'impostazione di oggi (MirkoTeam Medio), con la «Leggerissima», con la «Scorta» da 10 secondi (sc veloce, scl dolce), da 20, e con tutte e due le cose.
# L'app manda le righe dei blocchi dopo: si esce dal canale e si aspettano, se no si legge sempre zero. Il primo giro di ogni parte (fino a 90 secondi) si conta a parte: la scorta si riempie lì.
exec(open('prova/comuni29.py').read())
sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 420 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 4M -maxrate 4M -bufsize 4M -pix_fmt yuv420p -c:a aac -muxrate 5000k -f mpegts giga.ts',shell=True,check=True)
BASE=prof('mt',**{'p.start':'5','epg2':'on'})
C={'oggi':{},'legg':{'lite':'max'},'on':{'lite':'on'},'tutto':{'lite':'max','epg2':'off','o.homeArt':'off'},'sc':{'x.stab':'10'},'scl':{'x.stab':'10l'},'sc20':{'x.stab':'20'},'piano':{'lite':'max','p.start':'8'},'pianosc':{'lite':'max','p.start':'8','x.stab':'10'},'leggsc':{'lite':'max','x.stab':'10'}}
NM,N=Q.split('-')
def med(v): v=sorted(x for x in v if x is not None); return v[len(v)//2] if v else None
def mem():
    t=sh('dumpsys meminfo '+P); g=lambda k:int((re.findall(k+r':?\s+(\d+)',t) or [0])[0])//1024; return g(r'TOTAL(?: PSS)?'),g(r'Java Heap'),g(r'Native Heap'),g(r'Graphics')
def libera(): # le TV più vecchie non dicono «MemAvailable»: libera più quella che si può riprendere
    t=sh('cat /proc/meminfo'); v=lambda k:int((re.findall(r'^'+k+r':\s+(\d+)',t,re.M) or [0])[0])//1024; return v('MemAvailable') or v('MemFree')+max(0,v('Cached')-v('Shmem'))
def pid(): return sh('pidof '+P).split()
def blocchi():
    r={}
    for x in re.findall(r'\{[^{}]*"problem":"block"[^{}]*\}',log()):
        try: o=json.loads(x); r[(o.get('t'),o.get('dur'),o.get('how'))]=o
        except Exception: pass
    return sorted(r.values(),key=lambda o:o.get('t') or 0)
Z='/data/local/tmp/zav'
def svuota(): sh(f'umount {Z}; rm -rf {Z}')
def riempi(lascia): # occupa la memoria della TV finché ne resta libera [lascia] MB
    sh(f'mkdir -p {Z}; mount -t tmpfs -o size=900m tmpfs {Z}')
    for i in range(60):
        l=libera()
        if l<=lascia: break
        sh(f'dd if=/dev/urandom of={Z}/{i} bs=1048576 count={max(4,min(40,(l-lascia)//2))}')
    return libera()
def guarda(sec): # apre il canale e lo guarda: memoria ogni dieci secondi
    p=trova('Canale Vivo')
    if not p: print('   dov\'è:',cur(),pid(),flush=True); home(); tap('live',5); time.sleep(6); p=trova('Canale Vivo')
    t0=tocca(p); time.sleep(3)
    if 'Player' not in cur(): tocca(p)
    a=muove(t0,45); m=[]; l=[]
    while time.time()-t0<sec: m.append(mem()); l.append(libera()); time.sleep(8)
    return a,[med([x[i] for x in m]) for i in range(4)],max(x[0] for x in m),med(l),min(l)
R=[]; radice(); pannello(); regole(VIVI); sh('settings put system screen_off_timeout 2147483647; svc power stayon true'); installa('nuova.apk',False); radice(); tot=int(re.search(r'\d+',sh('head -1 /proc/meminfo'))[0])//1024
open('buco.txt','w').write('0 60'); E={**BASE,**C[NM]}; start(E); time.sleep(4); start(E); home(); time.sleep(8)
for buco in (8,12):
    open('buco.txt','w').write(f'{buco} 60'); tap('live',5); time.sleep(5); n0=len(blocchi()); k0=pid(); p=trova('Canale Vivo'); a0=nap(); t0=tocca(p); time.sleep(3)
    if 'Player' not in cur(): tocca(p)
    a=muove(t0,45); l0=riempi(200) if tot<2000 else libera(); m=[]
    while time.time()-t0<370: m.append(mem()[0]); time.sleep(15)
    viva='Player' in cur(); back(); time.sleep(3); svuota(); home(); time.sleep(95); B=[x for x in blocchi()[n0:] if x.get('how')!='avvio']; D=[((x.get('t') or 0)/1000-t0,x.get('dur') or 0) for x in B]
    o=dict(parte=a,blocchi=len(D),sec=sum(d for _,d in D),dopo90=sum(1 for q,_ in D if q>90),secdopo90=sum(d for q,d in D if q>90),durate=[[round(q),d] for q,d in D],riaperture=nap()-a0,pss=med(m),libera=l0,viva=viva)
    R.append(o); print('MISURA',Q,buco,json.dumps(o),flush=True); print('   silenzi',log().count('SILENZIO'),flush=True)
print('TUTTE',Q,json.dumps(R)); ok(not crash(),'nessun guasto dell\'app'); print('ERRORI:',bad); sys.exit(1 if bad else 0)
