# D. L'AGGIORNAMENTO OBBLIGATORIO: dalla 4.1.24 di oggi e dalla 4.1.26 in prova, con dentro i dati di un cliente (preferiti, cronologia,
# PIN, un'impostazione, le liste), si passa alla versione nuova. Il blocco lo dà il pannello finto come quello vero: mai mentre si guarda,
# solo nei menu, con «Aggiorna ora» che scarica e installa. Poi tutto dev'essere ancora al suo posto.
exec(open('prova/comuni27.py').read())
import base64
API=int(sh('getprop ro.build.version.sdk') or 0); NUOVA=open('nuova.txt').read().strip(); PIN='4826'
RC={k:v for k,v in {**MT}.items() if k!='p.quality'} # la qualità la sceglie il cliente: è l'impostazione che si controlla dopo
def prefs(): # con le TV simulate vecchie ogni tanto il comando torna vuoto, senza nemmeno un errore: si rilegge
    for _ in range(5):
        p=sh(f'cat /data/data/{P}/shared_prefs/*.xml')
        if '<map' in p: return p
        time.sleep(1)
    return p
def scorri(c,giri=12): # una riga delle Impostazioni
    for _ in range(giri):
        t=nodes()
        if any(a[0]==c for a in t): return t
        sh('input swipe 800 800 800 300 400'); time.sleep(1)
    print('   NON TROVO',c); return []
def valore(c): # il valore scritto accanto alla riga [c]
    t=scorri(c); r=next((a for a in t if a[0]==c),None)
    if r and r[2][3]>850: sh('input swipe 800 700 800 400 600'); time.sleep(1.5); t=nodes(); r=next((a for a in t if a[0]==c),None) # in fondo allo schermo il valore può restare tagliato fuori
    return next((a[0] for a in t if r and a[1]=='value' and a[2][1]<r[2][3] and a[2][3]>r[2][1]),'')
def pin(p,wait=3): typ(p); tap('OK',wait)
def area(): home(); tap('settings',4); scorri('Area riservata'); tap('Area riservata',3)
def codice(): return (re.findall(r'^/api/player/register .*?"code":"([^"]+)"',log(),re.M) or [''])[-1]
def stella(): # la stella del canale scelto (quella grande a destra, non quelle delle righe)
    f=[a for a in nodes() if a[1]=='fav']; b=max(f,key=lambda a:a[2][0])[2] if f else None
    if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(2)
# le impostazioni decise dal pannello (qui il profilo «Come MirkoTeam») si salvano nella cassaforte dell'app: se la cassaforte non si rilegge
# l'app al battito dice «off». Su Android 5.1 succede con la 4.1.24 e la 4.1.26 (Vault.kt: scrive un IV da 16 byte, ne rilegge 12); con la nuova no
def profilo(da=0): return (re.findall(r'"x\.mode":"(\w*)"',log()[da:]) or [''])[-1]
def busta(): d=re.search(r'name="dek">([^<]*)',prefs()); return len(base64.b64decode(d[1])) if d else 0
def segreto(da=0): return re.findall(r'^SEGRETO (\S+)',log()[da:],re.M) # come il pannello finto ha accolto la TV: legata, ok, cambiato, BLOCCATA…
def fuori(da=0): return [x for x in segreto(da) if x.isupper()]
def continua(): home(); tap('film',5); time.sleep(3); t=txt(); return any('Continua a guardare' in x for x in t),t[:12]
BUONO={2:{'ts':'vivo','hls':'ok'}}
def riempi(): # i dati di un cliente vero
    regole(BUONO); start(RC); print('   versione',ver(),cur(),txt()[:10])
    tap('Canale Due',6); stella(); tap('Canale Due',8); w=cur(); s,k=guarda(8); print('   canale',w,s,k); ok('Player' in w and s>=k-1,'versione vecchia: il canale si vede',(w,s,k)); lista()
    home(); tap('film',5); tap('Film Azione',3); tap('Azione Pura (2024)',4); tap('fav',1.5); tap('Guarda',30); print('   film',cur()); back(); home()
    area(); pin('0000'); pin(PIN); pin(PIN,5); ok('Area' in cur(),'versione vecchia: PIN scelto, si entra',cur()); home()
    tap('settings',4); scorri('Qualità video'); tap('Qualità video',2.5); tap('720p',2.5); v=valore('Qualità video'); ok('720p' in v,'versione vecchia: qualità 720p scelta',v); home(); time.sleep(3)
    c,t=continua(); nota(c,'versione vecchia: «Continua a guardare» si vede',t); nota(profilo()=='mt','versione vecchia: le impostazioni del pannello valgono',(profilo(),busta())); home()
    p=prefs(); ok('p1:101' in p and 'p1:2' in p,'versione vecchia: preferiti e cronologia ci sono',p[-500:]); return p,codice()
# [aveva] = la versione di prima «Continua a guardare» lo mostrava? Su Android 5.1 la 4.1.24 e la 4.1.26 no: a ogni avvio buttano la chiave, e quello
# che era stato cifrato nell'avvio prima non lo può riaprire più nessuno. Lì si pretende quello che si può: i dati nuovi si rileggono (in fondo)
def controlli(p0,c0,nome,aveva=True):
    p1=prefs(); open(f'dopo-{API}.xml','w').write(p1); ok(not crash(),f'{nome}: prima apertura senza chiusure',sh('logcat -d -b crash')[:2000]); ok('Activation' not in cur(),f'{nome}: si entra senza chiedere codici e senza blocco',(cur(),txt()[:12]))
    ok(ver()==NUOVA,f'{nome}: la versione è la nuova',ver()); ok(codice()==c0 and c0!='',f'{nome}: stesso codice TV')
    k0=set(re.findall(r'name="([^"]+)"',p0)); k1=set(re.findall(r'name="([^"]+)"',p1)); print('   voci sparite dal disco:',sorted(k0-k1)); print('   voci nuove:',sorted(k1-k0))
    fav=lambda p:sorted(re.findall(r'<set name="(fav_[^"]+)">(.*?)</set>',p,re.S)); a,b=[[(n,sorted(re.findall(r'<string>([^<]*)',v))) for n,v in fav(q)] for q in (p0,p1)]; print('   preferiti',a,b); ok(a==b and len(a)>=2,f'{nome}: i preferiti sono gli stessi, canali e film',(a,b))
    # le liste ci sono anche con il server della linea spento: sono quelle salvate sulla TV
    open('spento.txt','w').write('1'); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(8); t=txt()
    if 'DOPO' in [y.upper() for y in t]: tap('DOPO',3)
    tap('live',5); t=txt(); shot('liste-'+str(API)); ok('Canale Due' in t and 'Canale Uno HD' in t,f'{nome}: la lista dei canali c\'è ancora (server della linea spento)',t[:25])
    f=next((x for x in t if x.lower().startswith('preferiti')),None); ok(bool(f),f'{nome}: la voce Preferiti c\'è',t[:25])
    if f: tap(f,4); t=[a[0] for a in nodes() if a[1]=='name']; ok('Canale Due' in t and 'Canale Uno HD' not in t,f'{nome}: nei Preferiti c\'è il canale scelto',t)
    os.remove('spento.txt'); c,t=continua(); (ok if aveva else nota)(c,f'{nome}: «Continua a guardare» c\'è ancora',t); time.sleep(5); ok(profilo()=='mt',f'{nome}: le impostazioni del pannello valgono (profilo «Come MirkoTeam»)',(profilo(),f'busta della chiave {busta()} byte: 60 = si rilegge, 64 = no'))
    area(); pin('0000'); ok('Area' not in cur(),f'{nome}: il PIN di serie non apre',cur()); home(); area(); pin(PIN,5); t=txt(); ok('Area' in cur() and 'XXX Adulti' in t,f'{nome}: il PIN del cliente apre l\'area',(cur(),t[:12])); home()
    tap('settings',4); v=valore('Qualità video'); shot(f'qualita-{API}'); ok('720p' in v,f'{nome}: la qualità scelta resta 720p',(v,re.findall(r'name="([^"]*quality[^"]*)"[^>]*>([^<]*)',p1))); home()
    lista(); tap('Canale Due',6); a=len(log()); tap('Canale Due',8); s,k=guarda(12); ok('Player' in cur() and s>=k-1,f'{nome}: il canale si vede',(cur(),s,k)); time.sleep(25)
    h=re.findall(r'^/api/player/heartbeat .*?"state":"live".*?"screen":"(\w*)"',log()[a:],re.M); print('   schermata detta al pannello guardando a schermo intero:',h); ok(bool(h) and h[-1] in ('player','playerover','vlc'),f'{nome}: guardando a schermo intero dal riquadro l\'app dice al pannello una schermata che conta come visione',h); lista(); home(); tap('film',5); tap('Film Azione',3); tap('Azione Pura (2024)',4); t=txt(); tap('Riprendi' if 'Riprendi' in t else 'Guarda',12); s,k=guarda(8); ok(s>=k-1,f'{nome}: il film riprende',(s,k,cur())); back(); home(); ok(not crash(),f'{nome}: alla fine nessuna chiusura',sh('logcat -d -b crash')[:2000])
    # i dati cifrati scritti dalla versione nuova si rileggono dopo aver chiuso e riaperto l'app (due volte), e il pannello riconosce ancora la TV
    for g in (1,2):
        time.sleep(3); r0=len(log()); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(20)
        if 'DOPO' in [y.upper() for y in txt()]: tap('DOPO',3)
        for _ in range(20): # il primo battito dopo la riapertura
            if profilo(r0): break
            time.sleep(4)
        c,t=continua(); ok(c,f'{nome}: riaperta l\'app ({g}), «Continua a guardare» c\'è',t); ok('Activation' not in cur() and codice()==c0,f'{nome}: riaperta l\'app ({g}), la TV è ancora collegata',(cur(),t))
        ok(profilo(r0)=='mt',f'{nome}: riaperta l\'app ({g}), le impostazioni del pannello valgono',(profilo(r0),busta())); print('   il pannello ha risposto:',segreto(r0)); ok('ok' in segreto(r0) and not fuori(r0),f'{nome}: riaperta l\'app ({g}), il pannello riconosce il segreto della TV',segreto(r0))
    ok(busta()==60,f'{nome}: la chiave sul disco è nel formato di sempre',busta()); ok('cambiato' in segreto(R0),f'{nome}: il cambio del segreto con il pannello è fatto',segreto(R0)[-12:])
def certificato(): # l'app scarica solo in https da un indirizzo vero: quello finto vale solo dentro questa TV simulata
    h=open('ca.hash').read().strip(); adb('push','ca.crt','/data/local/tmp/ca.crt'); open('hosts.tmp','w').write('127.0.0.1 localhost\n::1 ip6-localhost\n10.0.2.2 download.example\n'); adb('push','hosts.tmp','/data/local/tmp/hosts')
    print('  ',sh(f'''mkdir -p /data/local/tmp/ca; cp /system/etc/security/cacerts/* /data/local/tmp/ca/; mount -t tmpfs tmpfs /system/etc/security/cacerts; cp /data/local/tmp/ca/* /system/etc/security/cacerts/; cp /data/local/tmp/ca.crt /system/etc/security/cacerts/{h}.0; chmod 644 /system/etc/security/cacerts/*; chcon u:object_r:system_file:s0 /system/etc/security/cacerts /system/etc/security/cacerts/*
chmod 644 /data/local/tmp/hosts; chcon u:object_r:system_file:s0 /data/local/tmp/hosts; mount -o bind /data/local/tmp/hosts /system/etc/hosts; cat /system/etc/hosts; ls /system/etc/security/cacerts | wc -l; ping -c 1 download.example 2>&1 | head -2''').strip())
def installatore(limite=240): # preme i tasti di Android finché la versione nuova è arrivata
    t0=time.time(); visti=[]
    while time.time()-t0<limite and ver()!=NUOVA:
        w=cur(); z=nodes(); b=next((a for a in z if a[1] in ('ok_button','continue_button','button1') or a[0].upper() in ('INSTALL','UPDATE','NEXT','CONTINUE','INSTALLA','AGGIORNA')),None)
        if ('nstall' in w or 'ermission' in w or any('install' in a[0].lower() for a in z)) and b and 'xc' not in w.split('.')[0]:
            visti.append((w,b[0])); shot('installatore'); sh(f'input tap {(b[2][0]+b[2][2])//2} {(b[2][1]+b[2][3])//2}')
        time.sleep(3)
    print('   installatore:',visti,'in',round(time.time()-t0),'s; versione',ver()); return ver()==NUOVA
radice(); certificato(); print('   Android',API,'; versione nuova',NUOVA)
sh('settings put global policy_control immersive.preconfirms=*') # niente avviso «Swipe down from the top»: su Android 5 copre tutto e si mangia i tocchi
sh('settings put secure install_non_market_apps 1; settings put global package_verifier_enable 0; settings put global verifier_verify_adb_installs 0')
# 1. dalla 4.1.24, con la schermata dell'aggiornamento obbligatorio
R0=len(log()); installa('v24.apk',False); open('ricollega','w').write('1'); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); sh('logcat -G 8M; logcat -c'); p0,c0=riempi(); print('   codice TV letto',bool(c0))
def guardando(): lista(); tap('Canale Due',6); tap('Canale Due',8); ok('Player' in cur(),'si guarda un canale a schermo intero, aperto dal riquadro',cur()); time.sleep(20)
def blocca(attesa): json.dump({'v':NUOVA,'attesa':attesa,'t':int(time.time())},open('lock.tmp','w')); os.replace('lock.tmp','lock.json')
def battiti(r0): return re.findall(r'^BLOCCO (\S+) (\S+) (.*)',log()[r0:],re.M)
# 1a. chi guarda a schermo intero deve restare lì: il pannello conta come visione anche «playerover», lo schermo intero aperto dal riquadro
guardando(); r0=len(log()); blocca(1); s=k=0; w=set()
for _ in range(10): a,b=guarda(7); s+=a; k+=b; w.add(cur() or 'Player')
b=battiti(r0); print('   mentre si guarda (circa 90 s): in movimento',s,'su',k,w,b); shot('guarda-col-blocco')
ok(all('Player' in x for x in w),'il blocco non arriva mentre si guarda',w); ok(s>=k*0.9,'mentre si guarda l\'immagine non si ferma',(s,k)); ok(any('heartbeat' in x[0] for x in b),'il pannello ha avuto almeno un battito in quel tempo',b)
if 'Player' in cur(): lista()
home(); t0=time.time(); t=[]
while time.time()-t0<150:
    t=txt()
    if any('Aggiornamento' in x or x in ('Aggiorna ora','Installa ora') for x in t) or 'nstall' in cur(): break
    time.sleep(3)
shot('blocco-nei-menu'); print('   nei menu dopo',round(time.time()-t0),'s:',cur(),t[:14]); ok(any('Aggiorna' in x for x in t) or 'nstall' in cur(),'nei menu arriva la schermata dell\'aggiornamento',(cur(),t[:14]))
# il cliente chiude la schermata di Android senza installare: la schermata dell'obbligo resta, e il suo tasto riapre l'installazione
time.sleep(8)
if 'nstall' in cur(): key('KEYCODE_BACK',4)
home(); time.sleep(3)
# (giro 52393530996, Android 9) su una macchina lenta la schermata di Android si apre dopo questi controlli, quando la prova sta già leggendo
# i testi: il cliente non l'aveva ancora chiusa. Si aspetta che ci sia stata e la si chiude. L'attesa è la stessa di prima: deve restare la
# schermata dell'obbligo con il suo tasto; se l'app riaprisse l'installazione da sola ogni volta, qui resterebbe rossa
fin=time.time()+90
while time.time()<fin:
    if 'nstall' in cur(): key('KEYCODE_BACK',4); continue
    if 'Installa ora' in txt() and 'nstall' not in cur(): break
    time.sleep(2)
t=txt(); shot('obbligo-resta'); print('   schermata dell\'obbligo:',cur(),t[:8]); ok(any(x in ('Aggiorna ora','Installa ora') for x in t),'chiusa l\'installazione resta la schermata dell\'obbligo con il suo tasto',(cur(),t[:10]))
for q in ('Aggiorna ora','Installa ora'):
    if q in t: tap(q,3)
fatto=installatore(); shot('dopo-installazione'); print('   scaricato:',re.findall(r'^SCARICO .*',log(),re.M)[-6:]); ok('/get/xc.apk' in log(),'l\'app ha scaricato la versione nuova da sola',re.findall(r'^SCARICO .*',log(),re.M)); ok(fatto,'«Aggiorna ora» installa la versione nuova',(ver(),cur(),txt()[:14]))
if not fatto: installa('nuova.apk')
if ver()!=NUOVA: ok(False,'la versione nuova non è arrivata: i controlli dopo non valgono',ver()); fine('aggiorna')
for q in ('DONE','Done','FINE'):
    if any(x==q for x in txt()): tap(q,2)
home(); time.sleep(20); shot('nuova-'+str(API)); print('   dopo',cur(),txt()[:14]); print('   blocco dopo l\'aggiornamento',re.findall(r'^BLOCCO .*',log(),re.M)[-3:]); controlli(p0,c0,'dalla 4.1.24')
os.remove('lock.json')
# 2. dalla 4.1.26 in prova (che ha già la memoria dei rimedi), installata sopra
installa('v24.apk',False); open('ricollega','w').write('1'); sh('logcat -c'); R0=len(log()); p0,c0=riempi(); installa('v26.apk'); ok('26' in ver(),'è la 4.1.26',ver())
if '26' not in ver(): fine('aggiorna')
regole({2:{'ts':'rotto27','hls':'ok'}}); start({**RC,'preview':'off'}); p=trova('Canale Due'); t0=tocca(p); t=partenza(t0,60); time.sleep(15); m=memoria(); print('   4.1.26: impara un rimedio',t,m); vale=profilo()=='mt'; (ok if vale else nota)('|' in m,'la 4.1.26 ha un rimedio ricordato (senza il profilo del pannello i rimedi sono spenti)',m); lista(); time.sleep(3); aveva,t=continua(); nota(aveva,'la 4.1.26 mostra «Continua a guardare»',t); p0=prefs()
installa('nuova.apk')
if ver()!=NUOVA: ok(False,'la versione nuova non è arrivata: i controlli dopo non valgono',ver()); fine('aggiorna')
# dalla 4.1.27 la memoria dei rimedi non c'è più (il titolare: «Togli la memoria»): quella della 4.1.26 si cancella da sola al primo avvio, e il
# canale con il TS fermo riparte dal TS e arriva da solo all'HLS. Prima qui si pretendeva che partisse dal rimedio ricordato entro 20 secondi;
# adesso deve rifare la strada (10 secondi del TS, poi l'altro formato): il limite è quello di ritorno2.py per la stessa strada, 45 secondi
a=nap(); start({**RC,'preview':'off'}); m2=memoria(); r2=ricordi()
def dopo26(): # l'apertura e la sua misura: se intanto adb resta appeso si rifà (comuni27.misura)
    p=trova('Canale Due'); a=nap(); t0=tocca(p); t=partenza(t0,60); return t,[(q[0],round(float(q[1])-t0,1)) for q in dalog(a,'2.')]
t,o=misura(dopo26); print('   dopo: memoria',m2,'; parte dopo',t,'s;',o)
ok(not r2,'dalla 4.1.26: i rimedi ricordati sono spariti dal disco al primo avvio',(m,m2,r2)); ok(o[:1]!=[] and o[0][0]=='2.ts','dalla 4.1.26: il canale riparte dal TS, non dall\'HLS ricordato',o)
(ok if vale else nota)(t<=45,'dalla 4.1.26: con il TS fermo il canale arriva da solo all\'HLS e si vede',(t,o)); ok(not brutto(),'dalla 4.1.26: nessun messaggio di errore',brutto()); lista()
regole(BUONO); json.dump(RC,open('rc.json','w')); sh('am force-stop '+P); home(); time.sleep(20); controlli(p0,c0,'dalla 4.1.26',aveva or API>=23)
ok(not fuori(),'in tutta la prova il pannello non ha mai chiuso fuori la TV',segreto())
fine('aggiorna')
