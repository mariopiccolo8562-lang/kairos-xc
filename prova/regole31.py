# R. LE REGOLE DAL PANNELLO (4.1.31; il titolare: «che arrivi al cliente senza che faccia nulla per aggiornare»). Il pannello finto manda
# { "v": numero, "r": { … } } nella lettura dello stato e nel battito (regs.json). Si prova: arrivano e valgono (il canale muto si lascia dopo i
# secondi nuovi, visti dal server), restano a app chiusa e riaperta; un numero fuori misura si rifiuta tutto intero; due avvii finiti male =
# si torna da soli a quelle di prima e la versione rifiutata non torna; versione 0 = i numeri dell'app; mentre si guarda non si cambia niente.
exec(open('prova/comuni29.py').read())
def manda(v,r=None): json.dump({'v':v,'r':r or {}},open('regs.tmp','w')); os.replace('regs.tmp','regs.json')
def rg(l0=0): # che cosa dice l'app nell'ultimo battito
    v=None
    for x in log()[l0:].splitlines():
        if x.startswith('/api/player/heartbeat'):
            try: c=json.loads(x.split(' ',1)[1]).get('cfg') or {}
            except Exception: continue
            if '_rg' in c: v=str(c['_rg'])
    return v
def riapri(): sh('am force-stop '+P); time.sleep(2); home(); time.sleep(12); t=[y.upper() for y in txt()]; tap('DOPO',3) if 'DOPO' in t else None; tap('live',5)
def dice(v,nome,lim=210): # due battiti: con il primo la regola arriva, con il secondo l'app dice che la usa
     l0=len(log()); r=fino(lambda:rg(l0)==v,lim,1); ok(r,f'{nome}: nel battito l\'app dice «{v}»',rg(l0))
MUTO={**VIVI,502:{'ts':'muto','hls':'ok'}}
def lascia(l0,n): return [float(t) for t in re.findall(rf'^COLLEGATI \d+ -{n}\.ts (\S+)',log()[l0:],re.M)] # il TS chiuso dall'app
def cambio(nome): # quanti secondi il canale muto resta sul TS, visti dal server. Non dalla lista HLS: la prima è solo la domanda «c'è?», dopo 3 secondi
    regole(MUTO); l0=len(log()); p=trova('Canale Tardi'); tocca(p); fino(lambda:lascia(l0,502),40); a,b=chiesti(l0,502),lascia(l0,502); s=round(b[0]-a[0],1) if a and b else None; print(f'   {nome}: dal TS all\'HLS {s} s'); lista(); time.sleep(3); return s
radice(); installa('nuova.apk',False); radice(); sh('logcat -c'); pannello(); regole(VIVI); print('   === versione',ver(),'; profilo',Q)
start(prof(preview='off')); dice('0','senza regole'); base=cambio('numeri dell\'app'); ok(base and 4.5<=base<=8,'senza regole: come nella 4.1.29, circa 5 secondi',base)
# 1. arrivano con il battito, a app aperta e senza che nessuno tocchi niente
manda(3,{'nero.go':7500,'nero.doubt':9000,'nero.slow':12000}); dice('3','regole nuove con il battito'); s=cambio('7 secondi e mezzo'); ok(s and base+1.5<=s<=base+4.5,'regole nuove: il canale muto si lascia due secondi e mezzo dopo',(base,s))
riapri(); dice('3','app chiusa e riaperta'); s=cambio('7 secondi e mezzo, riaperta'); ok(s and base+1.5<=s<=base+4.5,'app riaperta: valgono ancora',(base,s))
# 2. fuori misura: niente di niente
manda(4,{'nero.go':4000,'cap.other':999999}); dice('3|4:non valida','un numero fuori misura'); s=cambio('dopo quelle non valide'); ok(s and base+1.5<=s<=base+4.5,'fuori misura: restano quelle di prima, tutte',(base,s))
# 3. mentre si guarda non cambia niente; appena si esce sì
guardo('Canale Vivo','durante la visione'); manda(5,{'nero.go':6000}); l0=len(log()); time.sleep(50); ok((rg(l0) or '').startswith('3'),'mentre si guarda: restano da parte',rg(l0)); ok(simuove(),'mentre si guarda: il canale continua',scritte()); lista(); dice('5|4:non valida','usciti dal canale',210)
# 4. due avvii finiti male: si torna indietro da soli, e la 5 non torna più
for k in range(2): sh('am force-stop '+P); time.sleep(1); sh(f'appops get {P} REQUEST_INSTALL_PACKAGES | grep -q allow || appops set {P} REQUEST_INSTALL_PACKAGES allow; am start -n {P}/com.kairos.xc.ActivationActivity'); time.sleep(2.5); sh(f'kill -9 $(pidof {P})'); time.sleep(1)
riapri(); l0=len(log()); r=fino(lambda:rg(l0),160,1); ok(rg(l0) and rg(l0).startswith('3|') and '5:avvio' in rg(l0),'due avvii finiti male: si torna alle regole di prima, e lo dice',rg(l0)); s=cambio('dopo il ritorno'); ok(s and base+1.5<=s<=base+4.5,'dopo il ritorno: valgono quelle di prima',(base,s))
time.sleep(30); l0=len(log()); fino(lambda:rg(l0),160,1); ok((rg(l0) or '').startswith('3|'),'la versione rifiutata non torna, anche se il pannello la manda ancora',rg(l0))
# 5. versione 0: i numeri dell'app
manda(0); l0=len(log()); r=fino(lambda:(rg(l0) or '').split('|')[0]=='0',210,1); ok(r,'versione 0: si torna ai numeri dell\'app',rg(l0)); s=cambio('versione 0'); ok(s and abs(s-base)<=1.5,'versione 0: come all\'inizio',(base,s))
os.remove('regs.json'); lista(); guardo('Canale Vivo','alla fine'); lista(); fine('regole31')
