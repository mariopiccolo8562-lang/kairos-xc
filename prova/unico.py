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
home(); time.sleep(20); t=txt(); tap('DOPO',3) if 'DOPO' in [x.upper() for x in t] else None
tap('live',5)
# 1) stesso canale: un solo collegamento prima e dopo
o0=len(opens()); tap('Canale Due',6); o1=opens()[o0:]; d,a=moving('anteprima'); print('   anteprima',o1,round(d,1)); ok(len(o1)>=1,'anteprima: canale aperto',o1)
tap('Canale Due',6); w=cur(); o2=opens()[o0:]; print('   schermo intero',w,o2); ok('PlayerOver' in w,'schermo intero sopra l anteprima',w); ok(o2==o1,'NESSUN collegamento nuovo',[o1,o2])
time.sleep(6); d,a=moving('intero'); print('   bordi',full(a),'movimento',round(d,1)); ok(d>1,'a schermo intero il video si muove',d); ok(sum(1 for x in full(a) if x>25)>=2,'video fino ai bordi',full(a))
t=txt(); print('   testi',t[:12]); ok(not any('non disponibile' in x or 'non risponde' in x for x in t),'nessun messaggio',t)
time.sleep(40); d,a=moving('intero-40s'); ok(d>1,'dopo 40 s si muove ancora',d); ok(opens()[o0:]==o1,'dopo 40 s ancora un collegamento',opens()[o0:])
a=gray('senza-barra'); key('KEYCODE_DPAD_CENTER',1); b=gray('barra'); print('   barra: guardare la foto'); time.sleep(7)
# 2) indietro: la lista com era, niente video
key('KEYCODE_BACK',3)
if 'PlayerOver' in cur(): key('KEYCODE_BACK',3)
t=txt(); shot('lista'); print('   dopo',cur()); ok('LiveActivity' in cur(),'indietro: lista canali',cur()); ok(any('Canale Uno' in x for x in t) and any('Generali' in x for x in t),'lista e categorie al loro posto',t[:30])
b=[a for a in nodes() if a[1]=='pbox']; ok(bool(b) and b[0][2][2]-b[0][2][0]<900,'riquadro tornato piccolo',b)
# 3) secondo giro + cambio canale: lettore suo
o0=len(opens()); tap('Canale Due',5); tap('Canale Due',5); ok('PlayerOver' in cur(),'secondo giro',cur()); o1=opens()[o0:]; key('KEYCODE_DPAD_UP',9); o2=opens()[o0:]; print('   cambio canale',o1,o2)
ok(len(o2)>len(o1),'cambio canale: apre il nuovo',o2); d,a=moving('cambio'); ok(d>1,'il canale nuovo si muove',d); ok(sum(1 for x in full(a) if x>25)>=2,'canale nuovo a tutto schermo',full(a))
key('KEYCODE_BACK',3); key('KEYCODE_BACK',3) if 'Player' in cur() else None; ok('LiveActivity' in cur(),'indietro dopo il cambio',cur())
# 4) tasto Home mentre si guarda e ritorno
tap('Canale Due',5); tap('Canale Due',6); sh('input keyevent KEYCODE_HOME'); time.sleep(5); home(); time.sleep(6); print('   ritorno da Home',cur()); shot('ritorno'); 
if 'Player' in cur(): d,a=moving('ritorno-video'); ok(d>1,'ritorno da Home: si muove',d)
for _ in range(3):
    if 'Player' in cur(): key('KEYCODE_BACK',3)
# 5) due OK in fretta
home(); tap('live',5)
o0=len(opens()); x=[a for a in nodes() if a[0]=='Canale Due'][0][2]; c=f'input tap {(x[0]+x[2])//2} {(x[1]+x[3])//2}'; sh(c+'; sleep 0.5; '+c); time.sleep(9); d,a=moving('fretta'); print('   in fretta',cur(),opens()[o0:],round(d,1)); ok('Player' in cur() and d>1,'due OK in fretta: si vede',[cur(),d])
key('KEYCODE_BACK',3); key('KEYCODE_BACK',3) if 'Player' in cur() else None
# 6) FHD con la sorella HD: a schermo intero resta quella dell anteprima, senza riaprire
o0=len(opens()); tap('Canale Grande FHD',6); o1=opens()[o0:]; tap('Canale Grande FHD',8); print('   FHD',o1,opens()[o0:],cur()); ok(opens()[o0:]==o1 and 'PlayerOver' in cur(),'FHD: resta la versione dell anteprima',opens()[o0:])
key('KEYCODE_BACK',3); key('KEYCODE_BACK',3) if 'Player' in cur() else None
# 7) immagine ferma: i rimedi di sempre partono anche da qui
tap('Canale Fermo',3); tap('Canale Fermo',10)
for _ in range(12):
    if 'Vlc' in cur(): break
    time.sleep(3)
print('   fermo',cur()); shot('fermo'); ok('Vlc' in cur(),'immagine ferma: si passa ancora a VLC',cur())
for _ in range(3):
    if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
# 8) VLC scelto dal pannello e spegnimento
json.dump({'x.unico':'off'},open('rc.json','w')); home(); time.sleep(75); home(); tap('live',5); sh('input swipe 900 300 900 900 200'); time.sleep(2); o0=len(opens()); tap('Canale Due',5); tap('Canale Due',8); print('   spento',cur(),opens()[o0:]); ok('PlayerActivity' in cur() and len(opens()[o0:])>=2,'spento dal pannello: come prima',[cur(),opens()[o0:]])
s=open('srv.log').read(); ok('anteprima allargata' in s,'detto al pannello'); cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:2500])
open('logcat.log','w').write(sh('logcat -d -t 6000'))
print('ERRORI:',bad); sys.exit(1 if bad else 0)
