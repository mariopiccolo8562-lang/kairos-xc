# 4.1.23: la versione piu' leggera del canale e' morta: si torna a quella che andava (prima: rotellina per sempre)
import json,re,sys,time,os
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
APP=os.environ.get('APP','xc'); P=os.environ.get('PKG',P); O=json.load(open('prova/opzioni.json'))[APP]
def apre(): return re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M)
def back():
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def crash(): return P in sh('logcat -d -b crash')
def caso(come,nm):
    open('morta.txt','w').write(come); a0=len(apre())
    json.dump({**O['mt'],'preview':'off'},open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(12)
    t=[y.upper() for y in txt()]
    if 'DOPO' in t: tap('DOPO',3)
    if APP=='portal': sh(f'am start -n {P}/com.kairos.xc.LiveActivity'); time.sleep(5)
    else: tap('live',5)
    tap('Canale Salta FHD',6)
    if 'Player' not in cur(): tap('Canale Salta FHD',6)
    ok('Player' in cur(),nm+': schermo intero',cur()); t0=time.time()
    while time.time()-t0<330 and not any(q[0].startswith('32') for q in apre()[a0:]): time.sleep(5)
    t1=time.time()-t0; x=[q[0] for q in apre()[a0:]]; ok(any(q.startswith('32') for q in x),nm+': prova la versione HD',x)
    time.sleep(75); x=[q[0] for q in apre()[a0:]]; i=next((j for j,q in enumerate(x) if q.startswith('32')),len(x)); dopo=x[i:]
    print('   ',nm,'HD dopo',int(t1),'s; aperture',x)
    ok(any(q.startswith('31') for q in dopo),nm+': torna alla versione che andava',dopo); k=[]
    for j in range(12):
        d,_=moving(f'{nm}-{j}'); k.append(int(d>1)); time.sleep(2)
    ok(sum(k)>=3,nm+': il video si rivede',k); c=len([q for q in x if q.startswith('32')])
    time.sleep(120); x2=[q[0] for q in apre()[a0:]]; c2=len([q for q in x2 if q.startswith('32')])
    print('   ',nm,'aperture HD',c,'poi',c2,'movimento',k); ok(c2-c<=1 and c2<=8,nm+': la versione morta non si riprova di continuo',(c,c2,x2))
    ok(not any('non disponibile' in q for q in txt()),nm+': nessun messaggio',txt()[:8]); back(); ok(not crash(),nm+': nessuna chiusura',sh('logcat -d -b crash')[:1500])
if APP=='portal': adb('root'); time.sleep(5)
shot('avvio'); home(); time.sleep(15)
caso('404','morta404'); caso('muta','mortamuta')
os.remove('morta.txt'); open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
