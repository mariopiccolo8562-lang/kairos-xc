# 2 gennaio 2027 (il titolare: «voglio vedere zero errori» anche sui film). Un film FHD che arriva a ondate, come la sera: quanti blocchi e quanto lunghi vede il cliente con «Film stabili»
# spenta (off), accesa (on), accesa con la scorta più corta mandata dal pannello (on20: film.cap = 20 secondi). «piano» = sempre 0,8 secondi di film al secondo; «onde» = due minuti a 0,55 e uno a 3.
exec(open('prova/comuni27.py').read())
Q=os.environ.get('PROFILO','') or 'off'
if not os.path.exists('lungo.mp4'): sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -t 600 -c:v libx264 -preset ultrafast -g 25 -b:v 4M -maxrate 4M -bufsize 4M -pix_fmt yuv420p -c:a aac -movflags faststart lungo.mp4',shell=True,check=True)
CFG={**MT,'preview':'off','o.engMovie':'auto'}
def blocchi(): # le righe del diario dei blocchi arrivate al pannello finto, una volta sola ciascuna
    r={}
    for x in re.findall(r'\{[^{}]*"problem":"block"[^{}]*\}',log()):
        try: o=json.loads(x); r[(o.get('t'),o.get('dur'),o.get('how'))]=o
        except Exception: pass
    return sorted(r.values(),key=lambda o:o.get('t') or 0)
def cambia(**k): r=json.load(open('rc.json')); r.update(k); json.dump(r,open('rc.tmp','w')); os.replace('rc.tmp','rc.json')
def guarda(t):
    for _ in range(4):
        if 'Home' in cur(): break
        key('KEYCODE_BACK',2)
    if 'Home' not in cur(): home()
    tap('film',6); tap(t,5); v=txt(); tap(next((x for x in v if x.startswith("Dall'inizio")),next((x for x in v if x.startswith(('Guarda','Riprendi','Rivedi'))),'Guarda')),0.3)
def med(v): v=sorted(x for x in v if x is not None); return v[len(v)//2] if v else None
def mem():
    t=sh('dumpsys meminfo '+P); g=lambda k:int((re.findall(k+r':?\s+(\d+)',t) or [0])[0])//1024; return g(r'TOTAL(?: PSS)?'),g(r'Java Heap'),g(r'Native Heap'),g(r'Graphics')
def libera(): # le TV più vecchie non dicono «MemAvailable»: libera più quella che si può riprendere
    t=sh('cat /proc/meminfo'); v=lambda k:int((re.findall(r'^'+k+r':\s+(\d+)',t,re.M) or [0])[0])//1024; return v('MemAvailable') or v('MemFree')+max(0,v('Cached')-v('Shmem'))
Z='/data/local/tmp/zav'
def svuota(): sh(f'umount {Z}; rm -rf {Z}')
def riempi(lascia): # occupa la memoria della TV finché ne resta libera [lascia] MB
    sh(f'mkdir -p {Z}; mount -t tmpfs -o size=900m tmpfs {Z}')
    for i in range(60):
        l=libera()
        if l<=lascia: break
        sh(f'dd if=/dev/urandom of={Z}/{i} bs=1048576 count={max(4,min(40,(l-lascia)//2))}')
    return libera()
R=[]; radice(); installa('nuova.apk',False); radice(); tot=int(re.search(r'\d+',sh('head -1 /proc/meminfo'))[0])//1024
if Q=='on20': json.dump({'v':7,'r':{'film.cap':20000}},open('regs.json','w'))
X={'x.film':'off' if Q=='off' else 'on'}; open('ritmo.txt','w').write('3'); start({**CFG,**X}); back(); time.sleep(75) # due battiti: le regole arrivano
print('   TV:',sh('getprop ro.build.version.release').strip(),tot,'MB, libera',libera(),flush=True)
if tot<2000: riempi(250)
for nm,sec in (('piano',300),('onde',480)):
    start({**CFG,**X}); back(); n0=len(blocchi()); open('ritmo.txt','w').write('3' if nm=='onde' else '0.8'); guarda('Azione Pura (2024)'); t0=time.time(); l=[]; p=[]
    while time.time()-t0<sec:
        q=time.time()-t0
        if nm=='onde': open('ritmo.tmp','w').write('3' if q<40 or (q-40)%180>=120 else '0.55'); os.replace('ritmo.tmp','ritmo.txt')
        time.sleep(2)
        if len(l)<q/20: l.append(libera()); p.append(mem()[0])
    dove=cur(); open('ritmo.txt','w').write('3')
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',2)
    time.sleep(80); home(); time.sleep(15); B=[x for x in blocchi()[n0:] if x.get('how')!='avvio' and (x.get('t') or 0)<=(t0+sec+5)*1000]; D=[x.get('dur') or 0 for x in B]
    o=dict(n=len(B),sec=sum(D),lungo=max(D or [0]),durate=D,pss=med(p),libera=med(l),dove=dove); R.append(o); print('MISURA',Q,nm,json.dumps(o),flush=True); ok('Player' in dove and not crash(),nm+': ancora nel film, nessuna chiusura',dove)
print('TUTTE',Q,json.dumps(R)); fine('filmonde')
