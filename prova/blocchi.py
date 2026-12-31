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
def ev(kind='block'):
    out=[]
    for x in open('srv.log').read().splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: out+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('problem')==kind]
        except Exception as e: print('   riga non letta',x[:200])
    return out
def allev():
    return sum((ev(k) for k in ('stall','freeze','error','unreach')),[])
def back():
    for _ in range(3):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def opn(c): tap(c,5); tap(c,5)
start({})
opn('Canale Due'); ok('Player' in cur(),'schermo intero',cur()); time.sleep(60); d,a=moving('buono'); ok(d>1,'canale buono: si muove',d); back(); time.sleep(25); ok(not ev(),'canale buono: nessun blocco',ev())
e0=len(ev()); opn('Canale Muto'); time.sleep(75); x=[q for q in apre() if q[0].startswith('11')]; print('   muto',x); d,a=moving('muto'); ok(d>1,'canale muto: riparte da solo',d); back(); time.sleep(25)
e=ev()[e0:]; print('   ',e); ok(len(e)==1 and e[0]['outcome']=='ripartito' and 8<=e[0]['dur']<=25 and e[0]['tries']>=0 and e[0]['fmt'] in ('ts','hls') and e[0]['engine']=='exo','canale muto: UNA riga con durata, formato e lettore',e)
e0=len(ev()); home(); start({'preview':'off'}); tap('Canale Salta FHD',5); ok('Player' in cur(),'senza anteprima: subito schermo intero',cur()); time.sleep(170); x=[q[0] for q in apre() if q[0][:2] in ('31','32')]; print('   salta',x); ok(x[:1]==['31.ts'] and any(q.startswith('32') for q in x),'si blocca di continuo: passa alla versione HD',x)
time.sleep(40); back(); time.sleep(25); e=ev()[e0:]; print('   ',e); ok(len(e)>=2 and all(q['title']=='Canale Salta FHD' for q in e) and all(q['dur']>=3 for q in e),'singhiozzo: una riga per blocco',e)
e0=len(ev()); start({}); opn('Canale Salta HD'); time.sleep(30); back(); time.sleep(25); ok(len(ev())==e0,'versione HD buona: nessun blocco',ev()[e0:])
back(); home(); tap('film',6); t=txt(); print(t[:30]); e0=len(ev())
if tap('Azione Pura',5,True):
    tap('guarda',6,True) or key('KEYCODE_DPAD_CENTER',6); time.sleep(10); print('  film',cur())
    ok('Player' in cur(),'film aperto',cur())
    for _ in range(6): key('KEYCODE_DPAD_RIGHT',.4)
    time.sleep(12); key('KEYCODE_DPAD_CENTER',15); key('KEYCODE_DPAD_CENTER',8); shot('film'); back(); time.sleep(25)
    ok(len(ev())==e0,'film mandato avanti e messo in pausa: nessun blocco',ev()[e0:])
bad2=[q for q in allev() if q.get('outcome') in ('non risolto','chiuso')]; ok(not bad2,'nessun «non risolto» o «chiuso» falso',bad2)
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:2500])
open('logcat.log','w').write(sh('logcat -d -t 6000'))
print('ERRORI:',bad); sys.exit(1 if bad else 0)
