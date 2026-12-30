# R. IL FORNITORE DICE «LINEA GIÀ IN USO» (458) DI CONTINUO, per due minuti, con tutti e due i formati (4.1.29). A schermo intero e in anteprima:
#  - nei primi 38 secondi niente scritte di errore (può essere il collegamento di prima; c'è solo la riga piccola «riprovo da solo» di x.vero), poi «Collegamento rifiutato. La linea può essere già in uso…»;
#  - davanti alla scritta il pannello non vede «sta guardando», e l'app riprova piano, ogni 15 secondi;
#  - e nemmeno per via delle domande: ogni tentativo comincia con «posso guardare?», e il pannello vero al sì segna subito «sta guardando». Appena
#    il fornitore rifiuta l'app deve dire che non guarda niente: si misura per quanto tempo, davanti alla scritta, nel pannello risulta in
#    visione (prima del secondo controllo, a schermo intero, quasi sempre: controprova con l'app di 1cf5e0e, «p1c»);
#  - tolto il 458 il canale riparte da solo, la scritta va via e il pannello lo vede in visione.
# Prima della scritta (i primi 40 secondi) che cosa dice il battito si misura e si stampa: è la parte «sta provando ad aprire».
# Controprova con la 4.1.24, «Come MirkoTeam»: la rotellina non finisce mai e la scritta non esce.
exec(open('prova/comuni29.py').read())
PIENA='Collegamento rifiutato. La linea può essere già in uso su un altro dispositivo: esci da lì e riprova.'
NOTE='Il canale non risponde: riprovo da solo'
def scritta(t=None): return next((q for q in (txt() if t is None else t) if q.startswith(PIENA)),None)
def giro(dove,rc,W):
    regole({**VIVI,503:{'ts':'458','hls':'458'}},dove); start(rc); riq=dove=='anteprima'; z=zona() if riq else ZONA; p=trova('Canale Pieno'); l0=len(log()); t0=tocca(p); tv=None; altre=[]
    while time.time()-t0<75:
        a=time.time()-t0; t=txt(); s=scritta(t); b=time.time()-t0
        if s and tv is None: tv=round(b,1); prima=round(a,1); shot(dove.replace(' ','-')+'-linea-piena'); break
        altre+=[(round(a,1),q) for q in scritte(t) if not q.startswith(PIENA)]
        time.sleep(0.5)
    # con «x.vero», dal secondo tentativo, l'app mostra da sempre una riga piccola che non chiede niente (Vero.NOTE): non è la scritta di chi si
    # arrende. Si misura a parte; tutto il resto (Canale non disponibile, Collegamento rifiutato di prima, Riprovo tra poco…) è un errore
    piccola=[a for a,q in altre if q==NOTE]; altre=[x for x in altre if x[1]!=NOTE]
    ok(tv is not None,f'{dove}: esce la scritta giusta',(txt()[:12],righe29(l0)[-6:])); ok(not altre,f'{dove}: prima nessun\'altra scritta di errore',altre[:4])
    # quando è uscita davvero lo dice la riga per il pannello non si sa: si usa l'ultima richiesta al fornitore prima della lettura
    r=tocchi(l0,503); usc=max([x for x in r if x-t0<=(tv or 75)] or [t0])-t0
    # con un profilo, a schermo intero, si aspettano i 40 secondi. Senza profilo, e nel riquadro, l'app si arrende prima per conto suo (12 secondi
    # senza immagine): se il server ha appena detto «linea occupata» la scritta è già questa ([Occupata.colpa]), al posto di «Canale non disponibile»
    minimo=38 if Q!='no' and not riq else 8
    ok(tv is None or minimo<=usc+0.5 and usc<=66,f'{dove}: la scritta esce al momento giusto, fra {minimo} e 66 secondi (l\'ultimo rifiuto prima della scritta)',(round(usc,1),tv)); tr=time.time()
    time.sleep(max(0,t0+120-time.time())); s=scritta(); ok(s,f'{dove}: dopo due minuti la scritta è ancora lì',txt()[:12]); ok(W in cur(),f'{dove}: si resta dove si era',cur()); fine2=time.time()
    r=tocchi(l0,503); dopo=[x for x in r if x>tr]
    # un tentativo comincia con la domanda al pannello e sono al massimo quattro richieste di fila (le ripetizioni del lettore: subito, dopo mezzo secondo, uno, due); la pausa si
    # conta dall'ultimo rifiuto di un tentativo alla domanda di quello dopo. Domanda e richiesta partono insieme, e il server
    # scrive le richieste al decimo di secondo: per questo i tre decimi. Una richiesta arrivata tardi dentro un tentativo (la TV simulata si è fermata 5 secondi) non è una pausa
    dom=[e['t'] for e in ev29(l0,'CHIEDE') if e['t']>tr]; gruppi=[[x for x in dopo if i-0.3<=x<f-0.3] for i,f in zip(dom,dom[1:]+[1e12])]; passi=[round(f-max(g),1) for g,f in zip(gruppi,dom[1:]) if g]
    ok(dopo and len(gruppi)>=3 and all(gruppi[:-1]) and all(13<=x<=20 for x in passi),f'{dove}: dietro la scritta si riprova piano, ogni 15 secondi',passi); ok(all(len(g)<=4 for g in gruppi) and (not dom or all(x>=dom[0]-0.3 for x in dopo if x>tr+3)),f'{dove}: ogni volta si chiede al pannello, e al fornitore al massimo quattro volte',[len(g) for g in gruppi])
    v=visioni(l0); prima_=[round(e['t']-t0,1) for e in v if e['t']<=tr]; davanti_=[round(e['t']-t0,1) for e in v if e['t']>tr+1]
    print(f'   {dove}: scritta letta dopo {tv} s (ultimo rifiuto a {usc:.1f} s); rifiuti in due minuti {len(r)}, dopo la scritta ogni {passi} s; battiti «sta guardando» prima della scritta {prima_}, dopo {davanti_}; stato dei battiti dopo {[(round(e["t"]-t0,1),e["state"]) for e in ev29(l0,"BATT") if e["t"]>tr]}')
    ok(not davanti_,f'{dove}: davanti alla scritta l\'app non dice mai «sta guardando»',davanti_)
    iv=invista(tr+1,fine2); q=round(100*sum(d for _,d in iv)/(fine2-tr-1)); print(f'   {dove}: davanti alla scritta, nel pannello risulta in visione {q}% del tempo: {iv}')
    # il pannello accetta un battito ogni 15 secondi, e l'app aspetta quel momento per dire «non guarda più» (Pulse.beat): se il tentativo finisce prima, il pannello lo sa 15,3 secondi dopo il
    # battito di prima e non subito (giro 52539953894: battito a 39,6, tentativo da 48,7 a 52,8, saluto a 55,0). Quell'attesa, e solo quella, si aggiunge ai 6 secondi
    bt=[e['t'] for e in ev29(l0,'BATT')]; conc=lambda da:max(6,max([x for x in bt if x<tr+1+da] or [0])+16.3-(tr+1+da))
    ok(all(d<=conc(da) for da,d in iv) and q<=35,f'{dove}: davanti alla scritta nel pannello risulta in visione solo i pochi secondi di ogni tentativo',(q,iv)); b=fino(lambda:[e for e in ev29(l0,'BATT') if e['t']>tr and e['state']=='idle'],1) or [e for e in ev29(l0,'BATT') if e['t']>t0+35 and e['state']=='idle']; ok(b,f'{dove}: il pannello sa che non si guarda più',ev29(l0,'BATT')[-4:])
    # --- la linea si libera
    l1=len(log()); regole(VIVI,dove+' libera'); t1=time.time(); a=fino(lambda:colleg(l1,503),25,0.2); ta=round(a[0][0]-t1,1) if a else None; ok(ta is not None and ta<=18,f'{dove}: tolto il 458 il canale riparte da solo',(ta,colleg(l1))); t=muove(t1,60,z); ok(t<999,f'{dove}: e si vede',(cur(),scritte())); ok(not scritta() and not scritte(),f'{dove}: la scritta è andata via',txt()[:12]); b=fino(lambda:visioni(l1),40); tb=round(b[0]['t']-t1,1) if b else None; ok(b,f'{dove}: il pannello lo vede in visione',ev29(l1)[-3:]); time.sleep(22)
    righe=righe29(l0); print('   righe',dove,righe); ok(insieme(l0)<=1,f'{dove}: mai due collegamenti insieme',colleg(l0))
    if not riq: ok(len([x for x in righe if x[0].startswith('linea già in uso')])==1,f'{dove}: una riga «linea già in uso» al pannello',righe); ok(len([x for x in righe if x[0].startswith('la linea si è liberata')])==1,f'{dove}: una riga «la linea si è liberata»',righe)
    misura29(dove,**{'scritta dopo':tv,'riga piccola «riprovo da solo»':f'da {piccola[0]} a {piccola[-1]}' if piccola else 'mai','«sta guardando» prima della scritta':prima_ or 'mai','«sta guardando» davanti alla scritta':davanti_ or 'mai','in visione nel pannello davanti alla scritta':f'{q}% del tempo, al massimo {max([d for _,d in iv] or [0])} s di fila','tolto il 458, collegamento dopo':ta,'immagine dopo':t,'«sta guardando» dopo':tb}); back(); time.sleep(3)
prepara(); giro('schermo intero',prof(preview='off'),'Player'); giro('anteprima',prof(preview='click'),'Live')
chiudi29('piena')
