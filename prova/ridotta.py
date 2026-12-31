# 4.1.38 «Lista ridotta» (il titolare: «togliendo le cartelle doppie e fare una cartella unica»; «se qualcuno vuole lista full… un pulsante»).
# Elenco finto: SPORT FHD, Sport e Sport HD sono la stessa cartella; SPORT +1 no. Si guarda lo schermo: cartelle, conti, canali, canale su e giù,
# copia nascosta aperta dalla ricerca, copia di riserva quando quella scelta non va, «off» dal pannello, e ritorno. In fondo: un film a cui il
# server risponde due volte con una pagina di errore e poi va.
exec(open('prova/comuni27.py').read())
BUONO={'ts':'vivo','hls':'ok'}; TUTTI=range(611,625)
def tutti(**x): regole({**{i:BUONO for i in TUTTI},**{int(k[1:]):v for k,v in x.items()}})
def cartelle(): # nome → quanti canali, come si leggono a sinistra
    r={}; prima=''
    for a in nodes():
        if a[1]=='name' and a[2][0]<LARGO: prima=a[0]
        elif a[1]=='count' and prima: r[prima]=a[0]; prima=''
    return r
LARGO=10**9
def canaliv(): return [a[0] for a in nodes() if a[1]=='name' and a[2][0]>=LARGO]
def apri(c):
    b=next((a[2] for a in nodes() if a[1]=='name' and a[0]==c and a[2][0]<LARGO),None)
    if not b: print('   NON TROVO la cartella',c,cartelle()); return False
    sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(3); return True
def num(v): return re.sub(r'\D','',str(v))
CFG={**MT,'preview':'off'}
installa('nuova.apk',False); radice(); tutti(); start(CFG); time.sleep(3)
nn=[(a[0],a[1],a[2]) for a in nodes()]; shot('ridotta'); print('   schermo',nn[:60])
LARGO=min([a[2][0] for a in nn if a[1]=='name' and a[0].startswith(('Sport Uno','Cinema Uno'))] or [400])
c=cartelle(); print('   cartelle',c)
sp1=[k for k in c if k.lower().startswith('sport')]
ok(sp1==['Sport','SPORT +1'],'una cartella Sport sola, e «+1» a parte',c)
ok(num(c.get('Sport'))=='4' and num(c.get('CINEMA'))=='2' and num(c.get('EVENTI'))=='4' and num(c.get('SPORT +1'))=='1','i numeri accanto alle cartelle',c)
ok(num(c.get('Tutti i canali'))=='14','«Tutti i canali» resta completo',c)
apri('Sport'); v=canaliv(); shot('sport'); ok(v==['Sport Uno FHD','Sport Due FHD','Sport Tre','Sport Due 4K'],'dentro Sport ogni canale una volta, il 4K a parte',v)
apri('CINEMA'); v=canaliv(); ok(v==['Cinema Uno FHD','Cinema Uno +1 HD'],'dentro CINEMA si vede il FHD, «+1» resta',v)
apri('EVENTI'); v=canaliv(); ok(v==['Evento']*4,'gli eventi con lo stesso nome restano tutti',v)
# si apre e si gira con canale giù e su
apri('Sport'); a=nap(); t0=tocca(trova('Sport Uno FHD')); t=partenza2(t0,30); o=[q[0] for q in dalog(a)]; print('   aperti',o,'in',t); ok(t<20 and o and o[0].startswith('611'),'il canale scelto parte',(t,o))
def gira(k): a=nap(); key(k,7); return [q[0].split('.')[0] for q in dalog(a)]
giri=[]; key('19',7); giri.append(chr(32).join(re.findall(r'^APRE (\d+)',log(),re.M)[-1:]))
for _ in range(4): gira('19'); giri.append(re.findall(r'^APRE (\d+)',log(),re.M)[-1])
print('   canale dopo canale',giri); ok(set(giri)=={'611','612','617','619'} and giri[0]==giri[4] and '616' not in giri and '618' not in giri,'canale su e giù passano solo dai canali che si vedono, uno per volta',giri)
lista(); time.sleep(2); ok('Live' in cur() and 'Sport Tre' in canaliv(),'tornando si è ancora nella cartella Sport',(cur(),canaliv()))
# la copia scelta non va: l'app passa a una copia nascosta
tutti(c611={'ts':'404','hls':'404'}); a=nap(); t0=tocca(trova('Sport Uno FHD')); t=partenza2(t0,60); o=[q[0].split('.')[0] for q in dalog(a)]; print('   aperti',o,'in',t)
ok(t<12 and o and o[-1] in ('618','616') and o.count('611')<=4,'la copia nascosta fa da riserva, subito',(t,o)); time.sleep(6); ok('Player' in cur() and [q[0].split('.')[0] for q in dalog(a)]==o,'e resta lì',(cur(),[q[0] for q in dalog(a)])); shot('riserva'); lista()
a=nap(); t0=tocca(trova('Sport Uno FHD')); t=partenza2(t0,40); o=[q[0].split('.')[0] for q in dalog(a)]; print('   seconda volta',o,'in',t); ok(t<12 and o and o[0] in ('618','616'),'la seconda volta parte subito dalla copia che va',(t,o)); lista()
# nessuna copia va: si riprova con calma, senza bussare di continuo; e quando il server torna a posto il canale parte
tutti(**{k:{'ts':'404','hls':'404'} for k in ('c611','c616','c618')}); a=nap(); t0=tocca(trova('Sport Uno FHD')); time.sleep(40); o=[q[0].split('.')[0] for q in dalog(a)]; print('   tutte rotte',len(o),o[:40],txt()[:6]); ok({'611','616','618'}<=set(o) and 'Player' in cur(),'tutte rotte: le prova tutte',o); tutti(); t=partenza2(time.time(),60); ok(t<60,'e quando il server torna il canale parte',(t,txt()[:8])); lista()
# dal pannello: lista completa, e ritorno
start({**CFG,'x.unisci':'off'}); time.sleep(2); c=cartelle(); shot('completa'); print('   completa',c)
ok([k for k in c if k.lower().startswith('sport') and k!='SPORT +1']==['SPORT FHD','Sport','Sport HD'],'con «off» dal pannello tornano tutte le cartelle',c)
apri('Sport HD'); v=canaliv(); ok(v==['Sport Uno HD','Sport Due 4K'],'e tutti i canali',v)
# l'ultima cartella aperta («Sport HD») adesso è dentro un'altra: si riaccende con l'app aperta, al battito dopo
json.dump(CFG,open('rc.json','w')); k=0
while k<30 and 'Sport HD' in cartelle(): time.sleep(5); k+=1
c=cartelle(); v=canaliv(); shot('di-nuovo'); print('   di nuovo ridotta dopo',k*5,'s',c,v); ok('Sport HD' not in c and 'Sport' in c,'riaccesa dal pannello si restringe da sola',c); ok('Sport Tre' in v,'e la cartella aperta è quella unita',v)
# film: due pagine di errore al posto del film, poi il film
home(); tap('film',6); open('guasto.txt','w').write('2'); a=nap(); tap('Azione Pura (2024)',5); b=next((x for x in txt() if x.startswith(('Guarda','Riprendi','Rivedi'))),'Guarda'); tap(b,1); t=partenza2(time.time(),75); print('   film aperto',[q[0] for q in dalog(a)],'in',t,txt()[:12]); shot('film')
ok(t<75,'film: dopo due errori del server parte da solo',(t,txt()[:12]))
fine('ridotta')
