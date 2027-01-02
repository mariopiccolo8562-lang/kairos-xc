# 2 gennaio 2027 (il titolare: «devi trovare la soluzione definitiva per le chiavette da un giga e deve attivarsi in automatico»). TV simulata da 1 GB, seimila canali con il
# logo, una diretta pesante (6 Mbit/s) che ogni 40 secondi tace per 7. Le stesse cose con tre impostazioni del pannello: oggi (MirkoTeam Medio), con la «Leggerissima», e con tutto
# quello che alleggerisce. Si misura: memoria dell'app nei menu, nella lista e guardando; memoria libera della TV; blocchi visti; se Android chiude l'app quando la memoria è poca.
exec(open('prova/comuni29.py').read())
sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 240 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 5M -maxrate 5M -bufsize 5M -pix_fmt yuv420p -c:a aac -muxrate 6000k -f mpegts giga.ts',shell=True,check=True)
BASE=prof('mt',**{'p.start':'5','epg2':'on'})
C={'oggi':{},'legg':{'lite':'max'},'tutto':{'lite':'max','epg2':'off','o.homeArt':'off','x.film':'on'}}
C['senza']={'epg2':'off','o.homeArt':'off'} # senza la «Leggerissima»: l'app tiene le sue scorte video piccole da 1 GB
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
R={k:[] for k in ORDINE}; radice(); pannello(); regole(VIVI); sh('settings put system screen_off_timeout 2147483647; svc power stayon true'); installa('nuova.apk',False); radice()
tot=int(re.search(r'\d+',sh('head -1 /proc/meminfo'))[0])//1024
if tot>1000: sh(f'mkdir -p /data/local/tmp/fisso; mount -t tmpfs -o size=1200m tmpfs /data/local/tmp/fisso; dd if=/dev/urandom of=/data/local/tmp/fisso/z bs=1048576 count={tot-950}') # la TV simulata non scende sotto un tanto: il resto si occupa per sempre
print('   poca memoria per Android:',sh('getprop ro.config.low_ram').strip(),'libera',libera())
print('   TV:',sh('getprop ro.build.version.release').strip(),sh('head -1 /proc/meminfo').strip(),sh('getprop dalvik.vm.heapgrowthlimit').strip())
for giro in (1,2):
    for nm in ORDINE:
        svuota(); open('buco.txt','w').write('7'); start({**BASE,**C[nm]}); time.sleep(4); start({**BASE,**C[nm]}) # due volte: la prima l'app riceve le impostazioni, la seconda parte già con quelle
        home(); time.sleep(12); casa=mem()[0]; lc=libera(); tap('live',5); time.sleep(6)
        for _ in range(14): sh('input swipe 900 800 900 250 150'); time.sleep(0.5)
        time.sleep(4); li=mem()[0]
        for _ in range(16): sh('input swipe 900 250 900 800 120'); time.sleep(0.3)
        n0=len(blocchi()); k0=pid(); g=guarda(125); back(); time.sleep(12); dopo=mem()[0]
        # memoria della TV quasi finita: si guarda, poi si sta nei menu
        open('buco.txt','w').write('0'); r=riempi(90); a2=guarda(60); w=cur(); viva=bool(set(k0)&set(pid())); back(); time.sleep(30); viva2=bool(set(k0)&set(pid())); svuota(); time.sleep(8)
        B=blocchi()[n0:]; o=dict(casa=casa,lista=li,guarda=g[1],picco=g[2],libera=g[3],liberamin=g[4],libcasa=lc,dopo=dopo,parte=g[0],blocchi=len(B),mem=sum(1 for x in B if x.get('mem')),sec=sum(x.get('dur') or 0 for x in B),poca=r,poca_parte=a2[0],poca_libera=a2[4],viva=viva,viva_menu=viva2,schermo=w)
        R[nm].append(o); print('MISURA',giro,nm,json.dumps(o),flush=True); print('   righe',json.dumps(B)[:700])
        if not viva or not viva2: print('   perché',[x for x in sh('logcat -d').splitlines() if re.search(r'lowmemorykiller|am_kill|am_proc_died|OutOfMemory|has died',x) and 'kairos' in x][-4:])
print('TUTTE',json.dumps(R))
ok(all(len(v)==2 for v in R.values()),'tutte le misure fatte'); ok(not crash(),'nessun guasto dell\'app'); print('ERRORI:',bad); sys.exit(1 if bad else 0)
