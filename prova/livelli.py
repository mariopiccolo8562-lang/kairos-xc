import json,re,subprocess as sp,sys,time
P='com.kairos.xc.locale'; bad=0; n=0
def adb(*a): return sp.run(['adb',*a],capture_output=True,timeout=60).stdout
def sh(c): return adb('shell',c).decode('utf8','ignore')
def nodes():
    for _ in range(4):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml'); t=adb('exec-out','cat','/sdcard/u.xml').decode('utf8','ignore')
        if '<node' in t: break
        time.sleep(1)
    r=[]
    for x in re.findall(r'<node [^>]+>',t):
        g=lambda k:(re.search(r' '+k+r'="([^"]*)"',x) or [0,''])[1]
        r.append((g('text'),g('resource-id').split('/')[-1],[int(v) for v in re.findall(r'\d+',g('bounds'))],g('class')))
    return r
def txt(): return [a[0] for a in nodes() if a[0]]
def shot(name):
    global n; n+=1; open(f'{n:02d}-{name}.png','wb').write(adb('exec-out','screencap','-p'))
def tap(what,wait=2.5,part=False):
    for _ in range(3):
        for a in nodes():
            if a[0].lower()==what.lower() or a[1]==what or (part and what in a[0]):
                b=a[2]; sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(wait); return True
        time.sleep(1.5)
    print('   NON TROVO',what,'in',txt()[:40]); return False
def typ(s,wait=1): sh('input text '+s.replace(' ','%s')); time.sleep(wait)
def key(k,wait=2): sh('input keyevent '+k); time.sleep(wait)
def ok(c,name,extra=''):
    global bad; print(('OK   ' if c else 'ERRORE ')+name, '' if c else extra); bad+=0 if c else 1

def cur(): return sh('dumpsys activity activities | grep -m1 -E "ResumedActivity|mResumedActivity"').strip().split('/')[-1][:40]
def home(): sh(f'appops get {P} REQUEST_INSTALL_PACKAGES | grep -q allow || appops set {P} REQUEST_INSTALL_PACKAGES allow; am start -n {P}/com.kairos.xc.ActivationActivity'); time.sleep(5)
def opens(): return re.findall(r'^APRE (\S+)',open('srv.log').read(),re.M)
def gray(name):
    shot(name); f=f'{n:02d}-{name}.png'
    return sp.run(['ffmpeg','-v','error','-i',f,'-vf','scale=32:18,format=gray','-f','rawvideo','-'],capture_output=True).stdout
def diff(a,b): return sum(abs(x-y) for x,y in zip(a,b))/max(1,len(a))
def moving(name):
    a=gray(name); time.sleep(2); b=gray(name+'-2'); return diff(a,b),a
def full(a): # immagine fino ai bordi: la mira di prova non ha angoli neri
    c=[a[0],a[31],a[17*32],a[17*32+31]]; return c

MT={'lite':'auto','o.engLive':'exo','o.engMovie':'auto','o.engSeries':'auto','o.hw':'auto','o.adaptQ':False,'o.drainQ':False,'o.simple':'off','o.plain':'off','p.quality':'auto','p.buffer':'balanced','preview':'click','o.liveFmt':'ts'}
def start(x):
    json.dump({**MT,**x},open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(12)
    t=txt(); tap('DOPO',3) if 'DOPO' in [y.upper() for y in t] else None
    tap('live',5)
def apre(): return re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M)
def bright(b):
    sh('screencap -p /sdcard/s.png'); open('s.png','wb').write(adb('exec-out','cat','/sdcard/s.png'))
    w,h=b[2]-b[0],b[3]-b[1]
    r=sp.run(['ffmpeg','-v','error','-i','s.png','-vf',f'crop={w//4}:{h*3//4}:{b[0]+w//8}:{b[1]+h//8},scale=32:36,format=gray','-f','rawvideo','-'],capture_output=True).stdout
    return r
def m(r): return sum(r)/max(1,len(r))
res={}
for name,x in [('ottimale',{}),('medio',{'p.start':'5'}),('piano',{'p.start':'8','lite':'max'})]:
    start(x); box=[a for a in nodes() if a[1]=='pbox']; print(name,'riquadro',box[:1])
    c=[a for a in nodes() if a[0]=='Canale Due']
    if not box or not c: ok(False,name+': lista',txt()[:30]); continue
    base=m(bright(box[0][2])); n0=len(apre()); b=c[0][2]; sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); t0=None; v=[]
    end=time.time()+30
    f0=None; ti=None
    while time.time()<end: # prima immagine (ferma, la scorta si riempie), poi il momento in cui il video parte davvero
        r=bright(box[0][2]); q=m(r); now=time.time()
        if f0 is None:
            if abs(q-base)>35 and q>70: f0=r; ti=now
            continue
        v.append((round(now-float(apre()[n0][1]),1),round(diff(r,f0),1)))
        if v[-1][1]>1.5: t0=now; break
    o=apre()[n0:]; res[name]=round(t0-float(o[0][1]),1) if t0 and o else None
    print('  ',name,'immagine dopo',round(ti-float(o[0][1]),1) if ti and o else None,'s, parte dopo',res[name],'s',o,round(base),v[-14:]); shot(name+'-anteprima')
    time.sleep(3); tap('Canale Due',6); o2=apre()[n0:]; d,a=moving(name+'-intero')
    ok('PlayerOver' in cur(),name+': schermo intero dall anteprima',cur()); ok(len(o2)==len(o),name+': nessun collegamento nuovo',o2); ok(d>1,name+': si muove',d)
    time.sleep(25); d,a=moving(name+'-dopo'); ok(d>1 and len(apre()[n0:])==len(o),name+': dopo 25 s continua, stesso collegamento',[d,apre()[n0:]])
print('TEMPI',res)
ok(all(res.get(k) for k in ('ottimale','medio','piano')) and res['ottimale']<res['medio']<res['piano'],'scorta: Ottimale < Medio < Piano anche dall anteprima',res)
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:2500])
open('logcat.log','w').write(sh('logcat -d -t 6000'))
print('ERRORI:',bad); sys.exit(1 if bad else 0)
