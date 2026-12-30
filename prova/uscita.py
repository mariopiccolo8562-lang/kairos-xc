# P. L'USCITA (4.1.29; il titolare: «se il cliente esce nel pannello vedo sempre che è collegato», «assicurati che se esce veramente esca»).
# Per ogni modo di uscire si misura: i secondi dal tasto al saluto (battito «vis: false»), i secondi dal tasto alla chiusura del collegamento
# con il fornitore finto; poi per tre quarti di minuto niente «sta guardando» e niente «posso guardare?» con lo stesso «sid», e niente
# collegamenti nuovi; al rientro un «sid» nuovo.
#  1. tasto Home mentre guarda; 2. Home e rientro dopo un secondo, con l'icona e con le app recenti; 3. due uscite di fila; 4. standby;
#  5. rete tolta: per 4 secondi (rifiuta subito), per 6 e per 30 secondi (collegata, ma non risponde niente), davvero (Wi-Fi e dati spenti e
#     riaccesi dopo 2 e dopo 40 secondi): il saluto arriva sempre, appena la rete torna. Con l'app di prima del secondo controllo («p1c») dopo 40
#     secondi non arrivava più; 6. Indietro fino a chiudere;
#  7. (lettore normale) Home con l'anteprima nel riquadro; e prima di Indietro, Home mentre il server tace.
# I secondi partono da quando parte il comando: dentro c'è anche il tempo che Android ci mette a premere il tasto (mezzo secondo e più).
# E si guarda anche che cosa risulta nel pannello (righe PRESENZA): dal saluto in poi la TV non deve più comparire in visione.
# Controprova con la 4.1.24: non ha il «sid», e al rientro il pannello non distingue la visione nuova da quella di prima. (Con la rete tolta per 4
# secondi il saluto lì si perde solo a volte: il battito dopo può arrivare lo stesso.)
exec(open('prova/comuni29.py').read())
W='Vlc' if Q=='vlc' else 'Player'
def premi(k): return lambda: sh('input keyevent '+k)
def giudica(nome,s0,l1,t0,n,salutato=8,chiuso=8,fermo=45,uno=True):
    # [s0] = il sid di prima; [n] = canale che si guardava (None = nessuno); [fermo] = secondi di silenzio da controllare
    num=vivo29(n) if n else None; g=fino(lambda:saluti(l1,s0),salutato+15); c=fino(lambda:chiusura(num),chiuso+15) if n else None
    ts=round(g[0]['t']-t0,1) if g else None; tc=round(c-t0,1) if c else None
    time.sleep(max(0,t0+fermo-time.time()))
    ok(ts is not None and ts<=salutato,f'{nome}: il saluto arriva entro {salutato} s',(ts,ev29(l1)[:6]))
    if n: ok(tc is not None and tc<=chiuso,f'{nome}: il collegamento con il fornitore si chiude entro {chiuso} s',(tc,colleg(l1)))
    tg=g[0]['t'] if g else t0
    male=[e for e in ev29(l1) if e['t']>tg and e['sid']==s0 and (sta(e) or e['che']=='CHIEDE')]; ok(not male,f'{nome}: dopo il saluto mai «sta guardando» con lo stesso sid',male); iv=invista(tg+0.2,t0+fermo); ok(g and not iv,f'{nome}: dal saluto in poi nel pannello non risulta più in visione',iv)
    if uno:
        # chi ha avuto la risposta non lo ripete. Senza risposta l'app aspetta 4 secondi, poi altri 2, e lo ripete (Saluto): due saluti a 6 secondi vogliono dire che la risposta non è
        # arrivata (la rete della TV simulata ogni tanto si ferma qualche secondo). Un doppione vero arriverebbe subito, o dopo i 2 secondi soli
        k=saluti(l1,s0); d=[round(b['t']-a['t'],1) for a,b in zip(k,k[1:])]; ok(len(k)>=1 and all(x>=5.7 for x in d) and len(k)<=3,f'{nome}: un saluto solo',k)
        if d: nota(False,f'{nome}: la risposta al saluto non è arrivata alla TV simulata, e l\'app lo ha ripetuto dopo {d} s')
    if n: nuovi=[x for x in colleg(l1) if x[1]=='+']; ok(not nuovi,f'{nome}: nessun collegamento nuovo a cliente uscito',nuovi)
    return ts,tc
def rientro(nome,s0,l2,vecchi=()): # dopo un rientro: il nome è nuovo, e quello vecchio non dice più «sta guardando»
    b=fino(lambda:[e for e in ev29(l2,'BATT') if e['vis'] is not False],25); s=b[0]['sid'] if b else ''
    ok(b and s and s not in (s0,*vecchi),f'{nome}: al rientro un sid nuovo',(s0,s)); male=[e for e in ev29(l2) if e['sid']==s0 and (sta(e) or e['che']=='CHIEDE')]; ok(not male,f'{nome}: al rientro niente «sta guardando» con il sid di prima',male); return s
def lista29(): # l'app è appena tornata (con l'icona riparte dalla Home dell'app): si apre la lista dei canali
    time.sleep(4)
    if W in cur(): back()
    if 'Live' not in cur(): tap('live',5)
prepara(); start(prof(preview='off'))
# --- 1. Home mentre guarda
guardo('Canale Vivo','Home'); s0=sidora(); l1=len(log()); t0=time.time(); premi('KEYCODE_HOME')(); ts,tc=giudica('Home',s0,l1,t0,50); misura29('Home mentre guarda',saluto=ts,chiusura=tc)
l2=len(log()); icona(); rientro('Home',s0,l2); lista29()
# --- 2. Home e rientro dopo un secondo
def unsecondo(come):
    nome=f'Home e rientro dopo un secondo ({come})'; guardo('Canale Vivo',nome); s0=sidora(); num=vivo29(50); l1=len(log()); t0=time.time(); sh('input keyevent KEYCODE_HOME; sleep 1'); t1=time.time()
    if come=='icona': icona(); r=True
    else: r=recenti()
    t2=time.time(); time.sleep(3)
    if not r or P not in davanti(): nota(False,nome+': non provata, su questa TV simulata le app recenti non riportano l\'app davanti',davanti()); icona(); lista29(); return
    s=rientro(nome,s0,l1); g=saluti(l1,s0); c=chiusura(num); tc=round(c-t0,1) if c else None
    ok(tc is not None and tc<=8,f'{nome}: il collegamento di prima si chiude entro 8 s',(tc,colleg(l1)))
    # il saluto parte se il cliente è rimasto fuori abbastanza; se è già tornato non parte più, e va bene così: basta il sid nuovo
    print(f'   {nome}: fuori per {t2-t1:.1f} s circa; saluti con il sid di prima {[round(e["t"]-t0,1) for e in g]}; schermata {cur()}')
    if come=='recenti':
        t=muove(t2,45); ok(W in cur(),f'{nome}: si torna nel lettore',cur()); ok(t<999,f'{nome}: il canale riparte da solo',scritte()); b=fino(lambda:[e for e in visioni(l1) if e['sid']==s],30); ok(b,f'{nome}: il pannello lo rivede in visione, con il sid nuovo',ev29(l1)[-4:])
        su=[x for x in colleg(l1,50) if x[1]=='+']; ok(len(su)==1,f'{nome}: una sola apertura al ritorno',colleg(l1))
    ok(insieme(l1)<=1,f'{nome}: mai due collegamenti insieme',colleg(l1)); misura29(nome,saluto=round(g[0]['t']-t0,1) if g else 'non serve (già tornato)',chiusura=tc,**({'di nuovo in onda dopo':t} if come=='recenti' else {}))
    if come=='recenti': back(); time.sleep(3)
    lista29()
unsecondo('icona'); unsecondo('recenti')
# --- 3. due uscite di fila
guardo('Canale Vivo','due uscite'); s0=sidora(); l1=len(log()); t0=time.time(); premi('KEYCODE_HOME')(); g1=fino(lambda:saluti(l1,s0),20); time.sleep(3)
l2=len(log()); icona(); s1=rientro('due uscite, la prima',s0,l2); l3=len(log()); t1=time.time(); premi('KEYCODE_HOME')(); ts,_=giudica('due uscite, la seconda',s1,l3,t1,None)
ok(g1,'due uscite, la prima: il saluto arriva',ev29(l1)[:6]); ok(len(saluti(l1,s0))==1 and len(saluti(l1,s1))==1,'due uscite: un saluto per ognuna, ognuno con il suo sid',[(e['sid'],round(e['t']-t0,1)) for e in saluti(l1)])
misura29('due uscite di fila',primo=round(g1[0]['t']-t0,1) if g1 else None,secondo=ts); l4=len(log()); icona(); rientro('due uscite, dopo',s1,l4,(s0,)); lista29()
# --- 4. standby della chiavetta
guardo('Canale Vivo','standby'); s0=sidora(); l1=len(log()); t0=time.time(); premi('KEYCODE_SLEEP')(); ts,tc=giudica('standby',s0,l1,t0,50,15,15); misura29('standby',saluto=ts,chiusura=tc)
l2=len(log()); t2=time.time(); sveglia(); time.sleep(2); print('   risveglio',cur()); s=rientro('standby',s0,l2)
if W in cur(): # al risveglio c'è ancora il lettore: il canale deve ripartire da solo, una volta sola
    t=muove(t2,45); ok(t<999,'standby: al risveglio il canale riparte da solo',scritte()); 
    # una sola apertura. Se il server tace per 8 secondi l'app riapre, ed è giusto: succede quando, accendendosi, la TV simulata cerca le reti Wi-Fi. Si accetta solo se lo dice Android, e
    # solo se fra le due aperture ci sono quegli 8 secondi: due aperture ravvicinate restano un errore
    o=[x[0] for x in colleg(l2,50) if x[1]=='+']; d=[round(b-a,1) for a,b in zip(o,o[1:])]; w=ricerca_wifi(o[0],o[-1]) if d else []
    ok(o and insieme(l2)<=1 and (not d or len(d)==1 and d[0]>=7.9 and w),'standby: al risveglio una sola apertura',(colleg(l2),w))
    if d: nota(False,f'standby, risveglio: la TV simulata cercava le reti Wi-Fi (finito dopo {w} s) e il server taceva: l\'app ha riaperto dopo {d} s')
    b=fino(lambda:[e for e in visioni(l2) if e['sid']==s],30); ok(b,'standby: al risveglio il pannello lo rivede in visione, con il sid nuovo',ev29(l2)[-3:]); misura29('standby, risveglio',**{'di nuovo in onda dopo':t})
back(); lista29()
# --- 5. uscita con la rete tolta. La rete si toglie un attimo prima di Home e si ridà dalla TV stessa, così i secondi sono giusti
def senza(nome,comando,entro):
    guardo('Canale Vivo',nome); s0=sidora(); a=ev29(); q0=max([e['sq'] for e in a if e['sid']==s0] or [0]); num=vivo29(50); l1=len(log()); t0=time.time(); sh(comando); t1=time.time()
    g=fino(lambda:saluti(l1,s0),entro+10-(t1-t0)); ts=round(g[0]['t']-t0,1) if g else None
    print(f'   {nome}: comando finito dopo {t1-t0:.1f} s; saluti arrivati {[(round(e["t"]-t0,1),e["sq"]) for e in saluti(l1,s0)]}; ultimo «sq» prima {q0}; collegamenti {[(round(x[0]-t0,1),x[1]+x[2]) for x in colleg(l1)]}')
    tent=g[0]['sq']-q0 if g else None
    ok(ts is not None and ts<=entro,f'{nome}: il saluto arriva lo stesso, entro {entro} s',(ts,ev29(l1)[:5]))
    time.sleep(35); k=saluti(l1,s0); ok(len(k)<=1 or all(b['t']-a['t']>=1.7 for a,b in zip(k,k[1:])) and len(k)<=2,f'{nome}: arrivato, non si ripete',[(round(e['t']-t0,1),e['sq']) for e in k]); iv=invista(g[0]['t']+0.2,time.time()) if g else ['mai salutato']; ok(not iv,f'{nome}: dal saluto in poi nel pannello non risulta più in visione',iv); male=[e for e in ev29(l1) if e['sid']==s0 and e['t']>(g[0]['t'] if g else t0) and (sta(e) or e['che']=='CHIEDE')]; ok(not male,f'{nome}: dopo mai «sta guardando» con lo stesso sid',male)
    # la rete torna mentre l'app sta provando: se la richiesta arriva ma la risposta no, l'app la ripete dopo 2 secondi (Saluto). Al massimo una volta in più
    c=chiusura(num); misura29(nome,saluto=ts if ts is not None else 'MAI',chiusura=round(c-t0,1) if c else 'non vista (la rete mancava)',**{'numeri «sq» usati per il saluto':tent}); fino(inrete,60,2); l2=len(log()); icona(); rientro(nome,s0,l2); lista29()
IPT='iptables -{} OUTPUT -d 10.0.2.2 -j {}'
def taglio(come,s): return IPT.format('I',come)+'; input keyevent KEYCODE_HOME; sleep '+str(s)+'; '+IPT.format('D',come)
senza('rete tolta per 4 secondi',taglio('REJECT',4),14)
senza('rete muta per 6 secondi',taglio('DROP',6),24)
if not V24:
    senza('rete muta per 30 secondi',taglio('DROP',30),50)
    sh('svc wifi disable'); r=fino(inrete,30,2); print('   solo dati, in rete:',r); ok(r,'la TV simulata va in rete anche con i soli dati (serve alle due prove qui sotto)')
    senza('rete spenta davvero e riaccesa dopo 2 secondi','svc data disable; input keyevent KEYCODE_HOME; sleep 2; svc data enable',25)
    senza('rete spenta davvero per 40 secondi','svc data disable; input keyevent KEYCODE_HOME; sleep 40; svc data enable',65)
    sh('svc wifi enable'); time.sleep(8)
# --- 5 bis. si esce mentre il server tace: il lettore è in ascolto, e prima il collegamento restava aperto fino a 8 secondi
if not V24:
    guardo('Canale Vivo','Home con il server muto'); s0=sidora(); open('tace-50','w').close(); time.sleep(5); l1=len(log()); t0=time.time(); premi('KEYCODE_HOME')(); ts,tc=giudica('Home con il server muto',s0,l1,t0,50,chiuso=5); os.remove('tace-50'); misura29('Home con il server muto da 5 secondi',saluto=ts,chiusura=tc); l2=len(log()); icona(); rientro('Home con il server muto',s0,l2); lista29()
# --- 6. Indietro fino a chiudere: dal lettore alla lista, alla Home dell'app, «Vuoi uscire?», «Esci»
guardo('Canale Vivo','Indietro'); s0=sidora(); num=vivo29(50); l1=len(log()); t0=time.time(); sh('input keyevent KEYCODE_BACK'); c=fino(lambda:chiusura(num),20); tc=round(c-t0,1) if c else None
ok(tc is not None and tc<=8,'Indietro: uscendo dal lettore il collegamento si chiude entro 8 s',(tc,colleg(l1))); b=fino(lambda:[e for e in ev29(l1,'BATT') if e['state']=='idle' and e['vis'] is not False],25); ti=round(b[0]['t']-t0,1) if b else None
ok(b,'Indietro: tornato alla lista il pannello lo sa (non guarda più, ma l\'app è aperta)',ev29(l1)); time.sleep(1); esci=None
for _ in range(5):
    key('KEYCODE_BACK',2.5); esci=next((a[2] for a in nodes() if a[0].lower()=='esci'),None)
    if esci or P not in davanti(): break
ok(esci,'Indietro: esce la domanda «Vuoi uscire?»',txt()[:10]); shot('vuoi-uscire')
if esci: l3=len(log()); t3=time.time(); sh(f'input tap {(esci[0]+esci[2])//2} {(esci[1]+esci[3])//2}'); ts,_=giudica('Indietro fino a chiudere',s0,l3,t3,None); ok(P not in davanti(),'Indietro fino a chiudere: l\'app non è più davanti',davanti()); misura29('Indietro fino a chiudere',**{'chiusura (dal primo Indietro)':tc,'«non guarda più» nella lista':ti,'saluto (da «Esci»)':ts})
l2=len(log()); icona(); rientro('Indietro fino a chiudere',s0,l2); time.sleep(4)
# --- 7. Home con l'anteprima nel riquadro
if Q!='vlc':
    start(prof(preview='click')); Z=zona(); guardo('Canale Vivo','anteprima',Z); ok('Live' in cur(),'anteprima: siamo nella lista',cur()); s0=sidora(); l1=len(log()); t0=time.time(); premi('KEYCODE_HOME')(); ts,tc=giudica('anteprima, Home',s0,l1,t0,50); misura29('Home con l\'anteprima',saluto=ts,chiusura=tc); l2=len(log()); icona(); rientro('anteprima, Home',s0,l2)
chiudi29('uscita')
