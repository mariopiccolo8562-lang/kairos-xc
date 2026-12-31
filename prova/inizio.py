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
    global n; n+=1; name=re.sub(r'[^\w -]','',name); open(f'{n:02d}-{name}.png','wb').write(adb('exec-out','screencap','-p'))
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
    shot(name); f=f'{n:02d}-'+re.sub(r'[^\w -]','',name)+'.png'
    return sp.run(['ffmpeg','-v','error','-i',f,'-vf','scale=32:18,format=gray','-f','rawvideo','-'],capture_output=True).stdout
def diff(a,b): return sum(abs(x-y) for x,y in zip(a,b))/max(1,len(a))
def moving(name):
    a=gray(name); time.sleep(2); b=gray(name+'-2'); return diff(a,b),a
def full(a): # immagine fino ai bordi: la mira di prova non ha angoli neri
    c=[a[0],a[31],a[17*32],a[17*32+31]]; return c

def where():
    a=nodes(); c=[x[0] for x in a if x[1]=='catName']; f=re.search(r'<node [^>]*focused="true"[^>]*>',adb('exec-out','cat','/sdcard/u.xml').decode('utf8','ignore')); return (c or [''])[0],[x[0] for x in a if x[0].startswith('Canale') or x[0].startswith('Nascosto')][:3]
def top(name): w=where(); shot(name); print('   ',name,w,cur()); ok('Tutti i canali' in w[0] and w[1][:1]==['Canale Uno HD'],name,w)
def stay(name): w=where(); shot(name); print('   ',name,w,cur()); ok('Generali' in w[0],name,w)
def guarda():
    tap('Generali',4); tap('Canale Grande FHD',5); tap('Canale Grande FHD',6); print('    guarda',cur()); ok('Player' in cur(),'si guarda un canale della cartella',cur())
def back():
    for _ in range(3):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
home(); time.sleep(20); t=txt(); tap('DOPO',3) if 'DOPO' in [x.upper() for x in t] else None
tap('live',5); top('prima apertura: inizio'); guarda(); back(); stay('tornato dal video: stessa cartella')
key('KEYCODE_BACK',3); tap('live',5); top('menu e di nuovo lista: inizio')
guarda(); back(); stay('tornato dal video, secondo giro'); tap('search',4); print('    ricerca',cur()); ok('SearchActivity' in cur(),'ricerca aperta',cur())
for _ in range(3):
    if 'SearchActivity' in cur(): key('KEYCODE_BACK',3)
print('    dopo la ricerca',cur()); ok('LiveActivity' in cur(),'indietro dalla ricerca: lista',cur()); top('dalla ricerca alla lista: inizio')
guarda(); back(); stay('dopo la ricerca la cartella funziona ancora'); key('KEYCODE_BACK',3); ok('HomeActivity' in cur(),'indietro: menu',cur()); tap('live',5); top('menu, terzo giro: inizio')
key('KEYCODE_HOME',5); home(); tap('live',5); top('uscito con Home e rientrato: inizio')
guarda(); key('KEYCODE_HOME',5); home(); time.sleep(3); back(); tap('live',5) if 'HomeActivity' in cur() else None; top('uscito mentre guardava e rientrato: inizio')
guarda(); back(); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(5); tap('live',5); top('app chiusa e riaperta: inizio')
guarda(); back(); stay('prima di spegnere'); key('KEYCODE_SLEEP',6); key('KEYCODE_WAKEUP',3); sh('wm dismiss-keyguard'); time.sleep(4); print('    risveglio',cur()); tap('live',5) if 'HomeActivity' in cur() else None; top('TV spenta e riaccesa sulla lista: inizio')
tap('Canale Due',5); tap('Canale Due',6); ok('Player' in cur(),'dopo tutto i canali si aprono',cur())
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:2500]); open('logcat.log','w').write(sh('logcat -d -t 6000'))
print('ERRORI:',bad); sys.exit(1 if bad else 0)
