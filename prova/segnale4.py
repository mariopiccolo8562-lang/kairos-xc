# M. «L'APP LO DICE», PASSO 4 (28 dicembre sera, codice di 9d071f2): le righe nuove dell'app, fatte girare sulla TV simulata.
# Tutti i canali della scena hanno il TS «mossofermo» (tre secondi di video che va, poi immagine ferma con l'audio): il canale parte
# davvero, e per l'app un blocco esiste solo così. Cambia quello che il server risponde sull'HLS (guidati.mjs).
#  e. GLI APPUNTI DELLA DOMANDA «c'è l'HLS?»: un «no» è sicuro solo se il server dice che l'HLS non c'è. Una pagina al posto della lista e
#     un 410 lasciano l'appunto «deny-hls»; una risposta vuota e un server che tace (8 secondi) lasciano «busy-hls», quello di sempre.
#     (Il 404 è nel punto a, il 500 nel punto b.) Sono le due righe di Players.askHls che fin qui erano state solo compilate.
#  a1. «Quattro nega» (HLS 404, lo stesso caso di «Zf Fermo manca»): la prima visita fa la domanda, l'appunto è «deny-hls»; nelle tre
#      visite corte dopo (11 secondi, con un altro canale in mezzo) ogni blocco è un blocco VISTO: sale stallsVis, stallsLeft resta 0,
#      le righe non hanno la coda. Con il codice di a5f214f erano tutti «lasciati a metà».
#  a2. «Quattro poi» (alla domanda 404; poi l'HLS dice di esserci e non manda niente): dopo il «no» sicuro una visita lunga, in cui l'app
#      prova da sola quell'HLS con la scala e lo lascia senza una prova («non parte in 15 s»). L'appunto deve restare «deny-hls», e le
#      visite corte dopo sono ancora blocchi visti. Con il codice di 5fded4f l'appunto tornava «busy-hls» e le visite dopo «a metà».
#  b. «Quattro errore» (alla domanda il server risponde 500, poi l'HLS va): l'appunto è «busy-hls»; alla visita dopo il blocco si tiene da
#     parte, la scala passa all'HLS dopo 10 secondi e lo cura: è «curato dall'app» (stallsOwn 1) e stallsVis non sale. Con il codice di
#     5fded4f l'appunto era «deny-hls» e quel blocco era un blocco visto.
#  d. «Quattro pausa» (HLS che parte solo quando lo dice la prova: «tieni»): il cliente mette in pausa mentre l'app sta passando all'HLS,
#     e la toglie dopo due secondi. Il blocco messo in pausa è «lasciato a metà» come prima; il tentativo dell'app adesso va avanti, e
#     il blocco visto dopo la pausa, che l'HLS dell'app cura, è «curato dall'app». Con il codice di prima era un blocco visto.
#  c. «Quattro versione FHD» (solo «Come MirkoTeam»: con «Come MaxPlayer» l'app non scende di versione): il canale va, poi l'immagine si
#     ferma tre volte in un minuto e mezzo (tre blocchi visti, veri); al terzo l'app scende da sola alla versione HD, che resta ferma
#     sulla prima immagine; il cliente cambia canale sei secondi dopo. La riga di quel blocco, già contato fra i veri, non deve avere la
#     coda «cliente andato via». Con il codice di a5f214f l'aveva.
# Controprove (gruppi «segnale4 … pa5» e «… p5f»): la stessa scena con l'app di a5f214f e con quella di 5fded4f. Il lavoro riesce solo se
# la prova trova TUTTE le differenze attese con quell'app (elenco ATTESE qui sotto): allora scrive la riga «ERRORE controprova completa».
# Che cosa NON prova: la «terza volta di fila», l'ora che passa, il tempo scaduto alla domanda seguito da un HLS che cura (lì la scala
# parte un secondo prima che arrivi la risposta), la pausa con la schermata fermata dal pannello, l'appunto «slow-hls», VLC, film. I tempi
# sono quelli della scorta «mt» del banco (8 secondi). Il passo 5 (codice di 4b3cf95: quando si scrive «slow-hls», quali rifiuti sono un «no»
# sicuro, i blocchi dove l'HLS dell'app oggi non ce l'ha fatta) è in segnale5.py, che usa gli attrezzi di questa scena. Le attese di qui
# con quel codice non cambiano: nessuno di questi canali dipende dalle regole nuove.
exec(open('prova/comuni27.py').read())
import glob,traceback
CONTRO=os.environ.get('CONTRO',''); Q=os.environ.get('PROFILO','mt')
CODA_OK="HLS dell'app: ripartita"; CODA_VIA="HLS dell'app: cliente andato via"; LASCIATO=" · poi: HLS dell'app lasciato: "
FORMA=re.compile(r"^(immagine ferma|video nero) da \d{1,2} s · fotogrammi \d{1,3} · HLS dell'app: (ripartita|cliente andato via)$") # la stessa che prova il pannello
BUONI=(50,202,204,206,208,210,212,215,217,219,224) # l'elenco, nell'ordine dei tasti, è in finto.mjs
F={'ts':'mossofermo'}
R={**{k:{'ts':'vivo','hls':'ok'} for k in BUONI},
   201:{**F,'hls':'404'},203:{**F,'hls':'404'},205:{**F,'hls':['404','vuoto']},207:{**F,'hls':['404','vuoto']},209:{**F,'hls':['500','ok']},211:{**F,'hls':['500','ok']},
   213:{**F,'hls':'tieni'},214:{**F,'hls':'tieni'},216:{'ts':'vafermo','hls':'404'},218:{'ts':'vafermo','hls':'404'},225:{'ts':'rottotv','hls':'vuoto'},226:{'ts':'rottotv','hls':'vuoto'},
   220:{**F,'hls':'pagina'},221:{**F,'hls':'410'},222:{**F,'hls':'vuota'},223:{**F,'hls':['muto','vuoto']}}
for f in glob.glob('via-*'): os.remove(f)
regole(R)
RC={**(MXP if Q=='mxp' else MT),'preview':'off'} # OK apre subito lo schermo intero: una schermata nuova, che conta da zero
# le differenze che la prova DEVE trovare con le app di prima: (punto, pezzo del nome del controllo)
ATTESE={'a5f214f':[('a1.','sono blocchi visti (nessuna riga con la coda'),('a2.','sono ancora blocchi visti (nessuna riga con la coda'),('c.','non prende la coda'),('d.','è «curato dall\'app» e non un blocco visto'),('e.','una pagina al posto della lista'),('e.','HTTP 410')],
        '5fded4f':[('a2.','l\'appunto del «no» resta'),('a2.','sono ancora blocchi visti (nessuna riga con la coda'),('b.','è «curato dall\'app» (stallsOwn 1)'),('b.','non conta come blocco visto'),('d.','è «curato dall\'app» e non un blocco visto'),('e.','una risposta vuota'),('e.','il server tace')]}
ERR=[]
def OK4(c,nome,extra=''): # come ok(), e in più tiene i nomi dei controlli non riusciti (servono alle controprove)
    if not c: ERR.append(nome)
    ok(c,nome,extra)
# ---------------------------------------------------------------- attrezzi (gli stessi di segnale.py)
def battiti(l0): # i battiti arrivati al pannello finto dal punto [l0] del registro; None = quel campo nel battito non c'è
    r=[]; num=lambda x: None if x=='-' else int(float(x)) if re.fullmatch(r'-?\d+(\.\d+)?',x) else x
    for m in re.finditer(r'^BATTITO (\S+) (\S+) (\S+) ("(?:[^"\\]|\\.)*") vis=(\S+) own=(\S+) left=(\S+) h=(\S+) campi=(\S*) fuori=(\S*)$',log()[l0:],re.M):
        r.append(dict(t=float(m[1]),state=m[2],screen=m[3],ch=json.loads(m[4]),vis=num(m[5]),own=num(m[6]),left=num(m[7]),h=num(m[8]),campi=[x for x in m[9].split(',') if x],fuori=[x for x in m[10].split(',') if x]))
    return r
def conti(l0): return [x for x in battiti(l0) if x['campi']] # solo i battiti con i numeri del lettore («stats»)
def n0(x): return x if isinstance(x,int) else 0 # un campo che non c'è vale zero (le app di prima)
def corto(x,t0=None): return None if x is None else (() if t0 is None else (f'{x["t"]-t0:.0f} s',))+(x['ch'],'vis',x['vis'],'own',x['own'],'left',x['left'],'h',x['h'])
def registro(l0): # i blocchi che il pannello vero scriverebbe nel suo registro da questi battiti: (visto dal cliente, quanti, canale)
    return [(int(b),int(c),json.loads(d)) for a,b,c,d in re.findall(r'^REGISTRO (\S+) visto=(\d) n=(\d+) ("(?:[^"\\]|\\.)*")$',log()[l0:],re.M)]
def righe_s(l0,titoli): # le righe mandate dall'app per i canali [titoli]
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('title') in titoli]
        except Exception: print('   riga non letta',x[:160])
    return r
def blocchi(rg): return [(i.get('action',''),i.get('outcome',''),i.get('err',''),i.get('dur')) for i in rg if i.get('problem')=='block']
def altre(rg): return [(i.get('problem',''),i.get('action',''),i.get('outcome',''),str(i.get('err',''))[:110]) for i in rg if i.get('problem')!='block']
def code(bl): return [x for x in bl if "HLS dell'app:" in x[2]] # le righe di blocco con una coda
def piene(bl): return [x for x in bl if x[0]!='avvio' and "HLS dell'app:" not in x[2]] # le righe di blocco di sempre (un canale non partito, «avvio», non è un blocco)
def aspetta_battito(l0,dopo,secondi): # il primo battito con i numeri arrivato dopo l'istante [dopo] (orologio di questa macchina)
    fin=time.time()+secondi
    while time.time()<fin:
        b=[x for x in conti(l0) if x['t']>=dopo]
        if b: return b[0]
        time.sleep(1.5)
    return None
def tasto(k): a=time.time(); sh('input keyevent '+k); return a,time.time()
def torna(secondi): # da adesso: dopo quanti secondi l'immagine comincia a muoversi e continua, in tre coppie di foto di fila (None = mai)
    t0=time.time(); k=0; primo=None
    while time.time()-t0<secondi:
        a=time.time()
        if not simuove(): k=0; continue
        if k==0: primo=a
        k+=1
        if k>=3: return primo
    return None
def fino(t): time.sleep(max(0,t-time.time()))
def apre_ts(l1): return [(int(n),float(t)) for n,t in re.findall(r'^APRE (\d+)\.ts (\S+)',log()[l1:],re.M)] # (canale, quando) dal punto [l1] del registro
def vai(k,nome): # un tasto del telecomando: (canale aperto, quando), None se non si apre niente nemmeno ripremendolo una volta (come in zapfermi.py)
    l1=len(log()); tasto(k); fin=time.time()+9; due=False
    while time.time()<fin:
        if apre_ts(l1): time.sleep(0.6); return apre_ts(l1)[-1] # se i tasti arrivati sono due vale l'ultimo canale aperto
        if not due and time.time()>fin-6: due=True; print(f'   {nome}: (tasto a vuoto: lo ripremo)'); tasto(k)
        time.sleep(0.25)
    return None
# la domanda parte 8-9 secondi dopo il tocco (3 secondi di immagine ferma). Se in 12 non è arrivata l'app non la fa (vedi corte.py), e si va via
# subito: dopo 15-16 secondi partirebbe la scala, e la sua richiesta dell'HLS non è la domanda
def domanda(l0,num,secondi=12): # si aspetta la prima richiesta della lista HLS del canale (la domanda «c'è l'HLS?»): quando, None = mai
    fin=time.time()+secondi
    while time.time()<fin and not liste(l0,num): time.sleep(0.3)
    li=liste(l0,num); return li[0] if li else None
def chiudi(l0,titoli): # si torna alla lista (il lettore si chiude e manda le ultime righe) e si leggono le righe dei canali [titoli]
    lista(); time.sleep(6); rg=righe_s(l0,titoli); fin=time.time()+24
    while time.time()<fin and not blocchi(rg): time.sleep(2); rg=righe_s(l0,titoli)
    time.sleep(2); return righe_s(l0,titoli)
def no(perche,**k): return dict(valida=False,perche=perche,**k)
def stampa(nome,r,t0):
    print(f'   {nome}: battiti con i numeri (secondi dal tocco, canale, numeri) {[corto(x,t0) for x in r["bb"]]}')
    print(f'   {nome}: nel registro del pannello {r["reg"]}; righe di blocco {blocchi(r["righe"])}; altre righe {altre(r["righe"])}')
# ---------------------------------------------------------------- e. gli appunti della domanda
def appunto(c,num,come,atteso,dopo,p='e.'):
    pt=p
    a=None; q=None
    for giro in (1,2): # se l'app non fa la domanda (il decoder ha buttato fotogrammi in due secondi diversi: vedi corte.py) si riapre il canale, una volta
        p=trova(c,10)
        if not p: OK4(False,f'{pt} «{c}» è nella lista',txt()[:12]); return
        l0=len(log()); t0=tocca(p); q=domanda(l0,num)
        if q is not None: fino(q+dopo)
        lista(); time.sleep(1); a=appunti().get(str(num)); print(f'   {pt} «{c}» ({come}): domanda {None if q is None else round(q-t0,1)} s dopo il tocco; liste HLS chieste {[round(x-t0,1) for x in liste(l0,num)]}; appunto «{a or ""}»')
        if q is not None: break
        nota(False,f'{pt} «{c}»: l\'app non ha fatto la domanda (apertura {giro}): si riapre il canale una volta',righe27(l0,c)[:3])
    if q is None: OK4(False,f'{pt} «{c}»: scena non riuscita due volte (nessuna domanda sull\'HLS): qui non si è misurato niente',a); return
    OK4(a==atteso,f'{pt} «{c}» ({come}): l\'appunto è «{atteso}»',a)
# ---------------------------------------------------------------- a1, a2. dopo il «no» sicuro del server
def visita_corta(c,num): # si torna sul canale con il telecomando, ci si resta 11 secondi e mezzo (il blocco è visto dopo 9-10, la scala parte dopo 15-16) e si va via
    l1=len(log()); v=vai('19',c)
    if not v or v[0]!=num: return None
    fino(v[1]+11.5); g=vai('20',c)
    if not g or g[0] not in BUONI: return None
    return dict(li=[round(x-v[1],1) for x in liste(l1,num)],via=round(g[1]-v[1],1),t_via=g[1])
def nega(c,num,lunga):
    p=trova(c,10)
    if not p: return no('il canale non è nella lista')
    l0=len(log()); t0=tocca(p); q=domanda(l0,num)
    if q is None: lista(); return no('nessuna domanda sull\'HLS alla prima visita',righe=righe27(l0,c)[:3])
    fino(q+3.0); g=vai('20',c) # tre secondi dopo la domanda il blocco è visto e il «no» è arrivato; la scala partirebbe quattro secondi più tardi
    if not g or g[0] not in BUONI: lista(); return no(f'il tasto non ha portato su un canale buono ({g})')
    time.sleep(4); r=dict(valida=True,l0=l0,t0=t0,dom=round(q-t0,1),A1=appunti().get(str(num)),A2=None,vis=[],lasciato=None); t_via=g[1]
    print(f'   «{c}» visita 1: domanda {r["dom"]} s dopo il tocco; via dopo {round(g[1]-t0,1)} s; appunto «{r["A1"] or ""}»')
    if lunga: # visita lunga: la scala (10 secondi fermi) mette l'HLS, che dice di esserci e non manda niente; l'app lo lascia dopo 15 secondi e riapre il TS
        l2=len(log()); v=vai('19',c)
        if not v or v[0]!=num: lista(); return no(f'il tasto non ha riportato sul canale ({v})')
        fin=time.time()+70
        while time.time()<fin and len([1 for n,t in apre_ts(l2) if n==num])<2: time.sleep(0.5)
        ap=[t for n,t in apre_ts(l2) if n==num]; li=liste(l2,num)
        if len(ap)<2 or not li: lista(); return no(f'nella visita lunga l\'app non ha provato e lasciato il suo HLS (aperture del TS {len(ap)}, liste HLS {len(li)})')
        r['lasciato']=(round(li[0]-v[1],1),round(ap[1]-li[0],1)); time.sleep(1.5); g=vai('20',c)
        if not g or g[0] not in BUONI: lista(); return no(f'il tasto non ha portato su un canale buono ({g})')
        time.sleep(4); r['A2']=appunti().get(str(num)); t_via=g[1]
        print(f'   «{c}» visita lunga: la scala apre l\'HLS {r["lasciato"][0]} s dopo l\'arrivo, l\'app lo lascia e riapre il TS {r["lasciato"][1]} s dopo; appunto «{r["A2"] or ""}»')
    for k in range(3):
        time.sleep(1); v=visita_corta(c,num)
        if v is None: lista(); return no(f'visita corta {k+1}: i tasti non hanno portato dove dovevano')
        r['vis'].append(v); t_via=v['t_via']; time.sleep(4)
    print(f'   «{c}» visite corte (liste HLS chieste, secondi di visita): {[(v["li"],v["via"]) for v in r["vis"]]}')
    r['ult']=aspetta_battito(l0,t_via+1,85); r['bb']=conti(l0); r['reg']=registro(l0); r['righe']=chiudi(l0,(c,)); stampa(f'«{c}»',r,t0)
    u=r['ult']
    if u is None: return no('nessun battito con i numeri dopo l\'ultima visita',**{k:r[k] for k in ('bb','righe')})
    visti=n0(u['vis'])+n0(u['own'])+n0(u['left'])
    if visti<3: return no(f'troppo pochi blocchi visti nelle visite ({visti}: il TS non ha mostrato due secondi di video prima di fermarsi?)',**{k:r[k] for k in ('bb','righe')})
    return r
def giudica_nega(p,c,r,lunga,come='HLS 404'):
    u=r['ult']; bl=blocchi(r['righe']); pn=piene(bl); sicure=[x for x in pn if (x[3] or 0)>=5]
    OK4(r['A1']=='deny-hls',f'{p} «{c}»: dopo il «no» sicuro del server ({come}) l\'appunto è «deny-hls»',r['A1'])
    if lunga:
        OK4(r['A2']=='deny-hls',f'{p} «{c}»: l\'appunto del «no» resta dopo che l\'app ha lasciato il suo HLS senza una prova (ancora «deny-hls»)',(r['A1'],r['A2']))
        la=[x for x in r['righe'] if LASCIATO in (x.get('err') or '')]
        nota(len(la)==1,f'{p} «{c}»: nella visita lunga UNA riga «HLS dell\'app lasciato»',altre(r['righe']))
        OK4(not code(bl),f'{p} «{c}»: le visite corte dopo sono ancora blocchi visti (nessuna riga con la coda «cliente andato via»)',code(bl))
    else: OK4(not code(bl),f'{p} «{c}»: le visite corte dopo il «no» del server sono blocchi visti (nessuna riga con la coda «cliente andato via»)',code(bl))
    OK4(all(n0(x['left'])==0 and n0(x['own'])==0 for x in r['bb']),f'{p} «{c}»: nei battiti nessun blocco «lasciato a metà» né «curato» (stallsLeft e stallsOwn restano 0)',[corto(x) for x in r['bb']])
    OK4(len(sicure)<=n0(u['vis'])<=len(pn),f'{p} «{c}»: i blocchi visti sono contati in stallsVis (tanti quante le righe di blocco senza coda: da {len(sicure)} a {len(pn)})',(corto(u),bl))
    quante=len(r['vis'])+(2 if lunga else 1)
    nota(n0(u['vis'])==quante,f'{p} «{c}»: un blocco visto per visita (stallsVis {quante})',corto(u))
    nota(any(x[0]==1 for x in r['reg']),f'{p} «{c}»: il pannello scrive i blocchi visti dal cliente (la regola del pannello vero sui battiti)',r['reg'])
# ---------------------------------------------------------------- b. dopo un «no» che può passare, l'HLS cura
def errore(c,num,dopo=3.0,fra=None): # [dopo] = quanto si resta dopo la domanda; [fra] = che cosa cambia nel server fra le due visite
    p=trova(c,10)
    if not p: return no('il canale non è nella lista')
    l0=len(log()); t0=tocca(p); q=domanda(l0,num)
    if q is None: lista(); return no('nessuna domanda sull\'HLS alla prima visita',righe=righe27(l0,c)[:3])
    fino(q+dopo); g=vai('20',c)
    if not g or g[0] not in BUONI: lista(); return no(f'il tasto non ha portato su un canale buono ({g})')
    r=dict(valida=True,l0=l0,t0=t0,dom=round(q-t0,1)); v1=aspetta_battito(l0,g[1]+0.5,60); r['A1']=appunti().get(str(num)); r['v1']=v1
    print(f'   «{c}» visita 1: domanda {r["dom"]} s dopo il tocco; via dopo {round(g[1]-t0,1)} s; appunto «{r["A1"] or ""}»; battito dopo {corto(v1)}')
    if v1 is None: lista(); return no('nessun battito con i numeri dopo la prima visita')
    if fra: fra()
    l2=len(log()); v=vai('19',c)
    if not v or v[0]!=num: lista(); return no(f'il tasto non ha riportato sul canale ({v})')
    fin=time.time()+35
    while time.time()<fin and not liste(l2,num): time.sleep(0.3)
    li=liste(l2,num); tm=torna(40) if li else None
    r['hls']=round(li[0]-v[1],1) if li else None; r['imm']=None if tm is None else round(tm-v[1],1)
    r['ult']=aspetta_battito(l0,tm+6,85) if tm is not None else aspetta_battito(l0,time.time()+1,60)
    if tm is not None: fino(tm+14) # dopo 10 secondi buoni l'app scrive la riga «risolto» e toglie l'appunto
    time.sleep(1); r['A3']=appunti().get(str(num)); r['bb']=conti(l0); r['reg']=registro(l0); r['righe']=chiudi(l0,(c,)); stampa(f'«{c}»',r,t0)
    print(f'   «{c}» visita 2: l\'app apre l\'HLS {r["hls"]} s dopo l\'arrivo (None = mai, in 35 s); l\'immagine torna dopo {r["imm"]} s; appunto alla fine «{r["A3"] or ""}»')
    if r['hls'] is None: return no('alla seconda visita l\'app non è passata all\'HLS in 35 secondi',**{k:r[k] for k in ('bb','righe')})
    if r['ult'] is None: return no('nessun battito con i numeri dopo la seconda visita',**{k:r[k] for k in ('bb','righe')})
    if not blocchi(r['righe']) and n0(r['ult']['vis'])+n0(r['ult']['own'])+n0(r['ult']['left'])==n0(v1['vis'])+n0(v1['own'])+n0(v1['left']): return no('alla seconda visita l\'app non dice nessun blocco (il TS non ha mostrato due secondi di video prima di fermarsi?)',**{k:r[k] for k in ('bb','righe')})
    return r
def giudica_errore(c,r,p='b.',come='HTTP 500',via=0): # [via] = quanti blocchi la prima visita lascia «a metà»
    u=r['ult']; v1=r['v1']; bl=blocchi(r['righe']); cu=[x for x in bl if x[2].endswith(CODA_OK)]
    OK4(r['A1']=='busy-hls',f'{p} «{c}»: dopo un «no» che può passare da solo ({come}) l\'appunto è «busy-hls», non quello del «no» sicuro',r['A1'])
    OK4(r['hls'] is not None and r['hls']>=10,f'{p} «{c}»: alla visita dopo niente cambio a 4 secondi: all\'HLS ci passa la scala, dopo i 10 secondi del TS',r['hls'])
    OK4(r['imm'] is not None,f'{p} «{c}»: con l\'HLS messo dalla scala il canale si vede',r['imm'])
    OK4(n0(u['own'])==1,f'{p} «{c}»: il blocco che la scala cura passando all\'HLS è «curato dall\'app» (stallsOwn 1)',corto(u))
    OK4(u['vis']==v1['vis'],f'{p} «{c}»: il blocco curato dalla scala non conta come blocco visto (stallsVis non sale nella seconda visita)',(corto(v1),corto(u)))
    OK4(n0(u['left'])==via,f'{p} «{c}»: '+('niente «lasciato a metà» (stallsLeft 0)' if not via else f'«lasciato a metà» solo il blocco della prima visita (stallsLeft {via})'),corto(u))
    OK4(len(cu)==1 and bool(FORMA.match(cu[0][2])) and cu[0][1]=='ripartito' and cu[0][0] in ('ferma','nero') and cu[0][2].startswith('immagine ferma da 10 s'),f'{p} «{c}»: UNA riga di blocco con la coda «{CODA_OK}» e la testa della scala («immagine ferma da 10 s»)',bl)
    OK4(len([x for x in bl if x[2].endswith(CODA_VIA)])==via,f'{p} «{c}»: '+('nessuna riga «cliente andato via»' if not via else f'righe «cliente andato via»: {via}, quella della prima visita'),bl)
    nota(not r['A3'],f'{p} «{c}»: dopo 10 secondi buoni con l\'HLS messo dalla scala l\'appunto è tolto',r['A3'])
    nota(any(x.get('outcome')=='risolto' and x.get('action','').startswith('altro formato (HLS)') for x in r['righe']),f'{p} «{c}»: c\'è anche la riga di sempre «risolto: altro formato (HLS)»',altre(r['righe']))
# ---------------------------------------------------------------- d. la pausa mentre l'app passa all'HLS
def hls_del_lettore(l0,num): # (domanda, apertura): la domanda «c'è l'HLS?» è una lista più di un secondo prima di quella del lettore
    li=liste(l0,num)
    if len(li)>=2 and li[1]-li[0]>=1.2: return li[0],li[1]
    return (None,li[0]) if len(li)>=2 else (None,None)
def pausa(c,num):
    p=trova(c,10)
    if not p: return no('il canale non è nella lista')
    l0=len(log()); t0=tocca(p); fin=time.time()+45; dom=hls=None
    while time.time()<fin and hls is None: dom,hls=hls_del_lettore(l0,num); time.sleep(0.3)
    if hls is None: lista(); return no('l\'app non è passata all\'HLS dopo pochi secondi (nessuna domanda?)',righe=righe27(l0,c)[:3])
    # il lettore ha appena aperto l'HLS, che non manda niente finché la prova non lo dice («tieni»): pausa, due secondi, via la pausa. Il blocco
    # dopo la pausa è «visto» al massimo 4 secondi dopo che il secondo tasto è arrivato: l'HLS si lascia partire mezzo secondo più tardi
    a1,b1=tasto('85'); time.sleep(2.0); a2,b2=tasto('85'); fino(b2+4.5); open(f'via-{num}','w').write('1'); via=time.time()
    tm=torna(20); u=aspetta_battito(l0,(tm if tm is not None else via+4)+6,85)
    r=dict(valida=True,l0=l0,t0=t0,dom=None if dom is None else round(dom-t0,1),hls=round(hls-t0,1),p1=(round(a1-hls,1),round(b1-hls,1)),p2=(round(a2-hls,1),round(b2-hls,1)),via=round(via-hls,1),imm=None if tm is None else round(tm-hls,1),ult=u)
    r['bb']=conti(l0); r['reg']=registro(l0); r['A']=appunti().get(str(num)); r['righe']=chiudi(l0,(c,)); stampa(f'«{c}»',r,t0)
    print(f'   «{c}»: domanda {r["dom"]} s e HLS aperto dal lettore {r["hls"]} s dopo il tocco; poi, in secondi dall\'apertura dell\'HLS: pausa {r["p1"]}, via la pausa {r["p2"]}, l\'HLS può partire {r["via"]}, l\'immagine si muove {r["imm"]} (None = non vista dalle foto); appunto «{r["A"] or ""}»')
    bl=blocchi(r['righe']); pa=[x for x in bl if x[1]=='fermato dal cliente']
    if not pa: return no('nessuna riga di blocco finita con «fermato dal cliente»: il tasto della pausa non è arrivato come pausa',**{k:r[k] for k in ('bb','righe')})
    if (pa[0][3] or 0)<4: return no(f'la pausa è arrivata prima che il blocco fosse visto (riga da {pa[0][3]} s)',**{k:r[k] for k in ('bb','righe')})
    if not [x for x in bl if x[1]=='ripartito']: return no('dopo la pausa l\'HLS non ha rimesso in moto l\'immagine (nessuna riga di blocco finita con «ripartito»)',**{k:r[k] for k in ('bb','righe')})
    if u is None: return no('nessun battito con i numeri dopo la cura',**{k:r[k] for k in ('bb','righe')})
    return r
def giudica_pausa(c,r):
    u=r['ult']; bl=blocchi(r['righe']); pa=[x for x in bl if x[1]=='fermato dal cliente']; cu=[x for x in bl if x[2].endswith(CODA_OK)]
    OK4(len(pa)==1 and pa[0][2].endswith(CODA_VIA) and bool(FORMA.match(pa[0][2])),f'd. «{c}»: la pausa a metà del passaggio all\'HLS lascia UNA riga con la coda «{CODA_VIA}», finita con «fermato dal cliente»',bl)
    OK4(n0(u['left'])==1,f'd. «{c}»: il blocco messo in pausa è «lasciato a metà» (stallsLeft 1), come prima',corto(u))
    OK4(n0(u['own'])==1 and u['vis']==0,f'd. «{c}»: il blocco visto dopo la pausa, che l\'HLS dell\'app cura, è «curato dall\'app» e non un blocco visto (stallsOwn 1, stallsVis 0)',corto(u))
    OK4(len(cu)==1 and bool(FORMA.match(cu[0][2])) and cu[0][1]=='ripartito',f'd. «{c}»: la riga del blocco dopo la pausa ha la coda «{CODA_OK}»',bl)
    OK4(not [x for x in r['reg'] if x[0]==1],f'd. «{c}»: il pannello non scrive nessun blocco visto dal cliente (la regola del pannello vero sui battiti)',r['reg'])
    OK4(not [x for x in r['righe'] if LASCIATO in (x.get('err') or '')],f'd. «{c}»: nessuna riga «HLS dell\'app lasciato»: l\'HLS è servito',altre(r['righe']))
# ---------------------------------------------------------------- c. blocco già vero, cambio di versione, il cliente va via
def versione(c,num,chd,nhd):
    p=trova(c,10)
    if not p: return no('il canale non è nella lista')
    l0=len(log()); t0=tocca(p); fin=time.time()+170; hd=None
    while time.time()<fin and hd is None: # tre giri: il canale va per 16 secondi, si ferma, dopo 10 secondi l'app lo riapre; al terzo blocco visto scende alla HD
        hd=next((t for n,t in apre_ts(l0) if n==nhd),None); time.sleep(0.5)
    fhd=[round(t-t0,1) for n,t in apre_ts(l0) if n==num]
    if hd is None: lista(); return no(f'in 170 secondi l\'app non è scesa alla versione HD (aperture della FHD {fhd})',righe=righe27(l0,c)[-6:])
    fino(hd+6.0); g=vai('20',c) # la HD mostra le prime immagini dopo 2-3 secondi e resta ferma: il cliente va via prima dei suoi 10 secondi
    r=dict(valida=True,l0=l0,t0=t0,fhd=fhd,hd=round(hd-t0,1),via=None if not g else round(g[1]-hd,1),dove=g and g[0])
    r['ult']=aspetta_battito(l0,g[1]+1,85) if g else None; r['bb']=conti(l0); r['reg']=registro(l0); tutte=[(n,round(t-t0,1)) for n,t in apre_ts(l0)]; r['righe']=chiudi(l0,(c,chd)); stampa(f'«{c}»',r,t0)
    print(f'   «{c}»: aperture della FHD {fhd} e della HD {r["hd"]} (secondi dal tocco); il cliente cambia canale {r["via"]} s dopo l\'apertura della HD e arriva sul canale {r["dove"]}; tutte le aperture {tutte}')
    if not g or g[0] not in BUONI: return no(f'il tasto non ha portato su un canale buono ({g})',**{k:r[k] for k in ('bb','righe')})
    if not 3.5<=r['via']<=11.5: return no(f'il tasto è arrivato {r["via"]} s dopo l\'apertura della HD (serve fra 3,5 e 11,5: prima la HD non è ancora ferma, dopo l\'app torna alla FHD)',**{k:r[k] for k in ('bb','righe')})
    if [1 for n,t in tutte if n==num and t>r['hd']]: return no('l\'app è tornata alla FHD prima che il cliente andasse via',**{k:r[k] for k in ('bb','righe')})
    if r['ult'] is None: return no('nessun battito con i numeri dopo il cambio di canale',**{k:r[k] for k in ('bb','righe')})
    if not [x for x in blocchi(r['righe']) if x[1]=='cambiato canale']: return no('nessuna riga di blocco finita con «cambiato canale»: quando il cliente è andato via il blocco non c\'era più',**{k:r[k] for k in ('bb','righe')})
    return r
def giudica_versione(c,r):
    u=r['ult']; bl=blocchi(r['righe'])
    OK4(any(x.get('action','').startswith('versione più leggera') for x in r['righe']),f'c. «{c}»: dopo tre blocchi visti l\'app scende da sola alla versione più leggera (la sua riga c\'è)',altre(r['righe']))
    OK4(n0(u['vis'])>=3 and n0(u['left'])==0 and n0(u['own'])==0,f'c. «{c}»: i blocchi visti prima del cambio di versione sono blocchi visti (stallsVis almeno 3, gli altri due numeri a 0)',corto(u))
    nota(n0(u['vis'])==3,f'c. «{c}»: sono proprio tre (stallsVis 3)',[corto(x) for x in r['bb']])
    OK4(not code(bl),f'c. «{c}»: il blocco già contato fra i veri, lasciato dopo il cambio di versione, non prende la coda «cliente andato via»',bl)
# ---------------------------------------------------------------- la scena
def con_bis(p,fa,giudica,primo,bis): # una scena non riuscita (il motivo lo dice lei) si rifà UNA volta sul canale «bis», uguale e mai aperto
    for giro,(c,a) in enumerate((primo,bis),1):
        try: r=fa(c,*a)
        except Exception: r=no('errore della prova: '+traceback.format_exc()[-900:]); lista()
        if r.get('valida'):
            try: giudica(c,r)
            except Exception: OK4(False,f'{p} «{c}»: errore della prova mentre giudicava (è il banco, non l\'app)',traceback.format_exc()[-900:])
            return
        if giro==1: nota(False,f'{p} «{c}»: scena non riuscita ({r["perche"]}): si rifà una volta su «{bis[0]}»',{k:(blocchi(v) if k=="righe" and v and isinstance(v[0],dict) else v) for k,v in r.items() if k not in ("valida","perche")})
        else: OK4(False,f'{p} «{c}»: scena non riuscita due volte ({r["perche"]}): qui non si è misurato niente',{k:(blocchi(v) if k=="righe" and v and isinstance(v[0],dict) else v) for k,v in r.items() if k not in ("valida","perche")})
radice(); installa('nuova.apk',False); radice(); sh('logcat -G 8M; logcat -c'); start(RC); print('   prova: versione',ver(),'; profilo',Q,'; controprova' if CONTRO else '')
# 0. un canale normale, per vedere che la scena parte
p=trova('Canale Vivo',10); t0=tocca(p) if p else time.time(); t=partenza2(t0,30); print('   canale normale: si muove dopo',t,'s'); ok(t<20,'canale normale: parte',t); lista(); time.sleep(2)
# a1, a2, b, d
con_bis('a1.',lambda c,num: nega(c,num,False),lambda c,r: giudica_nega('a1.',c,r,False),('Quattro nega',(201,)),('Quattro nega bis',(203,)))
con_bis('a2.',lambda c,num: nega(c,num,True),lambda c,r: giudica_nega('a2.',c,r,True),('Quattro poi',(205,)),('Quattro poi bis',(207,)))
con_bis('b.',errore,giudica_errore,('Quattro errore',(209,)),('Quattro errore bis',(211,)))
con_bis('d.',pausa,giudica_pausa,('Quattro pausa',(213,)),('Quattro pausa bis',(214,)))
# c. solo «Come MirkoTeam»
if Q=='mt': con_bis('c.',versione,giudica_versione,('Quattro versione FHD',(216,'Quattro versione HD',225)),('Quattro copia FHD',(218,'Quattro copia HD',226)))
else: print('   c. con «Come MaxPlayer» l\'app non scende di versione da sola (la qualità è «Massima»): il punto c si prova solo con «Come MirkoTeam»')
# e. (per ultimi: nella lista stanno in fondo, e ogni canale si cerca scorrendo in giù)
for c,num,come,atteso,dopo in (('Quattro pagina',220,'una pagina al posto della lista','deny-hls',2.5),('Quattro sparito',221,'HTTP 410','deny-hls',2.5),('Quattro vuota',222,'una risposta vuota','busy-hls',2.5),('Quattro tace',223,'il server tace: 8 secondi senza risposta','busy-hls',10.0)):
    try: appunto(c,num,come,atteso,dopo)
    except Exception: OK4(False,f'e. «{c}»: errore della prova (è il banco, non l\'app)',traceback.format_exc()[-900:]); lista()
print('   appunti alla fine',appunti()); ok(not ricordi(),'alla fine sul disco nessun ricordo di che cosa è servito',ricordi())
if CONTRO: # la controprova riesce solo se con questa app la prova trova tutte le differenze attese
    chi=next((k for k in ATTESE if k in CONTRO),None); att=ATTESE.get(chi,[]); manca=[a for a in att if not any(e.startswith(a[0]) and a[1] in e for e in ERR)]
    altri=sorted({e.split(' ',1)[0] for e in ERR if not any(e.startswith(a[0]) and a[1] in e for a in att)})
    print(f'   controprova con il codice di {chi}: differenze attese {len(att)}, trovate {len(att)-len(manca)}; punti con altri errori (non richiesti): {altri}')
    if att and not manca: print(f'ERRORE controprova completa {chi}: con questa app la prova trova tutte le differenze attese ({len(att)})')
    else: print(f'CONTROPROVA INCOMPLETA {chi}: differenze attese e NON trovate: {manca}')
fine('segnale4')
