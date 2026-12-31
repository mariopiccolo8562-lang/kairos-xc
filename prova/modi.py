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

MODI={'mirko':{'o.adaptQ':False,'o.drainQ':False,'p.buffer':'balanced','p.quality':'auto','o.simple':'off','o.engLive':'exo','o.liveFmt':'ts'},
 'max':{'o.adaptQ':False,'o.drainQ':False,'p.buffer':'balanced','p.quality':'max','o.simple':'on','p.start':'auto','p.solid':'off','o.engLive':'auto','o.liveFmt':'ts'}}
def times(i): return [(a,float(t)) for a,t in re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M) if a.split('.')[0]==i]
def back():
    for _ in range(3):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
json.dump(MODI['mirko'],open('rc.json','w'))
home(); time.sleep(20); t=txt(); tap('DOPO',3) if 'DOPO' in [x.upper() for x in t] else None
for m in ('mirko','max'):
    print('=====',m); json.dump(MODI[m],open('rc.json','w')); open('muto.txt','w').write('1'); home(); time.sleep(75); home(); tap('live',5)
    # schermo intero: stesso video, sempre ExoPlayer
    o0=len(opens()); tap('Canale Due',5); tap('Canale Due',6); d,a=moving(m+'-intero'); ok('PlayerOver' in cur() and len(opens()[o0:])==1 and d>1,m+': il video si allarga, un collegamento',[cur(),opens()[o0:],d]); back()
    # canale che si ammutolisce senza errore: si aspetta, poi si riapre lo stesso e riparte
    b=len(times('11')); tap('Canale Muto',4); tap('Canale Muto',4); time.sleep(62); x=times('11')[b:]; gaps=[round(q[1]-p[1]) for p,q in zip(x,x[1:])]; print('   muto',x,gaps,cur())
    ok(len(x)==2,m+': muto, una sola riapertura',x); ok(bool(gaps) and gaps[0]>=10,m+': prima di riaprire aspetta',gaps); ok(len({q[0] for q in x})==1,m+': riapre lo stesso indirizzo',x)
    d,a=moving(m+'-muto'); t=txt(); ok(d>1,m+': il canale riparte da solo',d); ok(not any('non disponibile' in q for q in t),m+': nessun messaggio',t); back()
    # canale rifiutato dal server: 4 tentativi, poi il messaggio
    b=len(times('12')); tap('Canale Rifiuta',5); tap('Canale Rifiuta',3); t0=time.time(); seen=False
    while time.time()-t0<70 and not seen: seen=any('Canale non disponibile' in q for q in txt())
    ok('Player' in cur(),m+': rifiuta, schermo intero',cur())
    x=times('12')[b:]; gaps=[round(q[1]-p[1],1) for p,q in zip(x,x[1:])]; print('   rifiuta',x,gaps,round(time.time()-t0),'s'); shot(m+'-rifiuta'); ok(seen,m+': alla fine il messaggio',txt())
    if m=='mirko': ok(any('m3u8' in q[0] for q in x) and any('.ts' in q[0] for q in x),'mirko: HLS e TS a turno',x)
    else:
        # 4.1.29, cinque secondi di nero: il server dice subito di no al TS e l'app prova subito l'HLS. Conta come uno dei quattro tentativi, quindi le attese sono due (2 e 4 secondi)
        # e non tre (2, 4 e 8), e il messaggio esce prima: 13 secondi al posto di 22 (giri 52531332939 e 52526738656). Più tardi di prima non deve uscire mai
        ok(max(gaps or [0])>=3.5,'max: fra un tentativo e l\'altro aspetta sempre di piu (fino a 4 secondi)',gaps); ok(sum('m3u8' in q[0] for q in x)<=2,'max: l\'HLS si prova al massimo due volte, niente avanti e indietro',x); ok(x[-1][1]-x[0][1]<=33,'max: il messaggio non arriva più tardi di prima (i tentativi finivano dopo 33 secondi)',gaps)
    n1=len(times('12')); time.sleep(12); ok(len(times('12'))==n1,m+': dopo il messaggio non insiste',times('12')[n1:]); back()
    # canale partito che poi cade di continuo: si riapre senza limite, mai il messaggio
    if m=='mirko':
        open('cade.txt','w').write('1'); b=len(times('13')); tap('Canale Cade',5); tap('Canale Cade',5); time.sleep(16); open('cade.txt','w').write('0'); time.sleep(30); x=times('13')[b:]; t=txt(); print('   cade',len(x),t[:6]); time.sleep(1); ok(len(x)>=7 and not any('non disponibile' in q for q in t),'mirko: dopo che e partito riprova senza limite',[len(x),t[:8]])
        import os; os.remove('cade.txt'); time.sleep(8); d,a=moving('cade-torna'); ok(d>1,'mirko: quando il server torna, il canale torna',d); back()
s=open('srv.log').read(); print('   eventi',sorted(set(re.findall(r'"action":"(riaperto[^"]*|canale non disp[^"]*)"',s)))); ok('come MirkoTeam' in s and 'come MaxPlayer' in s,'riaperture dette al pannello')
for m in ('mirko','max'): pass
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:2500]); open('logcat.log','w').write(sh('logcat -d -t 6000'))
print('ERRORI:',bad); sys.exit(1 if bad else 0)
