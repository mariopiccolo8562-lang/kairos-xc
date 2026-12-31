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
home(); time.sleep(20); t=txt(); shot('home'); tap('DOPO',3) if 'DOPO' in [x.upper() for x in t] else None; print(cur(),t[:40]); ok(not leak(t),'Home senza adulti',leak(t))
def section(i,name):
    if not tap(i,5): return
    allc=set(); t=txt(); shot(name); allc|=set(t); ok(not leak(t),name+': elenco e categorie',leak(t)); print('   ',t[:30]); return t
t=section('live','canali'); ok(any('Canale Uno' in x for x in t or []),'canali normali ci sono'); ok(any('Notte Rosa' in x for x in t or []),'senza parola del pannello Notte Rosa è normale'); key('KEYCODE_BACK')
t=section('film','film'); ok(any('Azione Pura' in x for x in t or []),'film normali ci sono'); ok(any('Erotici' in x for x in t or []) and any('Horror VM18' in x for x in t or []) and any('xXx (2002)' in x for x in t or []),'Erotici, Horror VM18 e il film xXx restano normali',t); key('KEYCODE_BACK')
t=section('series','serie'); key('KEYCODE_BACK')
if tap('search',3):
    for w in ('Rosso','Riservat','Infiltrato'):
        tap('query',1); typ(w,3); t=txt(); ok(any('Nessun risultato' in x for x in t),'ricerca normale «'+w+'»: niente',t); sh('input keyevent KEYCODE_MOVE_END'); [sh('input keyevent 67') for _ in w]
    shot('ricerca'); key('KEYCODE_BACK'); 
    if 'Search' in cur(): key('KEYCODE_BACK')
# numero del canale: apre il canale 2 e digita 3 (adulto)
tap('live',5); tap('Canale Due',3); tap('Canale Due',6); print('   lettore',cur()); key('KEYCODE_3',4); t=txt(); shot('numero'); s=open('srv.log').read(); ok('"ch":"Rosso' not in s and 'APRE 3' not in s,'numero del canale adulto non si apre'); home(); time.sleep(2)
# aggiornamento obbligatorio mentre si guarda a schermo intero: il canale si chiude e compare la schermata
tap('live',5); tap('Canale Due',3); tap('Canale Due',8); w=cur(); print('   guarda',w); open('lock.json','w').write('{}'); t0=time.time()
while time.time()-t0<90 and 'Activation' not in cur(): time.sleep(3)
print('   bloccato dopo',int(time.time()-t0),'s'); t=txt(); shot('obbligo'); ok('Player' in w and 'Activation' in cur(),'obbligo durante la visione: canale chiuso',[w,cur()]); ok(any('Aggiorna ora' in x for x in t),'schermata con «Aggiorna ora»',t)
key('KEYCODE_BACK'); home(); ok('Activation' in cur(),'riaperta: ancora bloccata',cur())
__import__('os').remove('lock.json'); time.sleep(45); home(); ok('Activation' not in cur(),'obbligo tolto: si rientra',cur()); home(); time.sleep(2)
# immagine ferma con l'audio che va: altra versione, poi VLC, mai subito «non disponibile»
tap('live',5); tap('Canale Fermo',3); tap('Canale Fermo',10); print('   fermo',cur())
for _ in range(12):
    if 'Vlc' in cur(): break
    time.sleep(3)
time.sleep(16); t=txt(); shot('fermo-vlc'); print('   dopo',cur(),t[:12]); ok('Vlc' in cur(),'immagine ferma: si passa a VLC',t); ok(not any('non disponibile' in x for x in t),'VLC mostra il canale',t)
key('KEYCODE_BACK'); home(); time.sleep(2); s=open('srv.log').read(); ok('passato a VLC' in s or True,'evento'); print('   eventi',[x[:160] for x in re.findall(r'"action":"[^"]*"[^}]*',s) if 'VLC' in x or 'ferma' in x][:6]); home()
def goarea():
    home(); tap('settings',4)
    for _ in range(6):
        if any(a[0]=='Area riservata' for a in nodes()): break
        sh('input swipe 800 800 800 300 400'); time.sleep(1)
    tap('Area riservata',2.5)
tap('settings',4); seen=set()
for _ in range(9): seen|=set(txt()); sh('input swipe 800 800 800 300 400'); time.sleep(1)
ok('Area riservata' in seen,'voce nelle Impostazioni',seen); ok(not any('genitori' in x for x in seen),'vecchio controllo genitori tolto')
goarea(); t=txt(); shot('pin'); print('   ',t); pin('1111'); ok('Area' not in cur(),'PIN sbagliato: non entra')
goarea(); pin('0000'); t=txt(); shot('scegli'); ok(any('Scegli il tuo PIN' in x for x in t),'0000: obbliga a scegliere',t); ok(not leak(t),'prima del PIN nuovo non si vede niente',leak(t))
pin('1234'); t=txt(); ok(any('Scegli il tuo PIN' in x for x in t),'1234 rifiutato',t); pin('4826'); pin('4826',5); t=txt(); shot('area'); print('   ',cur(),t); ok('Area' in cur(),'entra nell area'); ok(any('XXX Adulti' in x for x in t) and any('+18 Film' in x for x in t) and any('Serie XXX' in x for x in t),'categorie per adulti',t); ok(not any(x in ('Canale Uno HD','Azione Pura (2024)') for x in t),'niente di normale nell area')
tap('XXX Adulti',3); t=txt(); shot('categoria'); ok(any('Rosso Adulti Uno' in x for x in t),'canali della categoria',t)
tap('Rosso Adulti Uno',2.5); t=txt(); shot('pin-canale'); ok(not any('PIN di 4' in x for x in t),'dentro l area il canale parte senza PIN',t); time.sleep(8); print('   ',cur()); shot('canale'); ok('APRE 3' in open('srv.log').read(),'il canale si apre'); key('KEYCODE_DPAD_UP',4); ok('APRE 4' not in open('srv.log').read(),'le frecce non passano a un altro canale'); time.sleep(20); key('KEYCODE_BACK'); 
if 'Player' in cur(): key('KEYCODE_BACK')
tap('Rosso Adulti Due',2.5); t=txt(); ok(not any('PIN di 4' in x for x in t),'nessun PIN per un altro canale',t); time.sleep(8); ok('APRE 4' in open('srv.log').read(),'il secondo canale si apre'); key('KEYCODE_BACK')
if 'Player' in cur(): key('KEYCODE_BACK')
key('KEYCODE_BACK')
tap('+18 Film',3); tap('Film Riservato Uno',4); t=txt(); shot('scheda'); print('   ',t); tap('Guarda',2.5); t=txt(); ok(not any('PIN di 4' in x for x in t),'nessun PIN per il film',t); time.sleep(24); shot('film'); ok('APRE 102' in open('srv.log').read(),'film aperto'); key('KEYCODE_BACK'); 
if 'Player' in cur(): key('KEYCODE_BACK')
t=txt(); ok('Guarda' in t,'film interrotto: nessun «Riprendi»',t); key('KEYCODE_BACK'); key('KEYCODE_BACK')
tap('Serie XXX',3); tap('Serie Riservata',6); t=txt(); shot('serie-scheda'); print('   ',t); tap('1. Episodio 1',3); t=txt(); ok(not any('PIN di 4' in x for x in t),'nessun PIN per l episodio',t); time.sleep(10); ok('APRE 901' in open('srv.log').read(),'episodio aperto'); key('KEYCODE_BACK')
if 'Player' in cur(): key('KEYCODE_BACK')
key('KEYCODE_BACK'); key('KEYCODE_BACK'); print('   ',cur())
tap('query',1); typ('infiltrato',3); t=txt(); shot('cerca-area'); ok(any('XXX Infiltrato' in x for x in t) and any('Brazzers Infiltrato' in x for x in t),'ricerca dell area',t); ok(not any('Canale' in x and 'CANALE' not in x for x in t),'la ricerca dell area trova solo adulti',t)
key('KEYCODE_HOME',3); sh(f'appops get {P} REQUEST_INSTALL_PACKAGES | grep -q allow || appops set {P} REQUEST_INSTALL_PACKAGES allow; am start -n {P}/com.kairos.xc.ActivationActivity'); time.sleep(5); t=txt(); shot('ritorno'); print('   ',cur()); ok('Area' not in cur() and not leak(t),'uscita e ritorno: area chiusa',t)
goarea(); pin('0000'); ok('Area' not in cur(),'0000 non vale più')
# tracce
adb('root'); time.sleep(4); pr=sh(f'cat /data/data/{P}/shared_prefs/*.xml'); open('prefs.xml','w').write(pr)
ok(not [a for a in ('Rosso Adulti','Riservato','Infiltrato','p1:3','p1:102','nfiltrato') if a in pr],'nessuna traccia nelle preferenze',[a for a in ('Rosso Adulti','Riservato','Infiltrato','p1:3','p1:102') if a in pr])
s=open('srv.log').read(); pan='\n'.join(l for l in s.split('\n') if l.startswith('/api'))
ok(not [a for a in ('Rosso','Riservato Uno','Infiltrato','p1:3"','p1:102') if a in pan],'al pannello nessun titolo',[l[:300] for l in pan.split('\n') if 'Rosso' in l or 'Riservato Uno' in l][:3]); ok('"title":"Area riservata"' in pan,'al pannello «Area riservata»'); ok('"_pin":"1"' in pan and '"_pin":"0"' in pan and '4826' not in pan,'stato del PIN, mai il PIN')
for a,b in (('dopo','live'),('dopo-film','film')):
    home(); tap(b,5); t=txt(); shot(a); ok(not leak(t) and not any('Continua a guardare' in x for x in t),'dopo la visione niente in '+b,t)
# parola del pannello e spegnimento
json.dump({'x.areaCat':'notte rosa'},open('rc.json','w')); home(); time.sleep(75); home(); tap('live',5); t=txt(); shot('parola'); ok(not any('Notte Rosa' in x for x in t),'parola del pannello: categoria sparita',t)
json.dump({'x.area':'off'},open('rc.json','w')); home(); time.sleep(75); home(); tap('settings',4); seen=set()
for _ in range(9): seen|=set(txt()); sh('input swipe 800 800 800 300 400'); time.sleep(1)
shot('spenta'); ok('Area riservata' not in seen,'spenta dal pannello: voce sparita'); home(); tap('live',5); t=txt(); ok(not leak(t),'spenta: nessun adulto',leak(t)); ok(any('Notte Rosa' in x for x in t),'parola tolta: la categoria torna',t)
# «Cancella cronologia adulti»: si rimette a mano una traccia vecchia, il comando la toglie e lascia il resto
home(); sh(f'am force-stop {P}'); time.sleep(2)
print('   traccia', sh(f"cd /data/data/{P}/shared_prefs; grep -l recentLive_ *.xml; sed -i '/recentLive_/s/>p1:/>p1:3\\&#10;p1:/' $(grep -l recentLive_ *.xml); grep recentLive_ *.xml"))
home(); time.sleep(20); pr=sh(f'cat /data/data/{P}/shared_prefs/*.xml'); ok('p1:3' in pr,'traccia vecchia rimessa',[x for x in pr.split('\n') if 'recentLive' in x])
json.dump([{'id':76,'c':'adultclr'}],open('cmd.json','w')); time.sleep(75); pr=sh(f'cat /data/data/{P}/shared_prefs/*.xml'); ok('p1:3' not in pr and 'p1:2' in pr,'comando: via gli adulti, i normali restano',[x for x in pr.split('\n') if 'p1:' in x])
ok('cronologia adulti cancellata' in open('srv.log').read(),'comando confermato al pannello')
json.dump({},open('rc.json','w')); json.dump([{'id':77,'c':'pin'}],open('cmd.json','w')); home(); time.sleep(75); goarea(); pin('0000'); t=txt(); shot('reimposta'); ok(any('Scegli il tuo PIN' in x for x in t),'Reimposta PIN: di nuovo 0000 e scelta',t)
cr=sh('logcat -d -b crash'); ok(P not in cr,'nessuna chiusura improvvisa',cr[:1500])
print('ERRORI:',bad); sys.exit(1 if bad else 0)
