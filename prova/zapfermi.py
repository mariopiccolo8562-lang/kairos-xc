# H. CAMBI VELOCI SUI CANALI FERMI: il cliente scorre con su e giù una lista dove tanti canali hanno il TS fermo (prima immagine e basta, con
# il peso di una TV vera) e se ne va proprio nei secondi in cui l'app sta chiedendo l'HLS o sta cambiando formato. Si guarda, dal server finto:
#  - che ogni canale scelto si apra una volta sola (non una seconda volta per una riapertura rimasta in programma dal canale di prima);
#  - che dopo il cambio non partano più richieste per il canale di prima;
#  - che su un canale buono non resti il messaggio di un altro canale, e che si veda;
#  - che gli appunti sul disco stiano solo sui canali a cui l'HLS è stato chiesto davvero (mai su quello dove si è arrivati dopo).
# I canali, nell'ordine dei tasti: Vivo, Fermo uno, Taglia (il primo collegamento dà un secondo di diretta e poi il server lo chiude), Fermo due,
# Buono uno, Fermo manca (HLS 404), Buono due, Lento (fermo 8 secondi, poi parte), Manca (404 con tutti e due i formati), Buono tre.
# Ogni giro va avanti fino in fondo e torna indietro; [d] sono i secondi che si resta sui canali fermi, diversi a ogni giro per cadere prima,
# durante e dopo la domanda (3 secondi di immagine ferma), il cambio (4) e i 10 secondi del TS.
# Limite: il tasto arriva alla TV simulata con mezzo secondo di incertezza e il momento giusto dura un attimo: lo si becca solo per caso.
# «Taglia» serve per l'appunto sul canale sbagliato: arrivandoci subito dopo la domanda fatta su «Fermo», il suo collegamento che si chiude
# sembra quello chiuso dal server per rispondere alla domanda. Il suo primo collegamento dà un secondo solo di diretta (meno di 100 kB) e
# poi finisce: così il flusso «si chiude» davvero per l'app, con tutti i profili (con «x.vero» un collegamento che ha già dato 200 kB si
# riattacca sotto il lettore e l'app non se ne accorge: PlayerActivity, «il flusso si è chiuso», e StitchSource). Nel giro 52203064952
# «Taglia» cadeva quattro volte senza risposta: il lettore riprovava da solo, l'errore all'app non arrivava mai e la controprova non
# trovava niente. La controprova (la 4.1.27 di prima della seconda revisione, che l'appunto su «Taglia» lo scriveva) gira con il profilo
# «mxn», Come MaxPlayer senza «x.vero»: un giro più corto, fatto apposta (vedi sotto)
exec(open('prova/comuni27.py').read())
CAN=[(50,'Canale Vivo','buono'),(91,'Zf Fermo uno','fermo'),(92,'Zf Taglia','taglia'),(93,'Zf Fermo due','fermo'),(94,'Zf Buono uno','buono'),(95,'Zf Fermo manca','fermo404'),
     (96,'Zf Buono due','buono'),(97,'Zf Lento','lento'),(98,'Zf Manca','manca'),(99,'Zf Buono tre','buono')]
NOME={n:c for n,c,_ in CAN}; TIPO={n:t for n,_,t in CAN}
R={50:{'ts':'vivo','hls':'ok'},91:{'ts':'rottotv','hls':'ok'},92:{'ts':['chiude1','vivo'],'hls':'ok'},93:{'ts':'rottotv','hls':'ok'},94:{'ts':'vivo','hls':'ok'},
   95:{'ts':'rottotv','hls':'404'},96:{'ts':'vivo','hls':'404'},97:{'ts':'pesante8','hls':'ok'},98:{'ts':'404','hls':'404'},99:{'ts':'vivo','hls':'ok'}}
Q=os.environ.get('PROFILO','mt')
RC={**(MXP if Q=='mxp' else {**O['mxp'],'p.buffer':'mt'} if Q=='mxn' else MT),'preview':'off'} # «mxn» = Come MaxPlayer senza «x.vero»
GIRI=(5.5,6.25,7.0,7.75,8.5,11.5,14.5)
ORDINE=[91,92,93,94,95,96,97,98,99,98,97,96,95,94,93,92,91,50]
# «mxn»: un giro più corto, solo fra «Fermo uno», «Taglia», «Fermo due» e un canale buono, e più volte. Qui conta arrivare su «Taglia» nei
# dieci secondi dopo la domanda fatta sul canale fermo di prima (la domanda parte 3 secondi dopo la prima immagine, 5-7 dal tasto): per
# questo ci si ferma sui canali fermi da 7 a 11 secondi. Senza «x.vero» un canale che manca con tutti e due i formati mette il messaggio a
# tutto schermo: quella parte la provano già gli altri due profili
if Q=='mxn': GIRI=(7.0,8.0,9.0,10.0,11.0,7.5); ORDINE=[91,92,93,94,93,92,91,50]
META=len(ORDINE)//2 # fin qui si va avanti, poi si torna indietro
MOLLI=('riprovo','non arriva') # avvisi piccoli, che passano da soli: su un canale buono non devono restare
def tasto(k): a=time.time(); sh('input keyevent '+k); return a,time.time()
def cambia(k,atteso): # un tasto, e si guarda dal server che un canale si sia aperto davvero: se in 3 secondi non parte niente il tasto è andato a vuoto e si ripreme
    a,b=tasto(k)
    for _ in range(12):
        if any(t>=a for _,t in aperture()): return a,b
        time.sleep(0.25)
    print(f'   (tasto a vuoto verso {NOME[atteso]}: lo ripremo)'); a2,b2=tasto(k); return a,b2
def aperture(): return [(int(n),float(t)) for n,t in re.findall(r'^APRE (\d+)\.ts (\S+)',log(),re.M)]
def hlsl(): return [(int(n),float(t)) for n,t in re.findall(r'^(?:APRE|LISTA) (\d+)\.m3u8 (\S+)',log(),re.M)] # le liste HLS chieste
def hlsp(): return [(int(n),float(t)) for n,t in re.findall(r'^PEZZO (\d+) \d+ (\S+)',log(),re.M)] # i pezzi di video HLS chiesti
def hls(): return hlsl()+hlsp()
def resta(tipo,d): return {'fermo':d,'fermo404':d,'lento':d,'taglia':7,'manca':12,'buono':8}[tipo]
def giro(i,d):
    regole(R,f'g{i}a'); ev=[]; A0=appunti()
    for j,n in enumerate(ORDINE):
        if j==META: regole(R,f'g{i}r') # al ritorno «Taglia» ricomincia a cadere
        tipo=TIPO[n]; a,b=cambia(AVANTI if j<META else INDIETRO,n); duri=molli=None; s=None; su=None
        if tipo=='buono':
            time.sleep(max(0,b+3-time.time())); t=txt(); duri=brutto(t); molli=[q for q in t if any(x in q.lower() for x in MOLLI)]
            if molli: time.sleep(max(0,b+9-time.time())); molli=[q for q in txt() if any(x in q.lower() for x in MOLLI)] # un avviso dura al massimo 6 secondi
            s=simuove() or simuove()
        elif tipo=='manca': time.sleep(max(0,b+8-time.time())); duri=brutto()
        time.sleep(max(0,b+resta(tipo,d)-time.time()))
        if tipo=='taglia': # un appunto nato durante questa sosta, e le richieste HLS di questo canale fatte fin qui (ogni appunto vero ne ha una prima)
            A1=appunti(); su=(A1.get(str(n)),[round(t-a,1) for k,t in hls() if k==n and t>=a]) if not A0.get(str(n)) else None; A0=A1
        ev.append((n,a,b,duri,molli,s,su))
    fin=time.time(); T=aperture(); HL=hlsl(); HP=hlsp(); H=HL+HP; err0=bad
    for j,(n,a,b,duri,molli,s,su) in enumerate(ev):
        z=ev[j+1][1] if j+1<len(ev) else fin; tipo=TIPO[n]; nome=f'giro {i} ({d} s) {"avanti" if j<META else "indietro"} {NOME[n]}'
        qui=[round(t-a,1) for k,t in T if k==n and a<=t<z]; altri=[(NOME.get(k,k),round(t-b,1)) for k,t in T if k!=n and b+2<t<z]
        # richieste HLS di un altro canale più di 3 secondi dopo il tasto. Una sola cosa non è un errore: il pezzo di una domanda cominciata
        # PRIMA del cambio (la sua lista è di prima del tasto, e dopo quella lista è la prima richiesta di quel canale). La domanda sono due
        # richieste di fila, lista e inizio di un pezzo, e l'app non la ferma al cambio di canale: butta solo la risposta. Di solito il pezzo
        # segue la lista entro un decimo di secondo; nel giro 52243060522, una volta su 358, è partito 6,3 secondi dopo. Resta come NOTA
        dl=[(NOME.get(k,k),round(t-b,1)) for k,t in HL if k!=n and b+3<t<z]; dp=[(k,t) for k,t in HP if k!=n and b+3<t<z]; coda=[]
        for k,t in list(dp):
            li=[u for q,u in HL if q==k and u<t]; pz=[u for q,u in HP if q==k and u<t]
            if li and li[-1]<a and not [u for u in pz if u>li[-1]] and len([1 for q,u in dp if q==k])==1 and not [1 for q,u in HL if q==k and u>t and u<z]:
                coda.append((NOME.get(k,k),round(t-b,1),round(t-li[-1],1))); dp.remove((k,t))
        dopo=dl+[(NOME.get(k,k),round(t-b,1)) for k,t in dp]
        if coda: nota(False,f'{nome}: il pezzo di una domanda fatta al canale di prima è stato chiesto dopo il cambio (canale, secondi dal tasto, secondi dalla lista della domanda)',coda)
        ok(len(qui)>=1,f'{nome}: il canale scelto si apre',(qui,[(NOME.get(k,k),round(t-a,1)) for k,t in T if a<=t<z]))
        if tipo in ('buono','fermo','lento') or (tipo=='fermo404' and z-b<12.5): ok(len(qui)<=1,f'{nome}: il TS si apre una volta sola',qui)
        ok(not altri,f'{nome}: dopo il cambio nessuna apertura di un altro canale',altri); ok(not dopo,f'{nome}: dopo il cambio nessuna richiesta HLS del canale di prima',dopo[:6])
        if tipo=='buono': ok(not duri,f'{nome}: sul canale buono nessun messaggio di errore',duri); ok(not molli,f'{nome}: sul canale buono non resta l\'avviso di un altro canale',molli); ok(bool(s),f'{nome}: il canale buono si vede e si muove',s)
        if tipo=='manca': print(f'   {nome}: messaggi dopo 8 secondi {duri}')
        if tipo=='taglia': ok(not (su and su[0] and not su[1]),f'{nome}: appunti solo sui canali interrogati (qui, dove si è appena arrivati, non ne nasce nessuno senza che l\'HLS di questo canale sia stato chiesto)',su)
    time.sleep(2); A=appunti(); mai=[f'{NOME.get(int(k),k)}: {v}' for k,v in A.items() if not liste(L0,k)]; chiesti_hls=sorted({NOME[k] for k,t in H if TIPO.get(k) in ('buono','taglia') and t>=ev[0][1]})
    print(f'   giro {i} ({d} s): aperture TS {len([1 for k,t in T if t>=ev[0][1]])}, errori {bad-err0}, appunti {A}, collegamenti aperti {aperti()}')
    ok(not mai,f'giro {i} ({d} s): appunti solo sui canali a cui l\'HLS è stato chiesto',(mai,A)); nota(not chiesti_hls,f'giro {i} ({d} s): ai canali che vanno, e a quello che cade, l\'HLS non si chiede',chiesti_hls)
    ok(not ricordi(),f'giro {i} ({d} s): sul disco nessun ricordo di che cosa è servito',ricordi()); ok('Player' in cur(),f'giro {i} ({d} s): il lettore è ancora aperto',cur())
    # «l'app lo dice», passo 4 (codice di 9d071f2): a «Zf Fermo manca» il server risponde 404 alla domanda sull'HLS, un «no» sicuro. L'appunto
    # è «deny-hls» (prima «busy-hls», lo stesso di «non si sa»). Nei giri lunghi (11 secondi e più) la scala può provare da sola
    # quell'HLS e prendersi il 404: quella è una prova, e l'appunto può diventare «no-hls»
    if 95 in ORDINE:
        a95=A.get('95'); buoni95=('deny-hls','no-hls') if d>=11 else ('deny-hls',)
        if a95 is not None: ok(a95 in buoni95,f'giro {i} ({d} s): su «Zf Fermo manca» (HLS 404) l\'appunto è quello del «no» sicuro del server {buoni95}',a95)
        elif liste(L0,95): nota(False,f'giro {i} ({d} s): a «Zf Fermo manca» l\'HLS è stato chiesto ma l\'appunto non c\'è (cliente andato via prima della risposta?)',A)
radice(); installa('nuova.apk',False); radice(); sh('logcat -G 8M; logcat -c'); regole(R,'g0'); start(RC); print('   prova: versione',ver()); L0=len(log())
p=trova('Canale Vivo'); t0=tocca(p) if p else time.time(); t=partenza(t0,30); print('   primo canale',t); ok(t<20,'il primo canale parte',t)
# quale tasto va avanti nella lista? Si preme «giù» e si guarda quale canale ha chiesto l'app
a,b=tasto('20'); time.sleep(6); v=[k for k,t in aperture() if t>=a]; primo=v[-1] if v else 0; print('   con «giù» si apre',NOME.get(primo,primo))
AVANTI,INDIETRO=('20','19') if primo==91 else ('19','20')
ok(primo in (91,99),'i tasti su e giù cambiano canale',(primo,v))
if primo not in (91,99): fine('zapfermi')
tasto('19'); time.sleep(6); v=[k for k,t in aperture() if t>=b]; ok(bool(v) and v[-1]==50,'con «su» si torna al canale di prima',v)
for i,d in enumerate(GIRI,1): giro(i,d)
time.sleep(10); na=aperti(); ok(na<=1,'fermi da 10 secondi: un solo collegamento',na); s,k=guarda(8); ok(s>=k-1,'alla fine il canale buono va',(s,k,cur())); ok(not brutto(),'alla fine nessun messaggio',brutto())
lista(); time.sleep(8); ok(aperti()==0,'nella lista (senza anteprima) nessun collegamento resta aperto',aperti())
print('   appunti alla fine',appunti()); time.sleep(15); print('   righe al pannello',[(q.get('title') or q.get('ch'),q.get('action'),q.get('outcome')) for q in righe(None)][-40:])
# --- «l'app lo dice», passo 4 (codice di 9d071f2). Tutta la prova è una schermata sola: i numeri del battito non ripartono mai da zero.
#  1. «Zf Fermo manca» (TS fermo, HLS 404): dopo il «no» del server chi ripassa per pochi secondi lascia blocchi VISTI, come nella 4.1.24.
#     Le righe di blocco di quel canale, dalla visita dopo la domanda in poi, non devono avere la coda «cliente andato via» (con il
#     codice di a5f214f l'avevano tutte: giro 52304530264). Il TS «rottotv» ha 0,4 secondi di video: per l'app il canale parte davvero
#     solo ogni tanto, e un blocco c'è solo quelle volte. Se in un giro non ce n'è nessuno resta una NOTA (la prova fissa è «segnale4»).
#  2. I tre numeri dell'ultimo battito e le righe di blocco devono dire la stessa cosa: veri (stallsVis) = righe senza coda, curati
#     (stallsOwn) = righe «ripartita», lasciati a metà (stallsLeft) = righe «cliente andato via». Una riga di 3-4 secondi può essere di
#     un blocco lasciato un attimo prima di essere «visto» (non è in nessun numero), e una riga arrivata dopo l'ultimo battito può non
#     esserci ancora dentro: per questo si chiede «almeno le righe sicure (5 secondi e più, arrivate prima dell'ultimo battito), al
#     massimo tutte». Nel giro 52304530264 (a5f214f) erano uguali in tutti e tre i gruppi: 3/5/9, 3/4/1, 1/3/8.
def passo4():
    L=log().splitlines(); rig=[]; hb=[]
    for k,x in enumerate(L):
        if x.startswith('/api/player/errors'):
            try: rig+=[(k,i) for i in json.loads(x.split(' ',1)[1]).get('items',[]) if i.get('problem')=='block']
            except Exception: print('   riga non letta',x[:160])
        elif x.startswith('/api/player/heartbeat '):
            try: st=json.loads(x.split(' ',1)[1]).get('stats')
            except Exception: st=None
            if isinstance(st,dict) and 'stallsVis' in st: hb.append((k,st))
    tipo=lambda i: 'ok' if (i.get('err') or '').endswith("HLS dell'app: ripartita") else 'via' if (i.get('err') or '').endswith("HLS dell'app: cliente andato via") else 'avvio' if i.get('action')=='avvio' else 'senza'
    if 95 in ORDINE:
        ap=[t for k,t in aperture() if k==95]; dom=[t for k,t in hlsl() if k==95]; dopo=[t for t in ap if dom and t>dom[0]]
        r95=[(i.get('action'),i.get('outcome'),i.get('err'),i.get('dur')) for k,i in rig if i.get('title')==NOME[95] and dopo and (i.get('t') or 0)/1000>=dopo[0]-2]
        con=[x for x in r95 if "HLS dell'app:" in (x[2] or '')]; visti=[x for x in r95 if x[0]!='avvio' and "HLS dell'app:" not in (x[2] or '') and (x[3] or 0)>=4]
        print(f'   «Zf Fermo manca»: visite {len(ap)}, di cui dopo il «no» del server {len(dopo)}; righe di blocco di quelle visite {r95}')
        ok(not con,'«Zf Fermo manca»: dopo il «no» del server all\'HLS chi ripassa per pochi secondi lascia blocchi visti (nessuna riga con la coda «cliente andato via»)',con)
        nota(bool(visti),'«Zf Fermo manca»: in questo giro, dopo il «no», il cliente ha visto almeno un blocco (se no qui la regola non si è vista: la prova fissa è «segnale4»)',r95)
    if not hb: ok(False,'alla fine c\'è almeno un battito con i numeri del lettore',len(L)); return
    kh,st=hb[-1]; num={'senza':st.get('stallsVis') or 0,'ok':st.get('stallsOwn') or 0,'via':st.get('stallsLeft') or 0}
    tutte={q:len([1 for k,i in rig if tipo(i)==q]) for q in num}; sicure={q:len([1 for k,i in rig if tipo(i)==q and k<kh and ((i.get('dur') or 0)>=5 or q=='ok')]) for q in num}
    print(f'   ultimo battito con i numeri: veri {num["senza"]}, curati {num["ok"]}, lasciati a metà {num["via"]}; righe di blocco (senza coda, «ripartita», «cliente andato via»): sicure {sicure}, tutte {tutte}; «avvio» {len([1 for k,i in rig if tipo(i)=="avvio"])}')
    ok(all(sicure[q]<=num[q]<=tutte[q] for q in num),'i tre numeri dell\'ultimo battito e le righe di blocco dicono la stessa cosa (veri = righe senza coda, curati = «ripartita», lasciati a metà = «cliente andato via»)',(num,sicure,tutte))
passo4()
fine('zapfermi')
