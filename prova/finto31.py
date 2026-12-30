# Q. L'INDIRIZZO FINTO DELL'OPERATORE (4.1.31; il titolare: «contro i blocchi deve essere ferrea, sfuggire ai blocchi e segnalarmeli subito»).
# L'operatore, quando la TV chiede dov'è il server delle linee, risponde con un indirizzo che non è il suo. Qui l'operatore è finto
# (operatore.mjs) e la TV simulata lo usa davvero, perché le si gira la porta 53. Il server buono sta su 203.0.113.10; l'operatore dice invece:
#  «pagina»  203.0.113.66: c'è una pagina di blocco; «rifiuta» 203.0.113.67: collegamento rifiutato; «tace» 203.0.113.68: non risponde nessuno.
# Per ognuno, con l'app appena installata: la lista si carica, il canale si vede, e al pannello arriva UNA riga «indirizzo finto aggirato», senza
# il nome del server. Poi: indirizzo giusto = nessuna domanda al DNS cifrato e nessuna riga; canale guasto con indirizzo giusto = nessuna riga;
# blocco acceso mentre si guarda; film; VLC; bloccato anche l'indirizzo vero = niente riga «aggirato»; regola «dns.fake» a 0 = spento, e poi di nuovo acceso.
# Controprova con la 4.1.29: con la pagina di blocco la lista non si carica.
exec(open('prova/comuni29.py').read())
NOME='203-0-113-10.sslip.io'; VERO='203.0.113.10'; FINTI={'pagina':'203.0.113.66','rifiuta':'203.0.113.67','tace':'203.0.113.68'}
AGGIRATO='indirizzo finto aggirato'; V29=bool(CONTRO)
# download.example = il sito degli aggiornamenti del pannello finto. Quello vero esiste; qui, se il DNS non lo trovasse, l'app lo cercherebbe anche nel DNS
# cifrato (è la regola di sempre, dalla 4.0.3) e la domanda si conterebbe come fatta per la linea (giro 52668204795, che scrive chi la fa). Non un indirizzo di casa come 10.0.2.2: per l'app
# è «bloccato» anche quello (SmartDns.blocked)
def dns(a): json.dump({NOME:a,'download.example':FINTI['rifiuta']},open('dns.tmp','w')); os.replace('dns.tmp','dns.json')
def ipt(r): return sh('iptables -w '+r+' 2>&1')
def cifrate(): # quanti collegamenti ha chiesto l'app ai tre DNS cifrati da quando è partita la prova
    return sum(int(x) for x in re.findall(r'^\s*(\d+)\s+\d+\s+(?:RETURN|ACCEPT|)\s*tcp.*(?:1\.1\.1\.1|8\.8\.8\.8|9\.9\.9\.9)',sh('iptables -w -nvxL DOH'),re.M))
def strade():
    sh('settings put global private_dns_mode off'); r=''
    for x in ('-t nat -A OUTPUT -p udp --dport 53 -j DNAT --to-destination 10.0.2.2:5359',f'-t nat -A OUTPUT -d {VERO} -p tcp --dport 8808 -j DNAT --to-destination 10.0.2.2:8808',
        f'-t nat -A OUTPUT -d {FINTI["pagina"]} -p tcp --dport 8808 -j DNAT --to-destination 10.0.2.2:8811',f'-I OUTPUT -d {FINTI["rifiuta"]} -p tcp -j REJECT --reject-with tcp-reset',
        f'-I OUTPUT -d {FINTI["tace"]} -j DROP','-I OUTPUT -d 203.0.113.0/24 -p tcp --dport 443 -j REJECT --reject-with tcp-reset','-N DOH','-I OUTPUT -p tcp --dport 443 --syn -j DOH',
        '-A DOH -d 1.1.1.1 -p tcp -j RETURN','-A DOH -d 8.8.8.8 -p tcp -j RETURN','-A DOH -d 9.9.9.9 -p tcp -j RETURN'): r+=ipt(x)
    ok(not r.strip(),'le strade della TV simulata sono pronte',r[:400])
def righef(l0): return [r for r in righe29(l0) if r[0]==AGGIRATO]
def pulita_app(q=None,**k): # come appena installata: niente in memoria, niente sul disco
    json.dump(prof(q,**k),open('rc.json','w')); sh('pm clear '+P); time.sleep(2)
def carica(nome,lim=60): # secondi dal primo sguardo alla lista a quando ci sono i canali
    home(); time.sleep(6); t=[y.upper() for y in txt()]; tap('DOPO',3) if 'DOPO' in t else None; t0=time.time(); tap('live',2)
    r=fino(lambda:any(a[0]=='Canale Vivo' and a[1]=='name' for a in nodes()),lim,1); t=round(time.time()-t0,1); print(f'   {nome}: la lista {"c\'è dopo "+str(t)+" s" if r else "NON si carica in "+str(lim)+" s"}; a schermo {txt()[:12]}'); return t if r else 999
OP=sp.Popen(['node','prova/operatore.mjs'],stdout=open('op.log','w'),stderr=sp.STDOUT,stdin=sp.DEVNULL); import atexit; atexit.register(OP.kill); time.sleep(2); regole(VIVI); radice(); dns(VERO); strade()
TV=sh('ping -c 1 -W 2 '+NOME); ok(VERO in TV,'la TV simulata chiede al DNS finto',TV[:200])
if CONTRO: installa('nuova.apk',False); radice(); pannello(); dns(FINTI['pagina']); pulita_app(preview='off'); t=carica('pagina, app di prima',45); ok(t<999,'pagina: la lista si carica',t); fine('finto31')
installa('nuova.apk',False); radice(); sh('logcat -c'); pannello(); print('   === versione',ver(),'; profilo',Q)
# --- 0. indirizzo giusto: come sempre
c0=cifrate(); l0=len(log()); pulita_app(preview='off'); t=carica('indirizzo giusto'); ok(t<999,'indirizzo giusto: la lista si carica'); GIUSTO=t
guardo('Canale Vivo','indirizzo giusto'); lista(); time.sleep(5); ok(cifrate()==c0,'indirizzo giusto: nessuna domanda al DNS cifrato',(c0,cifrate())); ok(not righef(l0),'indirizzo giusto: nessuna riga al pannello',righef(l0))
# un canale guasto con l'indirizzo giusto non è l'operatore
regole({**VIVI,501:{'ts':'404','hls':'404'}}); p=trova('Canale Secondo'); tocca(p); time.sleep(40); lista(); time.sleep(20); ok(not righef(l0),'canale guasto con l\'indirizzo giusto: nessuna riga «aggirato»',righef(l0)); regole(VIVI)
print('   domande al DNS cifrato dopo un canale guasto:',cifrate()-c0)
# --- 1. i tre modi, da zero
TEMPI={}
for come,ind in FINTI.items():
    dns(ind); l0=len(log()); pulita_app(preview='off'); t=carica(come); ok(t<999,f'{come}: la lista si carica'); 
    p=trova('Canale Vivo'); t0=tocca(p) if p else time.time(); v=muove(t0,60); ok(v<999,f'{come}: il canale si vede',(cur(),scritte())); TEMPI[come]=(t,v); ok(v<=12,f'{come}: il canale si vede entro 12 secondi',v)
    lista(); time.sleep(3); p=trova('Canale Secondo'); t0=tocca(p) if p else time.time(); v2=muove(t0,45); ok(v2<=8,f'{come}: anche il canale dopo, e subito',v2); lista()
    r=fino(lambda:righef(l0),40); ok(len(r or [])>=1 and all(x[1]=='risolto' for x in r),f'{come}: il pannello lo sa',r); ok(len(r or [])<=2,f'{come}: detto una volta, e al massimo la seconda prova',r)
    e='\n'.join(x for x in log()[l0:].splitlines() if x.startswith('/api/player/errors')); ok(NOME not in e and '203.0.113' not in e and '203-0-113' not in e,f'{come}: nelle righe mai il nome o l\'indirizzo del server')
    ok(not scritte(),f'{come}: nessuna scritta di errore a schermo',scritte()); misura29(f'operatore «{come}»',**{'lista dopo':t,'primo canale dopo':v,'canale dopo':v2,'riga':r[0][2] if r else 'nessuna'})
# --- 2. la seconda prova, due minuti dopo: l'operatore insiste
r=fino(lambda:len(righef(l0))>=2,150,2); ok(not r or len(righef(l0))==2,'tace: la seconda prova al massimo una volta',righef(l0)); print('   righe dopo la seconda prova:',righef(l0))
# --- 3. app chiusa e riaperta, e l'anteprima
dns(FINTI['pagina']); json.dump(prof(),open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); t=carica('riaperta'); ok(t<999,'riaperta: la lista si carica'); p=trova('Canale Vivo'); t0=tocca(p); time.sleep(1); z=zona(); v=muove(t0,45,z or ZONA); ok(v<=12,'anteprima: il canale si vede entro 12 secondi',(v,scritte()))
# --- 4. il blocco si accende mentre si guarda: il canale dopo si vede lo stesso
dns(VERO); json.dump(prof(preview='off'),open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); carica('blocco acceso dopo'); guardo('Canale Vivo','prima del blocco'); l0=len(log()); dns(FINTI['pagina']); time.sleep(3); lista(); p=trova('Canale Secondo'); t0=tocca(p); v=muove(t0,45)
ok(v<=12,'blocco acceso mentre si guarda: il canale dopo si vede entro 12 secondi',(v,scritte())); r=fino(lambda:righef(l0),40); ok(r,'blocco acceso mentre si guarda: il pannello lo sa',righe29(l0)[-4:]); lista()
# --- 5. un film e VLC
key('KEYCODE_BACK',3); home(); tap('film',6); l0=len(log())
if tap('Azione Pura',5,True): tap('guarda',6,True) or key('KEYCODE_DPAD_CENTER',6); a=fino(lambda:[x for x in re.findall(r'^APRE (101\S*)',log()[l0:],re.M)],30); ok(a,'film: arriva al server vero',(cur(),txt()[:12]))
back(); json.dump(prof('vlc',preview='off'),open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); carica('VLC'); p=trova('Canale Vivo'); t0=tocca(p); v=muove(t0,60); ok(v<=12,'VLC: il canale si vede entro 12 secondi',(v,cur(),scritte())); print('   VLC: si vede dopo',v,cur()); lista(); p=trova('Canale Secondo'); t0=tocca(p); v=muove(t0,60); ok(v<=12,'VLC: anche il canale dopo',(v,scritte())); lista()
# il blocco si accende con la lista già caricata e VLC trova per primo l'indirizzo finto: se ne accorge da solo, e il pannello lo sa
for come in ('pagina','rifiuta','tace'):
    dns(VERO); pulita_app('vlc',preview='off'); carica(f'VLC, {come}'); c0=cifrate(); l0=len(log()); p=trova('Canale Vivo'); t0=tocca(p); v=muove(t0,60); ok(v<=12,f'VLC, {come}: prima del blocco il canale si vede',v); lista(); ok(cifrate()==c0 and not righef(l0),f'VLC, {come}: prima del blocco nessuna domanda in più',(c0,cifrate(),righef(l0)))
    dns(FINTI[come]); time.sleep(3); p=trova('Canale Secondo'); t0=tocca(p); v=muove(t0,60); ok(v<=20,f'VLC, {come}: blocco acceso, il canale si vede entro 20 secondi',(v,scritte())); r=fino(lambda:righef(l0),40); ok(r,f'VLC, {come}: il pannello lo sa',righe29(l0)[-4:]); misura29(f'VLC, operatore «{come}»',**{'canale dopo':v}); lista()
dns(VERO); json.dump(prof('vlc',preview='off'),open('rc.json','w')); time.sleep(3); p=trova('Canale Vivo'); t0=tocca(p); v=muove(t0,60); ok(v<=12,'VLC: tolto il blocco il canale si vede',(v,scritte())); lista()
# --- 6. bloccato anche l'indirizzo vero: niente da fare, ma non si dice «aggirato», e quando torna si riparte
dns(FINTI['pagina']); ipt(f'-t nat -D OUTPUT -d {VERO} -p tcp --dport 8808 -j DNAT --to-destination 10.0.2.2:8808'); ipt(f'-I OUTPUT -d {VERO} -j DROP'); json.dump(prof(preview='off'),open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); l0=len(log())
carica('bloccati tutti e due',20); p=trova('Canale Vivo',1); tocca(p) if p else None; time.sleep(75); print('   a schermo:',txt()[:12],'; righe:',righe29(l0)[-6:]); ok(not righef(l0),'bloccati tutti e due: mai la riga «aggirato»',righef(l0)); lista(); time.sleep(15); print('   righe dopo:',righe29(l0)[-6:])
ipt(f'-D OUTPUT -d {VERO} -j DROP'); ipt(f'-t nat -A OUTPUT -d {VERO} -p tcp --dport 8808 -j DNAT --to-destination 10.0.2.2:8808'); dns(VERO); time.sleep(3); sh('am force-stop '+P); time.sleep(2); t=carica('sbloccato'); ok(t<999,'sbloccato: la lista torna'); p=trova('Canale Vivo'); t0=tocca(p) if p else 0; v=muove(t0,45); ok(v<=15,'sbloccato: il canale torna',v); lista()
# --- 7. la regola del pannello «dns.fake» a 0: spento (è anche la controprova), e poi di nuovo acceso senza un'app nuova
json.dump({'v':7,'r':{'dns.fake':0}},open('regs.json','w')); dns(VERO); pulita_app(preview='off'); carica('regola spenta, indirizzo giusto'); sh('am force-stop '+P); time.sleep(2); dns(FINTI['pagina']); l0=len(log()); home(); time.sleep(8); tap('live',5); p=trova('Canale Vivo',1); t0=tocca(p) if p else time.time(); v=muove(t0,30)
ok(v==999 and not righef(l0),'regola «dns.fake» a 0: l\'app fa come prima (il canale non si vede)',(v,righef(l0))); json.dump({'v':8,'r':{}},open('regs.json','w')); lista(); sh('am force-stop '+P); time.sleep(2); t=carica('regola riaccesa'); sh('am force-stop '+P); time.sleep(2); t=carica('regola riaccesa, seconda apertura'); p=trova('Canale Vivo'); t0=tocca(p) if p else time.time(); v=muove(t0,45); ok(v<=12,'regola riaccesa: il canale si vede',(v,scritte())); lista()
print('   TEMPI (lista, canale): indirizzo giusto',GIUSTO,';',TEMPI); fine('finto31')
