# 2 gennaio 2027 (il titolare: la soluzione definitiva per le chiavette da 1 GB, che si attivi da sola). Una diretta che ogni minuto tace per otto secondi e poi recupera: quanti blocchi
# vede il cliente con l'impostazione di oggi (MirkoTeam Medio), con la «Leggerissima», con la «Scorta» da 10 secondi e con tutte e due. Prima con la memoria libera di una chiavetta vera
# (circa 250 MB), poi con quasi niente (130). Una impostazione per TV: girano insieme.
exec(open('prova/comuni29.py').read())
sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 540 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 4M -maxrate 4M -bufsize 4M -pix_fmt yuv420p -c:a aac -muxrate 5000k -f mpegts giga.ts',shell=True,check=True)
BASE=prof('mt',**{'p.start':'5','epg2':'on'})
C={'oggi':{},'legg':{'lite':'max'},'sc':{'x.stab':'10'},'leggsc':{'lite':'max','x.stab':'10'}}
ORDINE=[Q] # una impostazione per TV simulata: girano tutte insieme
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
R=[]; radice(); pannello(); regole(VIVI); sh('settings put system screen_off_timeout 2147483647; svc power stayon true'); installa('nuova.apk',False); radice()
tot=int(re.search(r'\d+',sh('head -1 /proc/meminfo'))[0])//1024
print('   TV:',sh('getprop ro.build.version.release').strip(),tot,'MB · poca memoria per Android:',sh('getprop ro.config.low_ram').strip(),'· libera',libera(),flush=True)
open('buco.txt','w').write('8 60'); start({**BASE,**C[Q]}); time.sleep(4); start({**BASE,**C[Q]}); home(); time.sleep(8); tap('live',5); time.sleep(5)
for parte,lascia in (('normale',250),('poca',130)):
    if tot<2000: riempi(lascia)
    n0=len(blocchi()); k0=pid(); p=trova('Canale Vivo'); t0=tocca(p); time.sleep(3)
    if 'Player' not in cur(): tocca(p)
    a=muove(t0,45); m=[]; l=[]; meta=None
    while time.time()-t0<380:
        m.append(mem()[0]); l.append(libera()); time.sleep(10)
        if meta is None and time.time()-t0>190: meta=len(blocchi())
    B=blocchi()[n0:]; o=dict(parte=a,blocchi=len(B),sec=sum(x.get('dur') or 0 for x in B),prima=meta-n0,dopo=len(B)-(meta-n0),mem=sum(1 for x in B if x.get('mem')),pss=med(m),picco=max(m),libera=med(l),liberamin=min(l),viva=bool(set(k0)&set(pid())),dove=cur())
    print('MISURA',Q,parte,json.dumps(o),flush=True); print('   righe',json.dumps([[x.get('dur'),x.get('how'),x.get('why')] for x in B])[:600])
    if not o['viva']: print('   perché',[x for x in sh('logcat -d').splitlines() if re.search(r'lowmemorykiller|am_kill|am_proc_died|OutOfMemory|has died',x) and 'kairos' in x][-4:])
    R.append(o); back(); time.sleep(6)
    if 'Live' not in cur(): home(); tap('live',5); time.sleep(5)
    svuota(); time.sleep(4)
print('TUTTE',Q,json.dumps(R)); ok(len(R)==2,'tutte le misure fatte'); ok(not crash(),'nessun guasto dell\'app'); print('ERRORI:',bad); sys.exit(1 if bad else 0)
