# N. «L'APP LO DICE», PASSO 5 (28 dicembre notte, codice di 4b3cf95): quando si scrive «oggi qui l'HLS dell'app non ce l'ha fatta», quali
# rifiuti del server sono un «no» sicuro, e come si contano i blocchi dove l'app sa già che il suo HLS oggi non mostra niente.
# Gli attrezzi sono quelli di segnale4.py (stesso TS «mossofermo»: tre secondi di video che va, poi immagine ferma con l'audio). Cambia la
# scorta del lettore: qui è quella VERA dei profili («Come MirkoTeam» 2,5 secondi, «Come MaxPlayer» 1,5), non gli 8 secondi del banco. Così
# i tempi dell'app sono quelli scritti nelle regole: 4 e 7 secondi dal cambio, e l'HLS messo dopo pochi secondi lasciato dopo 10.
#  f. «Cinque rifiuta» (HLS 401: un rifiuto 4xx che non vuol dire «occupato»): l'appunto è «deny-hls», e le visite corte dopo sono blocchi
#     visti, senza coda. Con il codice di 9d071f2 era «busy-hls», e le visite «a metà».
#  m. gli appunti degli altri rifiuti: 400 e 451 «no» sicuro; 403 (può voler dire «linea occupata») e 502 (errore del server) no.
#  g. «Cinque tace»: alla domanda il server tace (tempo scaduto dopo 8 secondi): l'appunto è «busy-hls». Alla visita dopo l'HLS è buono: il
#     blocco si tiene da parte, la scala passa all'HLS e lo cura: «curato dall'app». (Lo stesso con un errore 500 è in segnale4.py, punto b.)
#  h. «Cinque piano» (l'HLS dice di esserci e non manda niente finché non lo dice la prova): il cliente resta 9 secondi con l'HLS messo
#     dall'app. L'appunto è «slow-hls», il blocco è un blocco visto. Le due visite corte dopo: blocchi visti, senza coda. Poi l'HLS torna
#     buono: nella visita lunga la scala lo mette e il canale si vede, ma quel blocco è ancora un blocco visto (l'app sapeva che lì oggi
#     non andava); dopo 10 secondi buoni l'appunto è tolto, e nella visita dopo il cambio a 4 secondi cura: «curato dall'app».
#     Con il codice di 9d071f2 le due visite corte erano «a metà» e la visita lunga «curata».
#  i. «Cinque lascia» (lo stesso HLS): il cliente se ne va 5-7 secondi dopo il cambio, quando l'app non lo sa ancora. Niente «slow-hls»: è
#     «busy-hls». La visita corta dopo è «a metà», e quando l'HLS è buono la scala cura: «curato dall'app», nessun blocco visto. Con il
#     codice di 9d071f2 l'appunto era «slow-hls».
#  l. «Cinque tardi»: l'HLS messo dall'app parte 8-10 secondi dopo il cambio, quando «slow-hls» è già scritto. Il blocco in corso è «curato
#     dall'app» lo stesso: l'appunto che scrive il tentativo in corso non fa contare il suo blocco. L'appunto resta, e la visita corta dopo
#     è un blocco visto (è il prezzo dichiarato nel protocollo, punto 28).
# I secondi fra il cambio e quando il cliente va via si leggono dalle righe dell'app (il loro «t» è l'orologio della TV): se il tasto è
# arrivato fuori tempo la scena non vale, e si rifà una volta sul canale «bis».
# Controprova (gruppo «segnale5 … p9d»): la stessa scena con l'app di 9d071f2. Riesce solo se la prova trova TUTTE le differenze attese.
# Che cosa NON prova: la «terza volta di fila», l'appunto che scade dopo 24 ore, un'apertura dall'anteprima, VLC, film, una TV vera.
src4=open('prova/segnale4.py').read(); exec(src4[:src4.index('# ---------------------------------------------------------------- la scena\n')])
BUONI=(50,302,304,306,308,310,312,314,316,318,324) # l'elenco, nell'ordine dei tasti, è in finto.mjs
R={**{k:{'ts':'vivo','hls':'ok'} for k in BUONI},301:{**F,'hls':'401'},303:{**F,'hls':'401'},**{k:{**F,'hls':['muto','vuoto']} for k in (305,307)},
   **{k:{**F,'hls':'tieni'} for k in (309,311,313,315,317,319)},320:{**F,'hls':'400'},321:{**F,'hls':'451'},322:{**F,'hls':'403'},323:{**F,'hls':'502'}}
regole(R)
RC={**O['mxp' if Q=='mxp' else 'mt'],'x.vero':'on','preview':'off'}; ok(RC.get('p.buffer')=='balanced','la scorta è quella vera del profilo (p.buffer «balanced»)',RC.get('p.buffer'))
SCRIVE,RESTA=4.0,7.0 # secondi dal cambio: il primo appunto («non si sa») e quello che resta («oggi qui non ce l'ha fatta»); i controlli sono uno al secondo
VISTI='le visite corte dopo sono blocchi visti (nessuna riga con la coda «cliente andato via»)'
ATTESE={'9d071f2':[('f.','l\'appunto è «deny-hls»'),('f.','sono blocchi visti (nessuna riga con la coda'),('m.','(HTTP 400)'),('m.','(HTTP 451)'),('h.',VISTI),('h.','nella visita lunga'),('i.','non è «slow-hls»'),('l.','la visita corta dopo è un blocco visto')]}
def t_cambio(rg,testa='immagine ferma da 4 s'): # quando l'app è passata all'HLS, sul suo orologio (riga «altro formato (HLS)», applicato)
    return [i['t']/1000 for i in rg if i.get('t') and i.get('outcome')=='applicato' and (i.get('action') or '').startswith('altro formato (HLS)') and (i.get('err') or '').startswith(testa)]
def t_blocchi(rg): return [(i['t']/1000,i.get('outcome'),i.get('err') or '',i.get('dur') or 0,i.get('action')) for i in rg if i.get('t') and i.get('problem')=='block' and i.get('action')!='avvio']
def dal_cambio(rg): # secondi, sull'orologio dell'app, fra il primo passaggio all'HLS e la fine del primo blocco finito dopo
    c=t_cambio(rg)
    if not c: return None
    b=[x for x in t_blocchi(rg) if x[0]>=c[0]-0.2]; return round(b[0][0]-c[0],1) if b else None
def ricomincia(num): open(f'via-{num}','w').write('1') # da adesso l'HLS «tieni» di questo canale manda tutto
def prima_visita(c,num): # tocco, domanda, l'app mette il suo HLS dopo pochi secondi: (l0, t0, domanda, apertura dell'HLS)
    p=trova(c,10)
    if not p: return None,'il canale non è nella lista'
    l0=len(log()); t0=tocca(p); fin=time.time()+30; dom=hls=None
    while time.time()<fin and hls is None: dom,hls=hls_del_lettore(l0,num); time.sleep(0.2)
    if hls is None or dom is None: lista(); return None,f'l\'app non è passata all\'HLS dopo pochi secondi (domanda {dom}, HLS {hls}): {righe27(l0,c)[:3]}'
    return (l0,t0,dom,hls),''
def lascia(c): # il cliente va via con il telecomando: (canale, quando) solo se arriva su un canale buono
    g=vai('20',c); return g if g and g[0] in BUONI else None
def lunga(c,num): # si torna sul canale con l'HLS buono: la scala lo mette dopo i 10 secondi del TS; si resta 14 secondi di immagine
    l2=len(log()); v=vai('19',c)
    if not v or v[0]!=num: return None
    fin=time.time()+35
    while time.time()<fin and not liste(l2,num): time.sleep(0.3)
    li=liste(l2,num); tm=torna(40) if li else None
    if tm is not None: fino(tm+14)
    time.sleep(1); return dict(hls=round(li[0]-v[1],1) if li else None,imm=None if tm is None else round(tm-v[1],1),fine=time.time(),A=appunti().get(str(num)))
def chiude(r,c,num,t0,dopo,secondi=85): # il battito con i numeri dopo l'istante [dopo], e le righe
    l0=r['l0']; r['ult']=aspetta_battito(l0,dopo,secondi); r['bb']=conti(l0); r['reg']=registro(l0); r['righe']=chiudi(l0,(c,)); r['dt']=dal_cambio(r['righe']); stampa(f'«{c}»',r,t0); return r
def parti(r): return {k:r[k] for k in ('bb','righe') if k in r}
def curate(bl): return [x for x in bl if x[2].endswith(CODA_OK)]
def via(bl): return [x for x in bl if x[2].endswith(CODA_VIA)]
# ---------------------------------------------------------------- h. l'HLS dell'app non mostra niente per 7 secondi
def piano(c,num):
    v,perche=prima_visita(c,num)
    if v is None: return no(perche)
    l0,t0,dom,hls=v; fino(hls+7.6); g=lascia(c) # l'HLS si apre circa 1,4 secondi dopo il cambio: si va via circa 9 secondi dopo il cambio
    if not g: lista(); return no('il tasto non ha portato su un canale buono')
    time.sleep(4); r=dict(valida=True,l0=l0,t0=t0,A1=appunti().get(str(num)),vis=[]); print(f'   «{c}» visita 1: domanda {round(dom-t0,1)} s e HLS aperto {round(hls-t0,1)} s dopo il tocco; via {round(g[1]-hls,1)} s dopo l\'HLS; appunto «{r["A1"] or ""}»')
    for k in range(2):
        w=visita_corta(c,num)
        if w is None: lista(); return no(f'visita corta {k+1}: i tasti non hanno portato dove dovevano')
        r['vis'].append(w); time.sleep(4)
    r['A2']=appunti().get(str(num)); ricomincia(num); w=lunga(c,num)
    if w is None: lista(); return no('il tasto non ha riportato sul canale per la visita lunga')
    r['lunga']=w; g=lascia(c)
    if not g: lista(); return no('dopo la visita lunga il tasto non ha portato su un canale buono')
    r['v4']=aspetta_battito(l0,g[1]+0.5,85); l3=len(log()); v=vai('19',c)
    if not v or v[0]!=num: lista(); return no('il tasto non ha riportato sul canale per l\'ultima visita')
    fin=time.time()+30; d5=h5=None
    while time.time()<fin and h5 is None: d5,h5=hls_del_lettore(l3,num); time.sleep(0.2)
    tm=torna(25) if h5 is not None else None; r['ultima']=(None if d5 is None else round(d5-v[1],1),None if h5 is None else round(h5-v[1],1),None if tm is None else round(tm-v[1],1))
    chiude(r,c,num,t0,(tm if tm is not None else time.time())+6)
    print(f'   «{c}»: il cliente è andato via {r["dt"]} s dopo il cambio (orologio dell\'app); visite corte (liste HLS, secondi) {[(w["li"],w["via"]) for w in r["vis"]]}, appunto dopo «{r["A2"] or ""}»; visita lunga: HLS {r["lunga"]["hls"]} s e immagine {r["lunga"]["imm"]} s dopo l\'arrivo, appunto dopo 10 secondi buoni «{r["lunga"]["A"] or ""}», battito dopo {corto(r["v4"])}; ultima visita (domanda, HLS, immagine) {r["ultima"]}')
    if r['ult'] is None or r['v4'] is None: return no('manca un battito con i numeri',**parti(r))
    if r['dt'] is None or not RESTA+1.1<=r['dt']<=11.3 or [1 for i in r['righe'] if LASCIATO in (i.get('err') or '')]: return no(f'il cliente è andato via {r["dt"]} s dopo il cambio, o l\'app aveva già lasciato il suo HLS (serve fra {RESTA+1.1} e 11,3 secondi)',**parti(r))
    if any(w['li'] for w in r['vis']): return no('in una visita corta è già partita la scala',**parti(r))
    if r['lunga']['imm'] is None: return no('nella visita lunga l\'immagine non è tornata',**parti(r))
    if n0(r['ult']['vis'])+n0(r['ult']['own'])+n0(r['ult']['left'])<5: return no('non in tutte le cinque visite c\'è stato un blocco (il TS non ha mostrato due secondi di video prima di fermarsi?)',**parti(r))
    return r
def giudica_piano(c,r):
    u=r['ult']; v4=r['v4']; bl=blocchi(r['righe']); T=t_blocchi(r['righe'])
    OK4(r['A1']=='slow-hls',f'h. «{c}»: {RESTA:.0f} secondi con l\'HLS dell\'app senza immagine: l\'appunto è «slow-hls»',r['A1'])
    OK4(r['A2']=='slow-hls',f'h. «{c}»: dopo le visite corte l\'appunto è ancora «slow-hls»',r['A2'])
    OK4(bool(T) and "HLS dell'app:" not in T[0][2],f'h. «{c}»: il blocco lasciato {r["dt"]} s dopo il cambio è un blocco visto (riga senza coda)',T[:1])
    OK4(not via(bl),f'h. «{c}»: {VISTI}',via(bl))
    OK4(n0(v4['vis'])==4 and n0(v4['own'])==0 and n0(v4['left'])==0,f'h. «{c}»: anche nella visita lunga, dove la scala mette l\'HLS e il canale si vede, il blocco è un blocco visto (stallsVis 4, gli altri due a 0)',corto(v4))
    OK4(not r['lunga']['A'],f'h. «{c}»: dopo 10 secondi buoni con l\'HLS messo dalla scala l\'appunto è tolto',r['lunga']['A'])
    OK4(r['ultima'][0] is not None and r['ultima'][2] is not None,f'h. «{c}»: tolto l\'appunto, alla visita dopo l\'app fa di nuovo la domanda, passa all\'HLS dopo pochi secondi e il canale si vede',r['ultima'])
    OK4(n0(u['own'])==n0(v4['own'])+1 and u['vis']==v4['vis'] and u['left']==v4['left'],f'h. «{c}»: e quel blocco è di nuovo «curato dall\'app» (sale solo stallsOwn)',(corto(v4),corto(u)))
    cu=curate(bl); OK4(bool(cu) and all(FORMA.match(x[2]) for x in cu) and cu[-1][2].startswith('immagine ferma da 4 s'),f'h. «{c}»: la riga dell\'ultimo blocco ha la coda «{CODA_OK}» e la testa del cambio a 4 secondi',bl)
# ---------------------------------------------------------------- i. il cliente va via prima che l'app lo sappia
def presto(c,num):
    v,perche=prima_visita(c,num)
    if v is None: return no(perche)
    l0,t0,dom,hls=v; fino(hls+4.2); g=lascia(c) # circa 6 secondi dopo il cambio (l'HLS si apre 1,4 secondi dopo): il primo appunto (dopo 4-5) c'è, l'altro (dopo 7-8) no
    if not g: lista(); return no('il tasto non ha portato su un canale buono')
    time.sleep(4); r=dict(valida=True,l0=l0,t0=t0,A1=appunti().get(str(num))); print(f'   «{c}» visita 1: domanda {round(dom-t0,1)} s e HLS aperto {round(hls-t0,1)} s dopo il tocco; via {round(g[1]-hls,1)} s dopo l\'HLS; appunto «{r["A1"] or ""}»')
    r['corta']=visita_corta(c,num)
    if r['corta'] is None: lista(); return no('visita corta: i tasti non hanno portato dove dovevano')
    time.sleep(4); r['A2']=appunti().get(str(num)); ricomincia(num); w=lunga(c,num)
    if w is None: lista(); return no('il tasto non ha riportato sul canale per la visita lunga')
    r['lunga']=w; chiude(r,c,num,t0,w['fine'])
    print(f'   «{c}»: il cliente è andato via {r["dt"]} s dopo il cambio (orologio dell\'app); visita corta {(r["corta"]["li"],r["corta"]["via"])}, appunto dopo «{r["A2"] or ""}»; visita lunga: HLS {w["hls"]} s e immagine {w["imm"]} s dopo l\'arrivo, appunto alla fine «{w["A"] or ""}»')
    if r['ult'] is None: return no('manca il battito con i numeri dopo la visita lunga',**parti(r))
    if r['dt'] is None or not SCRIVE+1.1<=r['dt']<=RESTA-0.1: return no(f'il cliente è andato via {r["dt"]} s dopo il cambio (serve fra {SCRIVE+1.1} e {RESTA-0.1} secondi)',**parti(r))
    if r['corta']['li']: return no('nella visita corta è già partita la scala',**parti(r))
    if w['imm'] is None: return no('nella visita lunga l\'immagine non è tornata',**parti(r))
    if n0(r['ult']['vis'])+n0(r['ult']['own'])+n0(r['ult']['left'])<3: return no('non in tutte le tre visite c\'è stato un blocco (il TS non ha mostrato due secondi di video prima di fermarsi?)',**parti(r))
    return r
def giudica_presto(c,r):
    u=r['ult']; bl=blocchi(r['righe']); cu=curate(bl); an=via(bl)
    OK4('slow-hls' not in (r['A1'],r['A2']),f'i. «{c}»: il cliente va via {r["dt"]} s dopo il cambio, l\'app non sa ancora com\'è quell\'HLS: l\'appunto non è «slow-hls»',(r['A1'],r['A2']))
    OK4(r['A1']=='busy-hls' and r['A2']=='busy-hls',f'i. «{c}»: è quello di «non si sa» («busy-hls»), anche dopo la visita corta',(r['A1'],r['A2']))
    OK4(len(an)==2 and all(FORMA.match(x[2]) for x in an),f'i. «{c}»: la prima visita e quella corta lasciano due righe con la coda «{CODA_VIA}»',bl)
    OK4(len(cu)==1 and bool(FORMA.match(cu[0][2])) and cu[0][2].startswith('immagine ferma da 10 s'),f'i. «{c}»: nella visita lunga la scala mette l\'HLS, che è buono: UNA riga con la coda «{CODA_OK}»',bl)
    OK4((n0(u['vis']),n0(u['own']),n0(u['left']))==(0,1,2),f'i. «{c}»: nessun blocco visto, uno «curato dall\'app», due «lasciati a metà» (stallsVis 0, stallsOwn 1, stallsLeft 2)',corto(u))
    OK4(not r['lunga']['A'],f'i. «{c}»: dopo 10 secondi buoni con l\'HLS messo dalla scala l\'appunto è tolto',r['lunga']['A'])
    OK4(not [x for x in r['reg'] if x[0]==1],f'i. «{c}»: il pannello non scrive nessun blocco visto dal cliente (la regola del pannello vero sui battiti)',r['reg'])
# ---------------------------------------------------------------- l. l'HLS dell'app parte dopo che l'appunto è già scritto
def tardi(c,num):
    v,perche=prima_visita(c,num)
    if v is None: return no(perche)
    l0,t0,dom,hls=v; fino(hls+7.3); ricomincia(num); tm=torna(20); r=dict(valida=True,l0=l0,t0=t0,A1=appunti().get(str(num)),imm=None if tm is None else round(tm-hls,1)) # 8,7 secondi dopo il cambio; dopo 11,4 l'app lo lascerebbe
    r['v1']=aspetta_battito(l0,(tm if tm is not None else time.time())+6,85); g=lascia(c)
    if not g: lista(); return no('il tasto non ha portato su un canale buono')
    time.sleep(1); r['A2']=appunti().get(str(num)); time.sleep(3); w=visita_corta(c,num)
    if w is None: lista(); return no('visita corta: i tasti non hanno portato dove dovevano')
    r['corta']=w; chiude(r,c,num,t0,w['t_via']+1)
    print(f'   «{c}»: domanda {round(dom-t0,1)} s e HLS aperto {round(hls-t0,1)} s dopo il tocco; l\'immagine si muove {r["imm"]} s dopo l\'apertura dell\'HLS; il blocco è finito {r["dt"]} s dopo il cambio (orologio dell\'app); appunto «{r["A1"] or ""}», alla fine della visita «{r["A2"] or ""}»; battito della visita {corto(r["v1"])}; visita corta {(w["li"],w["via"])}')
    if r['v1'] is None or r['ult'] is None: return no('manca un battito con i numeri',**parti(r))
    if [1 for i in r['righe'] if LASCIATO in (i.get('err') or '')]: return no('l\'app ha lasciato il suo HLS prima che partisse (serve fra 8 e 11 secondi dal cambio)',**parti(r))
    if r['dt'] is None or r['dt']<RESTA+1.1: return no(f'il blocco è finito {r["dt"]} s dopo il cambio (serve almeno {RESTA+1.1}: prima «slow-hls» non è ancora scritto)',**parti(r))
    if w['li']: return no('nella visita corta è già partita la scala',**parti(r))
    if n0(r['ult']['vis'])+n0(r['ult']['own'])+n0(r['ult']['left'])<2: return no('non in tutte e due le visite c\'è stato un blocco (il TS non ha mostrato due secondi di video prima di fermarsi?)',**parti(r))
    return r
def giudica_tardi(c,r):
    a=r['v1']; u=r['ult']; bl=blocchi(r['righe']); cu=curate(bl)
    OK4(r['A1']=='slow-hls' and r['A2']=='slow-hls',f'l. «{c}»: l\'HLS dell\'app è partito dopo i {RESTA:.0f} secondi: l\'appunto è «slow-hls» e resta, anche se poi va',(r['A1'],r['A2']))
    OK4((n0(a['vis']),n0(a['own']),n0(a['left']))==(0,1,0),f'l. «{c}»: il blocco di quel tentativo è «curato dall\'app» lo stesso (stallsOwn 1, stallsVis 0)',corto(a))
    OK4(len(cu)==1 and bool(FORMA.match(cu[0][2])) and cu[0][1]=='ripartito',f'l. «{c}»: UNA riga con la coda «{CODA_OK}»',bl)
    OK4(n0(u['vis'])==1 and n0(u['left'])==0 and not via(bl),f'l. «{c}»: con l\'appunto «slow-hls» la visita corta dopo è un blocco visto (stallsVis 1, nessuna coda «cliente andato via»)',(corto(u),bl))
# ---------------------------------------------------------------- la scena
radice(); installa('nuova.apk',False); radice(); sh('logcat -G 8M; logcat -c'); start(RC); print('   prova: versione',ver(),'; profilo',Q,'; scorta vera del profilo; controprova' if CONTRO else '; scorta vera del profilo')
p=trova('Canale Vivo',10); t0=tocca(p) if p else time.time(); t=partenza2(t0,30); print('   canale normale: si muove dopo',t,'s'); ok(t<20,'canale normale: parte',t); lista(); time.sleep(2)
exec(src4[src4.index('def con_bis('):src4.index("radice(); installa('nuova.apk'")]) # una scena non riuscita si rifà una volta
con_bis('f.',lambda c,num: nega(c,num,False),lambda c,r: giudica_nega('f.',c,r,False,'HTTP 401'),('Cinque rifiuta',(301,)),('Cinque rifiuta bis',(303,)))
def buono(num): R[num]={**F,'hls':'ok'}; regole(R)
con_bis('g.',lambda c,num: errore(c,num,10.0,lambda: buono(num)),lambda c,r: giudica_errore(c,r,'g.','il server tace, tempo scaduto',1),('Cinque tace',(305,)),('Cinque tace bis',(307,)))
con_bis('h.',piano,giudica_piano,('Cinque piano',(309,)),('Cinque piano bis',(311,)))
con_bis('i.',presto,giudica_presto,('Cinque lascia',(313,)),('Cinque lascia bis',(315,)))
con_bis('l.',tardi,giudica_tardi,('Cinque tardi',(317,)),('Cinque tardi bis',(319,)))
for c,num,come,atteso in (('Cinque chiede',320,'HTTP 400','deny-hls'),('Cinque legge',321,'HTTP 451','deny-hls'),('Cinque occupato',322,'HTTP 403','busy-hls'),('Cinque guasto',323,'HTTP 502','busy-hls')):
    try: appunto(c,num,come,atteso,2.5,'m.')
    except Exception: OK4(False,f'm. «{c}»: errore della prova (è il banco, non l\'app)',traceback.format_exc()[-900:]); lista()
print('   appunti alla fine',appunti()); ok(not ricordi(),'alla fine sul disco nessun ricordo di che cosa è servito',ricordi())
exec(src4[src4.index('if CONTRO: # la controprova'):src4.index("fine('segnale4')")])
fine('segnale5')
