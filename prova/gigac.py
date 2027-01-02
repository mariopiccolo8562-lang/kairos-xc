# 2 gennaio 2027 (il titolare: la soluzione definitiva per le chiavette da 1 GB). «v»: il cliente guarda mentre la memoria della TV finisce a gradini; si scrive a quanti MB liberi Android chiude
# l'app. «b»: la diretta tace dodici secondi ogni minuto; si contano i blocchi. Ogni impostazione più volte, su TV simulate diverse.
exec(open('prova/comuni29.py').read())
sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 540 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 4M -maxrate 4M -bufsize 4M -pix_fmt yuv420p -c:a aac -muxrate 5000k -f mpegts giga.ts',shell=True,check=True)
BASE=prof('mt',**{'p.start':'5','epg2':'on'})
C={'oggi':{},'legg':{'lite':'max'},'on':{'lite':'on'},'tutto':{'lite':'max','epg2':'off','o.homeArt':'off'},'sc':{'x.stab':'10'},'leggsc':{'lite':'max','x.stab':'10'}}
TIPO,NM,N=Q.split('-')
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
radice(); pannello(); regole(VIVI); sh('settings put system screen_off_timeout 2147483647; svc power stayon true'); installa('nuova.apk',False); radice()
open('buco.txt','w').write('12 60' if TIPO=='b' else '0 60'); E={**BASE,**C[NM]}; start(E); time.sleep(4); start(E); home(); time.sleep(8); tap('live',5); time.sleep(5)
for _ in range(10): sh('input swipe 900 800 900 250 150'); time.sleep(0.4)
for _ in range(40): # si torna in cima: il canale di prova è il primo
    if any('Canale Vivo' in x for x in txt()): break
    sh('input swipe 900 300 900 850 120')
time.sleep(2)
n0=len(blocchi()); k0=pid(); p=trova('Canale Vivo'); t0=tocca(p); time.sleep(3)
if 'Player' not in cur(): tocca(p)
a=muove(t0,45); o=dict(parte=a,libera0=libera(),pss0=mem()[0])
if TIPO=='v':
    morta=None; passi=[]
    for lascia in (220,190,160,140,120,100,85,70,55,40):
        l0=riempi(lascia); t1=time.time(); lm=[]
        while time.time()-t1<25:
            lm.append(libera()); time.sleep(3)
            if not set(k0)&set(pid()): morta=lascia; break
        passi.append([lascia,l0,min(lm)])
        if morta: break
    o.update(morta=morta,passi=passi,dove=cur())
    if morta: print('   perché',[x for x in sh('logcat -d').splitlines() if re.search(r'lowmemorykiller|am_kill|am_proc_died|OutOfMemory|has died',x) and 'kairos' in x][-3:])
else:
    time.sleep(max(0,400-(time.time()-t0))); o.update(pss=mem()[0],viva=bool(set(k0)&set(pid())))
time.sleep(5); B=blocchi()[n0:]; o.update(blocchi=len(B),sec=sum(x.get('dur') or 0 for x in B),righe=[[x.get('dur'),x.get('how')] for x in B][:12])
svuota(); print('MISURA',Q,json.dumps(o),flush=True); ok(not crash(),'nessun guasto dell\'app'); print('ERRORI:',bad); sys.exit(1 if bad else 0)
