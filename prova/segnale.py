# L. «L'APP LO DICE»: i blocchi visti dal cliente, detti dall'app nel battito per quello che sono (28 dicembre, codice di a5f214f).
# Fino a e090155 ogni blocco visto (3 secondi senza video) finiva subito in «stallsVis», anche quello che l'app stava già curando da sola
# passando all'HLS: il pannello vero lo scriveva nel suo registro come blocco visto dal cliente. Da a5f214f l'app lo tiene da parte finché il
# suo passaggio all'HLS è il primo rimedio in gioco, e poi lo mette in uno di tre numeri del battito: vero («stallsVis»), curato dall'HLS
# dell'app («stallsOwn»), lasciato a metà dal cliente («stallsLeft»). La riga del blocco lo dice in coda al motivo.
# Qui si guarda tutta la strada, dalla TV simulata al pannello finto: che cosa c'è nel battito (righe «BATTITO» di finto.mjs), che cosa ne
# farebbe il pannello vero (righe «REGISTRO»: la sua regola, copiata pari pari) e le righe che l'app manda.
# I canali hanno il TS «mossofermo» (guidati.mjs): tre secondi di video che va e poi immagine ferma con l'audio. Serve che il canale parta
# davvero: per l'app un blocco esiste solo dopo due secondi di fila di video buono.
#  1. «Segnale curato»: l'HLS è buono. L'app passa da sola all'HLS e il canale si vede: nel battito «curato dall'app» (stallsOwn 1), stallsVis
#     resta 0, il pannello non scrive nessun blocco visto, e la riga del blocco finisce con «HLS dell'app: ripartita».
#  2. «Segnale andato»: l'HLS dice di esserci e poi non manda niente. Un secondo e mezzo dopo che l'app è passata all'HLS il cliente cambia
#     canale con il telecomando (resta nello stesso lettore, così il battito dopo porta i suoi numeri): «lasciato a metà» (stallsLeft 1),
#     stallsVis resta 0, riga del blocco con «HLS dell'app: cliente andato via».
#  3. «Segnale fermo»: stesso canale del punto 2, ma il cliente resta. L'HLS dell'app non mostra niente, l'app lo lascia e torna al TS: è un
#     blocco vero, come oggi (stallsVis almeno 1, gli altri due a 0, il pannello lo scrive), più la riga nuova «HLS dell'app lasciato».
#     Quando l'app torna al TS il server non manda più niente («muto»): così di blocchi ce n'è uno solo, quello che l'app teneva da parte, e
#     se stallsVis sale è proprio lui (con un TS che riparte ogni volta per tre secondi ne nascerebbero altri, contati come sempre, e un
#     blocco tenuto da parte e mai detto non si vedrebbe).
#     «Fermo in tutti e due i formati» qui vuol dire: TS con l'immagine ferma e HLS che non mostra mai un'immagine. Un HLS che mostra
#     un'immagine e poi si ferma il banco non lo sa fare.
# Gruppo «segnaleoff» (segnaleoff.py): lo stesso canale del punto 1 con «x.fermo» spenta dal pannello, confrontato con la 4.1.24 misurata
# nello stesso lavoro (anche qui alla riapertura il TS è «muto»: un blocco solo). Lì deve restare tutto com'era: niente HLS, blocco contato
# subito, righe senza code, e nel battito gli stessi campi della 4.1.24 (i due numeri nuovi non ci devono essere), più i tre che la 4.1.29 ha
# aggiunto apposta per tutti: «sid», «sq» e «stuck».
# Controprova: gli stessi punti 1 e 2 con la 4.1.27 di e090155, che il canale lo cura allo stesso modo ma il blocco lo dice «visto»: lì la
# prova deve trovare l'errore, se no non vede la differenza.
# Che cosa NON prova: la «terza volta di fila», l'ora che passa, la pausa, l'uscita con «indietro» (quei numeri si perdono con la schermata,
# per regola), la strada dei 10 secondi su una linea a un collegamento, VLC, film. I tempi sono quelli della scorta «mt» del banco: lì
# «l'HLS è partito piano» scatta 12,5 secondi dopo il cambio (con la scorta di serie del profilo sarebbero 7).
exec(open('prova/comuni27.py').read())
SPENTA=os.environ.get('SOLO')=='spenta'; CONTRO=bool(os.environ.get('CONTRO'))
CODA_OK="HLS dell'app: ripartita"; CODA_VIA="HLS dell'app: cliente andato via"; LASCIATO=" · poi: HLS dell'app lasciato: "
FORMA=re.compile(r"^(immagine ferma|video nero) da \d{1,2} s · fotogrammi \d{1,3} · HLS dell'app: (ripartita|cliente andato via)$") # la stessa che prova il pannello
NUOVI=('stallsOwn','stallsLeft')
A,A2,B,B2,C=('Segnale curato',168),('Segnale curato bis',170),('Segnale andato',162),('Segnale andato bis',165),('Segnale fermo',169)
BUONI=(50,161,163,164,166,167) # i due «andato» hanno due canali buoni per parte (l'elenco è in finto.mjs)
R={**{k:{'ts':'vivo','hls':'ok'} for k in BUONI},A[1]:{'ts':'mossofermo','hls':'ok'},A2[1]:{'ts':'mossofermo','hls':'ok'},B[1]:{'ts':'mossofermo','hls':'vuoto'},B2[1]:{'ts':'mossofermo','hls':'vuoto'},C[1]:{'ts':['mossofermo','muto'],'hls':'vuoto'}}
regole(R)
RC={**(MXP if os.environ.get('PROFILO')=='mxp' else MT),'preview':'off'} # OK apre subito lo schermo intero: una schermata nuova, che conta da zero
def battiti(l0): # i battiti arrivati al pannello finto dal punto [l0] del registro; None = quel campo nel battito non c'è
    r=[]; num=lambda x: None if x=='-' else int(float(x)) if re.fullmatch(r'-?\d+(\.\d+)?',x) else x
    for m in re.finditer(r'^BATTITO (\S+) (\S+) (\S+) ("(?:[^"\\]|\\.)*") vis=(\S+) own=(\S+) left=(\S+) h=(\S+) campi=(\S*) fuori=(\S*)$',log()[l0:],re.M):
        r.append(dict(t=float(m[1]),state=m[2],screen=m[3],ch=json.loads(m[4]),vis=num(m[5]),own=num(m[6]),left=num(m[7]),h=num(m[8]),campi=[x for x in m[9].split(',') if x],fuori=[x for x in m[10].split(',') if x]))
    return r
def conti(l0): return [x for x in battiti(l0) if x['campi']] # solo i battiti con i numeri del lettore («stats»)
def corto(x,t0=None): return None if x is None else (() if t0 is None else (f'{x["t"]-t0:.0f} s',))+(x['ch'],'vis',x['vis'],'own',x['own'],'left',x['left'],'h',x['h'])
def registro(l0): # i blocchi che il pannello vero scriverebbe nel suo registro da questi battiti: (visto dal cliente, quanti, canale)
    return [(int(b),int(c),json.loads(d)) for a,b,c,d in re.findall(r'^REGISTRO (\S+) visto=(\d) n=(\d+) ("(?:[^"\\]|\\.)*")$',log()[l0:],re.M)]
def righe_s(l0,titolo): # le righe mandate dall'app per il canale [titolo]
    r=[]
    for x in log()[l0:].splitlines():
        if not x.startswith('/api/player/errors'): continue
        try: r+=[i for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('title')==titolo]
        except Exception: print('   riga non letta',x[:160])
    return r
def blocchi(rg): return [(i.get('action',''),i.get('outcome',''),i.get('err',''),i.get('dur')) for i in rg if i.get('problem')=='block']
def altre(rg): return [(i.get('problem',''),i.get('action',''),i.get('outcome',''),str(i.get('err',''))[:110]) for i in rg if i.get('problem')!='block']
def fotogrammi(rg): # quanti fotogrammi aveva mostrato il TS quando l'app è passata all'HLS: lo dice la sua riga «altro formato». None = non c'è
    for i in rg:
        m=re.search(r'fotogrammi (\d+)',i.get('err') or '')
        if m and i.get('action','').startswith('altro formato') and i.get('outcome')=='applicato': return int(m[1])
    return None
def aspetta_righe(l0,titolo,secondi=30): # le righe arrivano al pannello finto quando il lettore si chiude e dopo ogni battito
    fin=time.time()+secondi; rg=[]
    while time.time()<fin:
        rg=righe_s(l0,titolo)
        if blocchi(rg): time.sleep(3); return righe_s(l0,titolo)
        time.sleep(2)
    return rg
def aspetta_battito(l0,dopo,secondi): # il primo battito con i numeri arrivato dopo l'istante [dopo] (orologio di questa macchina)
    fin=time.time()+secondi
    while time.time()<fin:
        b=[x for x in conti(l0) if x['t']>=dopo]
        if b: return b[0]
        time.sleep(1.5)
    return None
def hls_del_lettore(l0,num): # (domanda, apertura) dalle richieste arrivate al server: la domanda «c'è l'HLS?» è una lista più di un secondo prima di quella del lettore
    li=liste(l0,num)
    if len(li)>=2 and li[1]-li[0]>=1.2: return li[0],li[1]
    return (None,li[0]) if len(li)>=2 else (None,None)
def aspetta_hls(l0,num,secondi): # si aspetta che il lettore dell'app apra l'HLS del canale [num]
    fin=time.time()+secondi
    while time.time()<fin:
        d,h=hls_del_lettore(l0,num)
        if h is not None: return d,h
        time.sleep(0.3)
    return None,None
def tasto(k): a=time.time(); sh('input keyevent '+k); return a,time.time()
def va(x): return x[1]>0 and x[0]>=min(x[1]-1,x[1]*0.75) # si muove in quasi tutte le coppie di foto
def visto(r): # l'app ha detto in qualche modo che il cliente ha visto un blocco? (una riga di blocco, o uno dei tre numeri sopra zero)
    return bool(blocchi(r['righe'])) or any((x[k] or 0)>0 for x in r['bb'] for k in ('vis','own','left') if isinstance(x[k],int))
def stampa(nome,r):
    print(f'   {nome}: TS {r["ts"]}; domanda {r["dom"]}; HLS aperto dal lettore {r["hls"]} (secondi dal tocco); fotogrammi del TS prima del cambio {r["fot"]}; immagine {r["imm"]}')
    print(f'   {nome}: battiti con i numeri (secondi dal tocco, canale, numeri) {[corto(x,r["t0"]) for x in r["bb"]]}')
    print(f'   {nome}: nel registro del pannello {r["reg"]}; righe di blocco {blocchi(r["righe"])}; altre righe {altre(r["righe"])}')
# ---------------------------------------------------------------- 1. curato dall'HLS dell'app
def torna(secondi): # da adesso: dopo quanti secondi l'immagine comincia a muoversi e continua, in tre coppie di foto di fila (None = mai)
    t0=time.time(); k=0; primo=None
    while time.time()-t0<secondi:
        a=time.time()
        if not simuove(): k=0; continue
        if k==0: primo=a
        k+=1
        if k>=3: return primo
    return None
def curato(c,num):
    p=trova(c)
    if not p: ok(False,f'«{c}» è nella lista',txt()[:12]); return None
    # il momento in cui l'immagine torna si guarda da quando il lettore apre l'HLS: i tre secondi di video del TS, all'inizio, non contano
    l0=len(log()); t0=tocca(p); dom,hls=aspetta_hls(l0,num,45); tm=torna(40) if hls is not None else None; w=cur(); m=brutto() if tm is None else []
    # il battito giusto è il primo partito almeno 6 secondi dopo che l'immagine è tornata a muoversi (il blocco si chiude dopo 2 secondi buoni)
    u=aspetta_battito(l0,tm+6,85) if tm is not None else aspetta_battito(l0,t0+45,60)
    if tm is not None: time.sleep(max(0,tm+14-time.time())) # dopo 10 secondi buoni l'app scrive anche la riga di sempre «risolto»
    r=dict(l0=l0,t0=t0,t=999 if tm is None else round(tm-t0,1),w=w,m=m,imm='MAI in 40 s' if tm is None else f'con l\'HLS si muove {round(tm-t0,1)} s dopo il tocco',ts=[round(x-t0,1) for x in chiesti(l0,num)],
        dom=None if dom is None else round(dom-t0,1),hls=None if hls is None else round(hls-t0,1),ult=u,bb=conti(l0),reg=registro(l0))
    lista(); r['righe']=aspetta_righe(l0,c); r['fot']=fotogrammi(r['righe']); stampa(c,r); return r
def giudica_curato(c,r):
    ok(r['hls'] is not None and bool(r['ts']) and r['ts'][0]<r['hls'],f'«{c}»: si parte dal TS e l\'app passa da sola all\'HLS',(r['ts'],r['dom'],r['hls']))
    ok(r['t']<999 and 'Player' in r['w'] and not r['m'],f'«{c}»: con l\'HLS il canale si vede, senza messaggi',(r['imm'],r['w'],r['m']))
    u=r['ult']; ok(u is not None,f'«{c}»: dopo la cura arriva un battito con i numeri del lettore',[corto(x) for x in r['bb']])
    if u is None: return
    ok(all(x['vis']==0 for x in r['bb']),f'«{c}»: il blocco curato non conta come blocco visto (stallsVis resta 0 in tutti i battiti)',[corto(x) for x in r['bb']])
    ok(u['own']==1,f'«{c}»: il battito dice «curato dall\'app» (stallsOwn 1)',corto(u)); ok(u['left']==0,f'«{c}»: niente «lasciato a metà» (stallsLeft 0)',corto(u))
    ok(not [x for x in r['reg'] if x[0]==1],f'«{c}»: il pannello non scrive nessun blocco visto dal cliente (la regola del pannello vero sui battiti)',r['reg'])
    nota(u['h']==0,f'«{c}»: nessuna attesa contata per il blocco curato (stallsH 0)',corto(u))
    bl=blocchi(r['righe']); cu=[x for x in bl if x[2].endswith(CODA_OK)]
    ok(len(cu)==1 and len(bl)==1,f'«{c}»: UNA riga di blocco, con la coda «{CODA_OK}»',bl)
    if cu: ok(bool(FORMA.match(cu[0][2])) and cu[0][1]=='ripartito' and cu[0][0] in ('ferma','nero'),f'«{c}»: la riga è scritta come vuole il pannello (motivo, «ripartito», «ferma»)',cu[0])
    ok(not [x for x in r['righe'] if LASCIATO in (x.get('err') or '')],f'«{c}»: nessuna riga «HLS dell\'app lasciato»: l\'HLS è servito',altre(r['righe']))
    nota(any(x.get('outcome')=='risolto' and x.get('action','').startswith('altro formato (HLS)') for x in r['righe']),f'«{c}»: c\'è anche la riga di sempre «risolto: altro formato (HLS)»',altre(r['righe']))
# ---------------------------------------------------------------- 2. lasciato a metà dal cliente
def andato(c,num):
    p=trova(c)
    if not p: ok(False,f'«{c}» è nella lista',txt()[:12]); return None
    l0=len(log()); k0=APPESO[0]; t0=tocca(p); dom,hls=aspetta_hls(l0,num,45)
    r=dict(l0=l0,t0=t0,dom=None if dom is None else round(dom-t0,1),hls=None if hls is None else round(hls-t0,1),via=None,dove=None,ult=None,imm='non guardata',appeso=False)
    if hls is not None:
        time.sleep(1.5); l1=len(log()); tasto('20'); fin=time.time()+15; v=[]; due=False # il cliente cambia canale con il telecomando, a rimedio in corso
        while time.time()<fin and not v:
            v=[(int(k),float(q)) for k,q in re.findall(r'^APRE (\d+)\.ts (\S+)',log()[l1:],re.M) if int(k) in BUONI]
            # come in zapfermi.py: se in 3 secondi non si apre niente il tasto è andato a vuoto e si ripreme (se poi arrivano tutti e due, anche due canali più in là è un canale buono)
            if not v and not due and time.time()>fin-12: due=True; print(f'   {c}: (tasto a vuoto: lo ripremo)'); tasto('20')
            time.sleep(0.25)
        if v: r['dove']=v[0][0]; r['via']=round(v[0][1]-hls,1); r['ult']=aspetta_battito(l0,v[0][1]+1,85); r['imm']='il canale dopo si muove' if (simuove() or simuove()) else 'il canale dopo NON si muove'
    r['appeso']=APPESO[0]!=k0; r['ts']=[round(x-t0,1) for x in chiesti(l0,num)]; r['bb']=conti(l0); r['reg']=registro(l0); r['w']=cur()
    lista(); r['righe']=aspetta_righe(l0,c); r['fot']=fotogrammi(r['righe']); stampa(c,r)
    print(f'   {c}: il cliente ha cambiato canale {r["via"]} s dopo che il lettore ha aperto l\'HLS; è arrivato sul canale {r["dove"]}'); return r
def giudica_andato(c,r):
    ok(r['hls'] is not None,f'«{c}»: l\'app passa da sola all\'HLS',(r['ts'],r['dom'],r['hls']))
    if r['hls'] is None: return
    ok(r['via'] is not None,f'«{c}»: il tasto del telecomando cambia canale',r['dove'])
    if r['via'] is None: return
    u=r['ult']; ok(u is not None,f'«{c}»: dopo il cambio arriva un battito con i numeri del lettore',[corto(x) for x in r['bb']])
    if u is None: return
    ok(all(x['vis']==0 for x in r['bb']),f'«{c}»: il blocco lasciato a metà non conta come blocco visto (stallsVis resta 0 in tutti i battiti)',[corto(x) for x in r['bb']])
    ok(u['left']==1,f'«{c}»: il battito dice «lasciato a metà» (stallsLeft 1)',corto(u)); ok(u['own']==0,f'«{c}»: non è «curato dall\'app» (stallsOwn 0): nessuno sa se l\'HLS bastava',corto(u))
    ok(not [x for x in r['reg'] if x[0]==1],f'«{c}»: il pannello non scrive nessun blocco visto dal cliente',r['reg'])
    nota(u['h']==0,f'«{c}»: nessuna attesa contata per il blocco lasciato a metà (stallsH 0)',corto(u))
    bl=blocchi(r['righe']); vi=[x for x in bl if x[2].endswith(CODA_VIA)]
    ok(len(vi)==1 and len(bl)==1,f'«{c}»: UNA riga di blocco, con la coda «{CODA_VIA}»',bl)
    if vi: ok(bool(FORMA.match(vi[0][2])) and vi[0][1]=='cambiato canale' and vi[0][0] in ('ferma','nero'),f'«{c}»: la riga è scritta come vuole il pannello (motivo, «cambiato canale», «ferma»)',vi[0])
    ok(not [x for x in r['righe'] if LASCIATO in (x.get('err') or '')],f'«{c}»: nessuna riga «HLS dell\'app lasciato»: è il cliente che è andato via, non l\'app',altre(r['righe']))
# ---------------------------------------------------------------- 3. fermo in tutti e due i formati: blocco vero, come oggi
def fermo(c,num):
    p=trova(c)
    if not p: ok(False,f'«{c}» è nella lista',txt()[:12]); return None
    l0=len(log()); t0=tocca(p); dom,hls=aspetta_hls(l0,num,45); r=dict(l0=l0,t0=t0,dom=None if dom is None else round(dom-t0,1),hls=None if hls is None else round(hls-t0,1),ult=None,imm='non guardata',torna=None)
    if hls is not None:
        time.sleep(4); g=guarda(6); r['imm']=f'con l\'HLS dell\'app si muove {g[0]} volte su {g[1]}'
        fin=time.time()+45
        while time.time()<fin and len(chiesti(l0,num))<2: time.sleep(0.5) # l'app lascia il suo HLS e riapre il TS
        ap=chiesti(l0,num); r['torna']=round(ap[1]-hls,1) if len(ap)>=2 else None
        r['ult']=aspetta_battito(l0,(ap[1] if len(ap)>=2 else hls+34)+2,85)
    time.sleep(1); r['ts']=[round(x-t0,1) for x in chiesti(l0,num)]; r['bb']=conti(l0); r['reg']=registro(l0); r['w']=cur(); r['m']=brutto()
    lista(); r['righe']=aspetta_righe(l0,c); r['fot']=fotogrammi(r['righe']); stampa(c,r)
    print(f'   {c}: l\'app ha lasciato il suo HLS ed è tornata al TS {r["torna"]} s dopo averlo aperto (None = mai, in 45 s)'); return r
def giudica_fermo(c,r):
    ok(r['hls'] is not None,f'«{c}»: l\'app passa da sola all\'HLS',(r['ts'],r['dom'],r['hls']))
    if r['hls'] is None: return
    ok(r['torna'] is not None,f'«{c}»: l\'HLS non mostra niente, l\'app lo lascia e torna al TS',r['ts'])
    u=r['ult']; ok(u is not None,f'«{c}»: dopo arriva un battito con i numeri del lettore',[corto(x) for x in r['bb']])
    if u is None: return
    ok(isinstance(u['vis'],int) and u['vis']>=1,f'«{c}»: il blocco che l\'app non ha curato è un blocco visto, come oggi (stallsVis almeno 1)',corto(u))
    nota(u['vis']==1,f'«{c}»: è un blocco solo (stallsVis 1)',[corto(x) for x in r['bb']])
    ok(all(x['own']==0 and x['left']==0 for x in r['bb']),f'«{c}»: non è né «curato dall\'app» né «lasciato a metà» (gli altri due numeri restano 0)',[corto(x) for x in r['bb']])
    ok(any(x[0]==1 for x in r['reg']),f'«{c}»: il pannello scrive il blocco visto dal cliente, come oggi',r['reg'])
    la=[x for x in r['righe'] if LASCIATO in (x.get('err') or '')]
    ok(len(la)==1 and la[0].get('action','').startswith('riaperto lo stesso canale') and la[0].get('outcome')=='applicato',f'«{c}»: UNA riga «HLS dell\'app lasciato» (l\'app dice che il suo HLS non è servito)',altre(r['righe']))
    ok(not [x for x in blocchi(r['righe']) if "HLS dell'app:" in x[2]],f'«{c}»: le righe di blocco sono quelle di sempre, senza code',blocchi(r['righe']))
    nota(bool(blocchi(r['righe'])),f'«{c}»: c\'è almeno una riga di blocco (arriva quando il blocco finisce)',altre(r['righe']))
# ---------------------------------------------------------------- «x.fermo» spenta, confrontata con la 4.1.24 (gruppo «segnaleoff»)
OGNI_TANTO={'res','codec','dec','fill','ttff','bw'} # campi di «stats» che ci sono o no secondo il momento, con la 4.1.24 come con la 4.1.27 (visto nei giri prima)
def spenta(nome,c,num): # una visione del canale con il TS che resta fermo: che cosa chiede l'app al server e che cosa dice al pannello
    p=trova(c)
    if not p: ok(False,f'{nome}: «{c}» è nella lista',txt()[:12]); return None
    # I numeri si confrontano sul primo battito partito almeno 20 secondi dopo il tocco. Nel giro di prova 52301286477 le attese contate
    # dall'app erano a 15, 40 e 65 secondi dal tocco e i battiti a 25 e a 65: il secondo cadeva nello stesso secondo della terza attesa, e la
    # 4.1.24 ne diceva 2 e la nuova 3 per una questione di decimi (le righe delle due app avevano gli stessi tempi). Il primo cade a metà fra
    # due attese. Si guarda lo stesso fino al battito dopo, per confrontare più a lungo le richieste al server e le righe
    l0=len(log()); t0=tocca(p); u=aspetta_battito(l0,t0+20,70); aspetta_battito(l0,(u['t'] if u else t0+20)+25,60); time.sleep(2); w=cur()
    r=dict(l0=l0,t0=t0,ult=u,w=w,ts=[round(x-t0,1) for x in chiesti(l0,num)],li=[round(x-t0,1) for x in liste(l0,num)],dom=None,hls=None,imm='non guardata',bb=conti(l0),reg=registro(l0),tutti=battiti(l0))
    lista(); r['righe']=aspetta_righe(l0,c); r['fot']=None
    r['campi']=sorted({k for x in r['bb'] for k in x['campi']}); r['fuori']=sorted({k for x in r['tutti'] if x['campi'] for k in x['fuori']})
    print(f'   {nome}: aperture del TS {r["ts"]}; liste HLS chieste {r["li"]}; battiti con i numeri (secondi dal tocco, canale, numeri) {[corto(x,t0) for x in r["bb"]]}')
    print(f'   {nome}: campi di «stats» {r["campi"]}'); print(f'   {nome}: campi di fuori {r["fuori"]}')
    print(f'   {nome}: nel registro del pannello {r["reg"]}; righe di blocco {blocchi(r["righe"])}; altre righe {altre(r["righe"])}'); return r
if SPENTA:
    # il TS si muove per tre secondi e si ferma; quando l'app lo riapre il server non manda più niente («muto»): un blocco solo, con tutte e due le app
    c,num=A; RS={**R,num:{'ts':['mossofermo','muto'],'hls':'ok'}}; radice()
    # la 4.1.24 di oggi: il metro
    regole(RS,'m'); installa('v24.apk',False); start(RC); print('   metro: versione',ver()); m=spenta('4.1.24',c,num)
    ok(m is not None and m['ult'] is not None and isinstance(m['ult']['vis'],int) and m['ult']['vis']>=1 and len(m['ts'])>=2,'metro: con la 4.1.24 il canale si ferma, il cliente vede il blocco (stallsVis almeno 1) e l\'app riapre il TS (se no qui non si misura niente)',m and (corto(m['ult']),m['ts']))
    # la versione nuova con «x.fermo» spenta dal pannello, installata da zero
    SP={**RC,'x.fermo':'off'}; regole(RS,'s'); installa('nuova.apk',False); radice(); sh('logcat -c'); start(SP); print('   prova con «x.fermo» spenta: versione',ver()); r=spenta('spenta',c,num)
    if m and r and m['ult'] and len(m['ts'])>=2:
        ok((not r['li'] and not m['li']) or (bool(r['li']) and bool(m['li']) and abs(r['li'][0]-m['li'][0])<=3),'«x.fermo» spenta: l\'HLS si chiede come nella 4.1.24 (lì mai, o negli stessi secondi)',(r['li'],m['li']))
        ok(len(r['ts'])>=2 and abs(r['ts'][1]-m['ts'][1])<=3,f'«x.fermo» spenta: il TS fermo si riapre dopo gli stessi secondi della 4.1.24 (lì {m["ts"][1]} s dal tocco; qui al massimo 3 di differenza)',r['ts'])
        u=r['ult']; ok(u is not None,'«x.fermo» spenta: arriva un battito con i numeri del lettore',[corto(x) for x in r['bb']])
        if u is not None:
            ok(isinstance(u['vis'],int) and u['vis']>=1,'«x.fermo» spenta: il blocco si conta in stallsVis, come nella 4.1.24',(corto(u),corto(m['ult'])))
            nota(u['vis']==m['ult']['vis'] and u['h']==m['ult']['h'],'«x.fermo» spenta: nel primo battito dopo 20 secondi gli stessi numeri della 4.1.24 (stallsVis, stallsH)',(corto(u,r['t0']),corto(m['ult'],m['t0'])))
            ok(any(x[0]==1 for x in r['reg'])==any(x[0]==1 for x in m['reg']),'«x.fermo» spenta: il pannello scrive il blocco visto come con la 4.1.24',(r['reg'],m['reg']))
        ok(not [x for x in r['righe'] if "HLS dell'app" in (x.get('err') or '') or x.get('action','').startswith('altro formato')],'«x.fermo» spenta: nessuna riga nuova (né code, né «HLS dell\'app lasciato», né «altro formato»)',blocchi(r['righe'])+altre(r['righe']))
        tipi=lambda q: sorted({(i.get('problem',''),re.sub(r' \(come \w+\)$','',i.get('action',''))) for i in q['righe']})
        nota(set(tipi(r))<=set(tipi(m)),'«x.fermo» spenta: righe degli stessi tipi della 4.1.24',(tipi(r),tipi(m)))
        # 4.1.29: ogni richiesta al pannello porta «sid» e «sq», e «stats» dice da quanti secondi il canale è fermo («stuck»). Sono cambiati apposta
        # (CHANGELOG, 4.1.29, punti 1 e 6) e non dipendono da «x.fermo»: devono esserci, e solo loro
        ok(set(r['fuori'])-{'sid','sq'}==set(m['fuori']) and {'sid','sq'}<=set(r['fuori']),'«x.fermo» spenta: fuori da «stats» il battito ha gli stessi campi della 4.1.24, più «sid» e «sq» della 4.1.29',sorted(set(r['fuori'])^set(m['fuori'])))
        a=set(m['campi'])-OGNI_TANTO; b=set(r['campi'])-OGNI_TANTO
        ok(not a-b,'«x.fermo» spenta: in «stats» non manca nessun campo della 4.1.24',sorted(a-b))
        ok((b-a)-set(NUOVI)=={'stuck'},'«x.fermo» spenta: in «stats» in più c\'è solo «stuck» della 4.1.29',sorted((b-a)-set(NUOVI)))
        ci=sorted(set(NUOVI)&b); val=sorted({(k,x[{'stallsOwn':'own','stallsLeft':'left'}[k]]) for x in r['bb'] for k in ci})
        ok(not ci,'«x.fermo» spenta: in «stats» i due numeri nuovi non ci sono, come nella 4.1.24 (stallsOwn, stallsLeft)',f'ci sono: {ci}; valori visti in tutti i battiti: {val}')
        if ci: nota(all(v==0 for _,v in val),'«x.fermo» spenta: i due numeri nuovi, che ci sono, valgono sempre 0',val)
    else: print('   «x.fermo» spenta: confronto non fatto, la scena con la 4.1.24 non è riuscita (vedi gli errori qui sopra)')
    fine('segnale spenta')
# ---------------------------------------------------------------- la versione nuova, installata da zero
radice(); installa('nuova.apk',False); radice(); sh('logcat -c'); start(RC); print('   prova: versione',ver())
# 0. un canale normale: i tre numeri ci sono tutti, a zero
p=trova('Canale Vivo'); l0=len(log()); t0=tocca(p) if p else time.time(); t=partenza2(t0,30); u=aspetta_battito(l0,t0,50); print(f'   canale normale: si muove dopo {t} s; battito {corto(u)}; campi di «stats» {u and u["campi"]}')
ok(t<20,'canale normale: parte',t); ok(u is not None and (u['vis'],u['own'],u['left'])==(0,0,0),'canale normale: nel battito i tre numeri ci sono, a zero (stallsVis, stallsOwn, stallsLeft)',corto(u)); lista(); time.sleep(2)
# Una scena non riuscita si rifà UNA volta, sul canale «bis» (uguale, mai aperto): non è riuscita se l'app non ha detto nessun blocco e la
# sua riga dice che il TS aveva mostrato meno di 26 fotogrammi (a 12,5 al secondo sono meno di due secondi di video: il canale per l'app
# non era ancora partito, e un blocco non c'è per regola), o se il collegamento con la TV simulata è rimasto appeso. Con 26 fotogrammi o
# più il video è andato per due secondi di fila: lì un blocco non detto è un errore dell'app, e non si rifà
def poca(r): return r is not None and r.get('hls') is not None and not visto(r) and (r['fot'] is None or r['fot']<26)
# 1.
c,num=A; r=curato(c,num)
if poca(r): nota(False,f'«{c}»: scena non riuscita, l\'app non dice nessun blocco e il TS aveva mostrato {r["fot"]} fotogrammi: si rifà una volta su «{A2[0]}»',[corto(x) for x in r['bb']]); c,num=A2; r=curato(c,num)
if r is not None:
    ok(visto(r) or poca(r),f'«{c}»: il cliente ha visto il canale andare e poi fermarsi per più di 3 secondi, e l\'app lo dice (una riga di blocco o uno dei tre numeri)',(r['fot'],[corto(x) for x in r['bb']]))
    if poca(r): ok(False,f'«{c}»: scena non riuscita due volte (il TS non ha mostrato due secondi di video prima di fermarsi): qui non si è misurato niente',r['fot'])
    else: giudica_curato(c,r)
# 2.
c,num=B; r=andato(c,num)
if r is not None and r.get('hls') is not None and (r['appeso'] or r['via'] is None or r['via']>10 or poca(r)):
    nota(False,f'«{c}»: scena non riuscita (tasto arrivato {r["via"]} s dopo l\'apertura dell\'HLS, collegamento appeso: {r["appeso"]}, fotogrammi {r["fot"]}): si rifà una volta su «{B2[0]}»',[corto(x) for x in r['bb']]); c,num=B2; r=andato(c,num)
if r is not None:
    if r.get('hls') is not None and r['via'] is not None and (r['via']>10 or poca(r)): ok(False,f'«{c}»: scena non riuscita due volte (tasto dopo {r["via"]} s, fotogrammi {r["fot"]}): qui non si è misurato niente',[corto(x) for x in r['bb']])
    else: giudica_andato(c,r)
# 3. (nella controprova non serve: lì la versione di prima fa come oggi per forza)
if not CONTRO:
    c,num=C; r=fermo(c,num)
    if r is not None: giudica_fermo(c,r)
# (giro con il codice di 9d071f2) «Segnale fermo»: l'app ha lasciato il suo HLS senza una prova contro di lui (non è partito in 15 secondi).
# L'appunto ha il nome nuovo, «slow-hls» («oggi qui l'HLS dell'app non ce l'ha fatta»); fino a 5fded4f era «busy-hls»
if not CONTRO: ok(appunti().get(str(C[1]))=='slow-hls','«Segnale fermo»: lasciato l\'HLS senza una prova, sul disco c\'è l\'appunto nuovo «slow-hls»',appunti())
print('   appunti alla fine',appunti()); ok(not ricordi(),'alla fine sul disco nessun ricordo di che cosa è servito',ricordi())
fine('segnale')
