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
ADULT=['Rosso','XXX','+18','Riservat','Infiltrato']
def leak(t): return [x for x in t if any(a in x for a in ADULT) and x!='Area riservata']
def pin(p,wait=2.5):
    typ(p); tap('OK',wait)
def home():
    sh(f'appops get {P} REQUEST_INSTALL_PACKAGES | grep -q allow || appops set {P} REQUEST_INSTALL_PACKAGES allow; am start -n {P}/com.kairos.xc.ActivationActivity'); time.sleep(5)
def cur(): return sh('dumpsys activity activities | grep -m1 -E "ResumedActivity|mResumedActivity"').strip().split('/')[-1][:40]
def goarea():
    home(); tap('settings',4)
    for _ in range(6):
        if any(a[0]=='Area riservata' for a in nodes()): break
        sh('input swipe 800 800 800 300 400'); time.sleep(1)
    tap('Area riservata',2.5)

def back():
    key('KEYCODE_BACK')
    if 'Player' in cur(): key('KEYCODE_BACK')
def prefs(): # con le TV simulate vecchie ogni tanto il comando torna vuoto, senza nemmeno un errore: si rilegge
    for _ in range(5):
        p=sh(f'cat /data/data/{P}/shared_prefs/*.xml')
        if '<map' in p: return p
        time.sleep(1)
    return p
adb('root'); time.sleep(4)
home(); time.sleep(25); t=txt(); print(cur(),t[:20]); tap('DOPO',3) if 'DOPO' in [x.upper() for x in t] else None
home(); tap('live',5); tap('XXX Adulti',3); tap('Rosso Adulti Uno',3); tap('Rosso Adulti Uno',20); print('  ',cur()); back(); home()
tap('live',5); tap('Generali',3); tap('Canale Uno HD',3); tap('Canale Uno HD',20); back(); home()
for c,f in (('Film Azione','Azione Pura (2024)'),('+18 Film','Film Riservato Uno')):
    tap('film',5); tap(c,3); tap(f,4); tap('fav',1.5); tap('Guarda',35); print('  ',cur()); back(); home()
time.sleep(3); a=prefs(); open('prima.xml','w').write(a); shot('prima')
tap('film',5); z=txt(); home(); ok('p1:102' in a and ('Continua a guardare','2') in list(zip(z,z[1:])),'prima: la cronologia vecchia c e davvero'); ok('p1:101' in a,'prima: film normale in cronologia')
sh(f'am force-stop {P}'); print(adb('install','-r','nuova.apk').decode()[-200:]); sh('logcat -c')
home(); tap('film',4); t=txt(); shot('subito'); ok(not leak(t),'subito dopo l aggiornamento: film senza adulti',leak(t)); home(); time.sleep(40)
b=prefs(); open('dopo.xml','w').write(b); ok(not any(x in b for x in ('Film Riservato','p1:102','Rosso Adulti','>p1:3')),'cronologia vecchia degli adulti cancellata',[x for x in ('Film Riservato','p1:102','Rosso Adulti','>p1:3') if x in b])
ok('p1:101' in b and 'p1:1<' in b,'cronologia e preferiti normali restano')
tap('film',5); t=txt(); shot('film-dopo'); print('  ',t); ok(('Continua a guardare','1') in list(zip(t,t[1:])) and not leak(t),'Continua a guardare solo con i normali',t)
goarea(); pin('0000'); pin('4826'); pin('4826',5); t=txt(); shot('area'); ok('Area' in cur() and 'XXX Adulti' in t,'area piena senza riscaricare',t)
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:1500]); print('ERRORI:',bad); sys.exit(1 if bad else 0)
