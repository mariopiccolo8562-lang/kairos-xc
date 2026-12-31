# C. PERCHÉ SI È CHIUSA (4.1.39). Si fa chiudere l'app apposta mentre si guarda, in modi diversi, e si legge che cosa scrive al pannello finto quando si
# riapre. Le chiusure volute (Home, comando del pannello, «Esci») non devono scrivere niente. In fondo: la finestra del permesso con il solo «Apri».
exec(open('prova/comuni29.py').read())
SDK=int(sh('getprop ro.build.version.sdk').strip() or 0)
def righe(l0):
    r=[]
    for x in log()[l0:].splitlines():
        if x.startswith('/api/player/errors'):
            try: r+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('action')=='app chiusa']
            except Exception as e: print('   riga non letta',e)
    return r
def pid(): return (sh('pidof '+P).split() or ['0'])[0]
def guarda_(): # apre il canale e lascia passare almeno due segni di vita
    p=trova('Canale Vivo')
    if not p: shot('lista'); return False
    return muove(tocca(p),60)<999 and (time.sleep(45) or True)
def riapri(): # come fa il cliente; Android può averla già riaperta da solo
    time.sleep(6)
    if any('has stopped' in x or 'keeps stopping' in x for x in txt()): tap('Open app again',3) if 'Open app again' in txt() else key('KEYCODE_BACK',2) # l'avviso di Android
    home(); time.sleep(14)
def in_lista():
    if 'Live' not in cur(): home(); time.sleep(3); tap('live',5)
def caso(nome,colpo,atteso,no=()):
    in_lista()
    if not trova('Canale Vivo'): home(); time.sleep(4); tap('live',6)
    ok(guarda_(),nome+': il canale si vede'); l0=len(log()); vecchio=pid(); colpo(); riapri()
    r=fino(lambda:righe(l0),75 if atteso else 40) or []; print('   ',nome,'→',[(i.get('problem'),i.get('err'),i.get('title'),i.get('k')) for i in r])
    if not atteso: ok(not r,nome+': niente da scrivere',r); return
    ok(len(r)==1,nome+': una riga sola',len(r)); i=(r or [{}])[-1]; e=i.get('err','')
    ok(all(a in e or a==i.get('problem') for a in atteso),nome+': il motivo giusto',(atteso,i)); ok(not any(a in e for a in no),nome+': niente di troppo',e)
    ok(i.get('title')=='Canale Vivo' and i.get('k')=='live',nome+': il canale che si guardava',i); ok(len(e)<=120 and '10.0.2.2' not in json.dumps(i),nome+': corto e senza indirizzi',e)
    time.sleep(45); ok(len(righe(l0))==1,nome+': non si ripete',len(righe(l0)))
radice(); pannello(); regole(VIVI); installa('nuova.apk',False); radice(); start(prof(preview='off'))
caso('tolta di colpo dal sistema',lambda:sh('kill -9 '+pid()),('killed','memoria libera','guardava da'),('(crash)','(memoria)'))
caso('caduta la parte video',lambda:sh('kill -11 '+pid()),('crash','(crash)','guardava da') if SDK>=30 else ('killed','guardava da'),('(memoria)',))
if SDK>=26: caso('errore dell\'app',lambda:sh('am crash '+P),('crash','errore interno'),())
def casa(): key('KEYCODE_HOME',6); sh('kill -9 '+pid())
caso('uscita con Home, poi chiusa dal sistema',casa,())
def voluta():
    json.dump([{'id':9001,'c':'reload'}],open('cmd.tmp','w')); os.replace('cmd.tmp','cmd.json'); v=pid(); fino(lambda:pid() not in (v,'0'),60)
    try: os.remove('cmd.json')
    except OSError: pass
caso('riavvio chiesto dal pannello',voluta,())
# --- il permesso
if SDK>=26:
    def senza(m='default'): sh(f'appops set {P} REQUEST_INSTALL_PACKAGES {m}')
    def avvia(): sh(f'am start -n {P}/com.kairos.xc.ActivationActivity'); time.sleep(14)
    def finestra(): t=txt(); return 'Aggiornamenti automatici' in t,[x for x in t if x.lower() in ('apri','dopo','annulla')]
    sh('am force-stop '+P); senza(); avvia(); f=finestra(); shot('permesso'); ok(f==(True,['Apri']),'permesso: c\'è solo «Apri»',f)
    key('KEYCODE_BACK',3); ok(finestra()[0],'permesso: INDIETRO non la chiude',cur())
    tap('Apri',5); w=davanti(); ok('settings' in w.lower(),'permesso: si apre la schermata di Android',w); key('KEYCODE_BACK',5); ok(finestra()[0],'permesso: senza averlo dato si richiede',txt()[:20])
    tap('Apri',5); senza('allow'); key('KEYCODE_BACK',5)
    if P not in davanti(): avvia()
    ok(not finestra()[0] and P in davanti(),'permesso: dato, la finestra non c\'è più',txt()[:20])
    sh('am force-stop '+P); senza(); avvia()
    for k in range(3): ok(finestra()[0],f'permesso: volta {k+1}, si chiede'); tap('Apri',5); key('KEYCODE_BACK',5)
    ok(not finestra()[0] and P in davanti(),'permesso: dopo tre volte si entra lo stesso',txt()[:20]); tap('live',5); ok('Live' in cur(),'permesso: l\'app si usa',cur()); senza('allow')
sh('logcat -b crash -c') # le cadute di prima sono volute
fine('chiude39')
