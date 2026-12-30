# Q. UNA SOLA CONNESSIONE (4.1.29; il titolare: «se apre su altro dispositivo gli dica ammessa una sola connessione, esci dall'altro
# dispositivo»). Il pannello finto risponde come quello vero che il posto è occupato. In anteprima, a schermo intero e con VLC:
#  - esce la scritta del pannello parola per parola, e resta;
#  - al fornitore non si chiede niente, e il pannello non vede mai «sta guardando». L'unica eccezione è scritta nell'app dalla 4.1.24: il primo
#    canale parte MENTRE si chiede il permesso (per non far aspettare chi è in regola), e si chiude appena arriva il «no». Qui si misura
#    quanto dura quel collegamento, e che dal «no» in poi non ce ne siano altri, nemmeno cambiando canale;
#  - l'app richiede da sola ogni 15 secondi, e subito con OK; liberato il posto il canale parte da solo entro circa 15 secondi.
# Controprova con la 4.1.24: nel riquadro la scritta sparisce, e l'app non richiede da sola.
exec(open('prova/comuni29.py').read())
AUTO='(Riprovo da solo · OK per riprovare subito)'
def scritta(): # la scritta a schermo, intera
    return next((q.replace('&#10;','\n') for q in txt() if LIMITE in q),None) # nella fotografia della schermata l'a capo è scritto «&#10;»
def silenzio(nome,l0,n,da,a): # fra [da] e [a] nessuna richiesta al fornitore per nessun canale
    r=[(k,round(t-da,1)) for k in N.values() for t in tocchi(l0,k) if da<t<=a]; ok(not r,f'{nome}: nessuna richiesta al fornitore',r)
def giro(dove,rc,W):
    pannello(); start(rc); riq=dove=='anteprima'; z=zona() if riq else ZONA; q=trova('Canale Secondo'); p=trova('Canale Vivo')
    # --- il primo «no»
    pannello(no=LIMITE); l0=len(log()); t0=tocca(p); s=fino(scritta,25,0.2); tv=round(time.time()-t0,1); no=chiede(l0); tno=no[0]['t'] if no else t0; shot(dove.replace(' ','-')+'-posto-occupato')
    ok(s,f'{dove}: esce la scritta del pannello',txt()[:12]); righe=(s or '').split('\n'); ok(righe[0]==LIMITE,f'{dove}: la scritta è quella del pannello, parola per parola',s); ok(righe[1:]==[AUTO],f'{dove}: sotto dice che riprova da solo e che cosa fa OK',righe[1:]); ok(W in cur(),f'{dove}: si resta dove si era',cur())
    # --- 50 secondi davanti alla scritta
    time.sleep(max(0,t0+52-time.time())); s2=scritta(); ok(s2,f'{dove}: la scritta resta dopo 50 secondi',txt()[:12]); ora=time.time(); c=chiede(l0); passi=[round(b['t']-a['t'],1) for a,b in zip(c,c[1:])]
    ok(len(c)>=3 and all(14<=x<=19 for x in passi),f'{dove}: l\'app richiede il posto da sola ogni 15 secondi',passi); primi=colleg(l0,50); dura=round(primi[1][0]-primi[0][0],1) if len(primi)>1 else 0
    ok(len([x for x in primi if x[1]=='+'])<=1 and (not primi or primi[-1][1]=='-' and dura<=3),f'{dove}: il canale partito mentre si chiedeva è uno solo e si chiude subito',primi); silenzio(f'{dove}, davanti alla scritta',l0,50,tno+1,ora); prima=[round(t-t0,1) for k in N.values() for t in tocchi(l0,k) if t<=tno+1]; ok(len(prima)<=1,f'{dove}: durante la prima domanda al massimo una richiesta al fornitore',prima)
    print(f'   {dove}: scritta letta dopo {tv} s dal tocco; richieste al pannello ogni {passi} s; collegamento con il fornitore {"durato "+str(dura)+" s" if primi else "mai aperto"}')
    # --- OK richiede subito
    l1=len(log()); t1=time.time(); tocca(p) if riq else sh('input keyevent KEYCODE_DPAD_CENTER'); a=fino(lambda:chiede(l1),6,0.1); tok=round(a[0]['t']-t1,1) if a else None; ok(tok is not None and tok<=3,f'{dove}: con OK il posto si richiede subito',tok); time.sleep(3); ok(scritta(),f'{dove}: dopo OK, ancora occupato, la scritta è di nuovo quella',txt()[:12]); silenzio(f'{dove}, OK davanti alla scritta',l1,50,t1,time.time())
    # --- un altro canale: dopo un «no» si aspetta la risposta prima di aprire
    l2=len(log()); t2=time.time(); tocca(q) if riq else sh('input keyevent KEYCODE_DPAD_UP'); a=fino(lambda:chiede(l2),10,0.2); s3=fino(scritta,15); ok(a and a[0]['ch']=='Canale Secondo',f'{dove}, canale cambiato: il permesso si chiede per quello nuovo',a); ok(s3 and s3.startswith(LIMITE),f'{dove}, canale cambiato: la stessa scritta',txt()[:12]); time.sleep(20); silenzio(f'{dove}, canale cambiato',l2,501,t2,time.time())
    v=visioni(l0); iv=invista(t0,time.time()); ok(not v and not iv,f'{dove}: il pannello non vede mai «sta guardando»',(v[:3],iv))
    # --- il posto si libera
    l3=len(log()); pannello(); t3=time.time(); a=fino(lambda:tocchi(l3,501),25,0.2); ta=round(a[0]-t3,1) if a else None; ok(ta is not None and ta<=17,f'{dove}: liberato il posto il canale parte da solo entro circa 15 secondi',ta); t=muove(t3,45,z); ok(t<999,f'{dove}: e si vede',(cur(),scritte())); b=fino(lambda:visioni(l3),40); ok(b,f'{dove}: adesso il pannello lo vede in visione',ev29(l3)[-3:]); ok(not scritta(),f'{dove}: la scritta è andata via',txt()[:12]); ok(insieme(l0)<=1,f'{dove}: mai due collegamenti insieme',colleg(l0)); ok(not any('non risolto' in x[1] for x in righe29(l0)),f'{dove}: nessun errore del canale mandato al pannello',righe29(l0))
    misura29(dove,**{'scritta letta dopo':tv,'collegamento durante la prima domanda':f'{dura} s' if primi else 'nessuno','OK richiede dopo':tok,'liberato il posto, richiesta al fornitore dopo':ta,'immagine dopo':t}); back(); time.sleep(3)
prepara()
giro('anteprima',prof('mt',preview='click'),'Live'); giro('schermo intero',prof('mt',preview='off'),'Player'); giro('VLC',prof('vlc',preview='off'),'Vlc')
chiudi29('posto')
