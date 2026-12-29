# S. VLC (4.1.29). Con il lettore «VLC» scelto dal pannello:
#  1. Home mentre il canale si sta aprendo (il server è collegato ma tace ancora), Home fra una riprova e l'altra (404), Home subito dopo OK
#     (dopo 0,2 - 0,7 - 1,5 secondi): il collegamento si chiude, e per un minuto non parte più niente di nascosto; tornando all'app il canale
#     si riapre, una volta sola;
#  2. internet tolto prima di aprire e rimesso dopo 40 secondi: mai «Canale non disponibile» (la colpa non è del canale), e poi parte da solo.
#     Lo stesso con il lettore normale senza profilo, che aveva lo stesso difetto;
#  3. un film che il lettore normale non apre passa a VLC: per il pannello la visione continua, senza un «non guarda più» in mezzo.
# Controprova con la 4.1.24: senza internet, dopo 12 secondi esce «Canale non disponibile» (e tornando da Home lo schermo resta nero).
exec(open('prova/comuni29.py').read())
NIENTE='non disponibile'
def torna(nome,s0,W,n,l2): # di nuovo nell'app, dal lettore com'era rimasto
    t2=time.time(); r=recenti()
    if not r: nota(False,nome+': il ritorno dalle app recenti non è provato, su questa TV simulata non riporta l\'app davanti',davanti()); icona(); time.sleep(5); return
    ok(W in cur(),f'{nome}: si torna nel lettore',cur()); t=muove(t2,60); ok(t<999,f'{nome}: al ritorno il canale si riapre',(cur(),scritte())); su=[x for x in colleg(l2,n) if x[1]=='+']; ok(len(su)==1 and insieme(l2)<=1,f'{nome}: al ritorno una sola apertura',colleg(l2))
    b=fino(lambda:[e for e in visioni(l2) if e['sid']!=s0],40); ok(b,f'{nome}: il pannello lo rivede in visione, con un sid nuovo',ev29(l2)[-3:]); misura29(nome+', ritorno',**{'in onda dopo':t})
def homemezzo(nome,n,c,rg,quando): # [quando] = funzione che dice che è il momento di premere Home
    regole({**VIVI,n:rg},nome); p=trova(c); l0=len(log()); t0=tocca(p); q=fino(quando(l0),25,0.1); ok(q,f'{nome}: il canale si sta aprendo',log()[l0:][-400:]); s0=sidora(); l1=len(log()); t1=time.time(); sh('input keyevent KEYCODE_HOME')
    g=fino(lambda:saluti(l1,s0),20); ts=round(g[0]['t']-t1,1) if g else None; via=time.time()+0.5; time.sleep(60); a=colleg(l0,n); ch=[x for x in a if x[1]=='-' and x[0]>=t1]; tc=round(ch[-1][0]-t1,1) if ch else None
    ok(ts is not None and ts<=8,f'{nome}: il saluto arriva entro 8 s',ts); aperto=a[-1][3]>0 if a else False; ok(not aperto,f'{nome}: il collegamento è chiuso',a)
    dopo=[round(x-t1,1) for x in tocchi(l0,n) if x>via]; ok(not dopo,f'{nome}: nessun collegamento di nascosto con l\'app chiusa',dopo); m=[e for e in ev29(l1) if g and e['t']>g[0]['t'] and (sta(e) or e['che']=='CHIEDE')]; ok(not m,f'{nome}: dopo il saluto mai «sta guardando»',m)
    misura29(nome,saluto=ts,chiusura=tc if tc is not None else 'nessun collegamento aperto'); regole(VIVI,nome+' poi'); l2=len(log()); torna(nome,s0,'Vlc',n,l2); back(); lista29()
def homesubito(attesa): # Home appena dopo OK, quando VLC sta ancora chiedendo il permesso, leggendo il canale o aprendo il collegamento
    nome=f'VLC, Home {attesa} s dopo OK'; regole(VIVI,nome); p=trova('Canale Vivo'); s0=sidora(); l0=len(log()); t0=time.time(); sh(f'input tap {p[0]} {p[1]}; sleep {attesa}; input keyevent KEYCODE_HOME'); t1=time.time(); g=fino(lambda:saluti(l0,s0),20); time.sleep(40); a=colleg(l0)
    ok(g,f'{nome}: il saluto arriva',ev29(l0)[:5]); ok(not a or a[-1][3]==0,f'{nome}: nessun collegamento resta aperto',a); d=[round(x-t0,1) for x in tocchi(l0,50) if x>t1+1]; ok(not d,f'{nome}: nessun collegamento di nascosto con l\'app chiusa',d); m=[e for e in ev29(l0) if g and e['t']>g[0]['t'] and (sta(e) or e['che']=='CHIEDE')]; ok(not m,f'{nome}: dopo il saluto mai «sta guardando»',m)
    misura29(nome,saluto=round(g[0]['t']-t0,1) if g else None,collegamenti=[(round(x[0]-t0,1),x[1]) for x in a] or 'nessuno'); icona(); lista29()
def lista29():
    time.sleep(2); back()
    if 'Live' not in cur():
        if P not in davanti() or 'Home' not in cur(): icona(); time.sleep(5)
        tap('live',5)
def senzarete(nome,rc,W):
    regole(VIVI,nome); start(rc); p=trova('Canale Vivo'); rete(False); r=fino(lambda:not inrete(),20,1); ok(r,f'{nome}: la rete della TV è spenta',sh('ip -4 addr show')[-300:]); time.sleep(2)
    l0=len(log()); t0=tocca(p); viste=[]
    while time.time()-t0<40:
        t=txt(); viste+=[(round(time.time()-t0,1),q) for q in t if any(b in q.lower() for b in BRUTTI+('non risponde','assente'))]; time.sleep(0.5)
    shot(nome.replace(' ','-').replace(',','')+'-senza-rete'); w=cur(); rete(True); t1=time.time(); r=fino(inrete,60,0.5); tr=round(time.time()-t1,1); ok(r,f'{nome}: la rete è tornata',tr)
    m=Messaggi(); t=muove(t1,75); viste+=[('dopo',q) for q in m.fine()]; dette=list(dict.fromkeys(q for _,q in viste)); print(f'   {nome}: scritte senza rete {viste[:3]} … {dette}; rete tornata dopo {tr} s'); ok(W in w,f'{nome}: senza rete si resta nel lettore',w)
    ok(not [q for q in dette if NIENTE in q.lower()],f'{nome}: mai «Canale non disponibile» per colpa della rete',dette); ok(t<999,f'{nome}: tornata la rete il canale parte da solo',(cur(),scritte())); b=fino(lambda:visioni(l0),40); ok(b,f'{nome}: il pannello lo vede in visione',ev29(l0)[-3:])
    time.sleep(22); er=[x for x in righe29(l0) if x[1]=='non risolto' and ('non disponibile' in x[0]+x[2] or 'non parte' in x[2])]; ok(not er,f'{nome}: nessun errore del canale mandato al pannello',er); misura29(nome,**{'scritte':' / '.join(q.replace('\n',' ') for q in dette) or 'nessuna','rete tornata dopo':tr,'in onda dopo (da quando si riaccende)':t}); lista29()
prepara(); start(prof('vlc',preview='off'))
# --- 1. Home mentre si apre, e fra due riprove
homemezzo('VLC, Home mentre si apre',502,'Canale Tardi',{'ts':'tardi8','hls':'404'},lambda l0:lambda:[x for x in colleg(l0,502) if x[1]=='+' and time.time()-x[0]>1.5])
homemezzo('VLC, Home fra due riprove',503,'Canale Pieno',{'ts':'404','hls':'404'},lambda l0:lambda:len(tocchi(l0,503))>=1 and time.time()-tocchi(l0,503)[-1]>0.7)
for a in (0.2,0.7,1.5): homesubito(a)
# --- 2. internet tolto e rimesso
senzarete('VLC, internet tolto prima di aprire',prof('vlc',preview='off'),'Vlc')
if not CONTRO: senzarete('lettore normale senza profilo, internet tolto prima di aprire',prof('no',preview='off'),'Player')
# --- 3. film dal lettore normale a VLC
if not CONTRO:
    regole(VIVI,'film'); start(prof('mt',preview='off')); back(); home(); tap('film',6); l0=len(log()); ok(tap('Film Strano',5,True),'film: c\'è nella lista',txt()[:20]); l1=len(log()); t0=time.time(); tap('guarda',1,True) or key('KEYCODE_DPAD_CENTER',1)
    v=fino(lambda:'Vlc' in cur(),60,1); tv=round(time.time()-t0,1); ok(v,'film: il lettore normale non lo apre e si passa a VLC',(cur(),scritte(),righe29(l1)[-4:])); t=muove(t0,60); ok(t<999,'film: con VLC si vede',scritte()); time.sleep(65); e=ev29(l1,'BATT'); shot('film-vlc')
    print('   battiti',[(round(x['t']-t0,1),x['state'],x['screen'],x['ch']) for x in e]); dopo=[x for x in e if x['t']>t0+tv+2]; k=[x for x in dopo if x['screen']=='vlc']
    ok(len(k)>=2 and all(sta(x) and x['state']=='movie' for x in dopo),'film: con VLC il pannello continua a vedere «sta guardando»',[(round(x['t']-t0,1),x['state'],x['screen']) for x in dopo]); da=next((x['t'] for x in e if sta(x)),None); ok(da and not [x for x in e if x['t']>da and not sta(x)],'film: nel passaggio nessun «non guarda più»',[(round(x['t']-t0,1),x['state'],x['screen']) for x in e])
    misura29('film dal lettore normale a VLC',**{'VLC dopo':tv,'immagine dopo':t,'battiti «sta guardando» con VLC':len([x for x in k if sta(x)])}); s0=sidora(); l2=len(log()); t2=time.time(); sh('input keyevent KEYCODE_HOME'); g=fino(lambda:saluti(l2,s0),20); c=fino(lambda:(colleg(0,108) or [(0,'','',1)])[-1][3]==0,20); k=[x for x in colleg(l2,108) if x[1]=='-']
    # il film finto è corto: se era già arrivato tutto il collegamento si è chiuso da solo prima di Home, e non c'è niente da misurare
    ok(g and c,'film con VLC, Home: il saluto arriva e nessun collegamento resta aperto',(ev29(l2)[:3],colleg(0,108)[-3:])); misura29('film con VLC, Home',saluto=round(g[0]['t']-t2,1) if g else None,chiusura=round(k[-1][0]-t2,1) if k else 'già chiuso (film scaricato tutto)' if c else None)
chiudi29('vlcrete')
