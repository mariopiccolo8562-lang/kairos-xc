# 2 gennaio 2027: un film che arriva piu piano di quanto si guarda (finto.mjs, CASI=lentomet, ritmo.txt = secondi di film al secondo). Quanti blocchi vede il
# cliente in quattro minuti con «Film stabili» (x.film): spenta; accesa da prima; accesa dal pannello a meta film, dopo i primi due blocchi (e' quello che fa
# «Ripara da solo»); accesa ma con VLC (il passo dopo di «Ripara da solo»). E' una misura: i numeri si leggono nella riga MISURA.
exec(open('prova/comuni27.py').read())
import glob
if not os.path.exists('lungo.mp4'): sp.run('ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 600 -c:v libx264 -preset ultrafast -g 25 -b:v 800k -maxrate 800k -bufsize 800k -pix_fmt yuv420p -c:a aac -movflags faststart lungo.mp4',shell=True,check=True)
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
M={}
def giro(nm,ritmo,x,sec=240,meta=None):
    open('ritmo.txt','w').write(str(ritmo)); start({**CFG,**x}); back(); n0=len(blocchi()); guarda('Azione Pura (2024)'); t0=time.time()*1000; sw=0
    time.sleep(8); print('  ',nm,'schermo',cur())
    while time.time()*1000-t0<sec*1000:
        if meta and not sw and time.time()*1000-t0>=meta*1000: cambia(**{'x.film':'on'}); sw=time.time()*1000
        time.sleep(2)
    fine_=cur(); shot(nm); t1=time.time()*1000
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',2)
    time.sleep(80); home(); time.sleep(15)
    R=[o for o in blocchi()[n0:] if t0-5000<=(o.get('t') or 0)<=t1+5000]; dopo=[o for o in R if sw and o['t']>sw+20000]; imp=len(re.findall('impostazioni nuove del pannello',log()))
    M[nm]=dict(n=len(R),sec=round(sum((o.get('dur') or 0) for o in R)/(1000 if any((o.get('dur') or 0)>500 for o in R) else 1)),dopo=len(dopo),film=sum(1 for o in R if o.get('film')),eng=sorted({str(o.get('engine')) for o in R}))
    print('MISURA',nm,json.dumps(M[nm]),'schermo alla fine',fine_,'riaperto dal pannello',imp); print('   righe',json.dumps(R)[:900]); ok(('Player' in fine_ or 'Vlc' in fine_) and not crash(),nm+': si e ancora nel film, nessuna chiusura',fine_)
installa('nuova.apk',False); radice()
giro('spenta',0.8,{'x.film':'off'}); giro('accesa',0.8,{'x.film':'on'}); giro('meta',0.8,{'x.film':'off'},300,75); giro('vlc',0.8,{'x.film':'on','o.engMovie':'vlc','o.engSeries':'vlc'})
giro('spenta93',0.93,{'x.film':'off'},300); giro('accesa93',0.93,{'x.film':'on'},300)
ok(M['spenta']['n']>=3,'controprova del banco: spenta, tanti blocchi',M['spenta']); ok(M['accesa']['n']<M['spenta']['n'],'accesa da prima: meno blocchi',M)
print('TUTTE',json.dumps(M)); fine('lentomet')
