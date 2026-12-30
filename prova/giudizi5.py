# I giudizi delle scene «cinque secondi di nero» (nero5, nero5ante, nero5due, nero5scorta). Qui non si tocca la TV: si legge il registro del
# fornitore finto e si dice che cosa va e che cosa no. Così gli stessi giudizi si provano anche senza TV, con registri scritti apposta
# (prova/giudizi5_prova.py): ognuno deve restare verde con una visione giusta e diventare rosso con quella sbagliata.
# LA REGOLA (il titolare, 29 dicembre 2026: «meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls»):
#  - a 3 secondi di nero l'app chiede al server se l'HLS c'è, mentre il TS continua a provare; a 5, se è ancora nero, si cambia (TS → HLS e
#    HLS → TS); se il server dice subito che il formato non c'è si cambia subito;
#  - se i dati del video stanno arrivando si aspettano un paio di secondi in più (con «Medio» e «Piano» anche quelli della loro scorta);
#  - il formato che va si tiene; se non va nessuno dei due si continua a riprovare come prima, senza rimbalzi ogni 5 secondi.
import re
# secondi dalla prima richiesta al server: quando si lascia il formato nero. L'app ne conta 5 da quando apre; 4,5 perché l'ora del registro è
# al decimo, 6,6 perché la TV simulata può essere in ritardo di un secondo e mezzo
LASCIA=(4.5,6.6)
APRE_ALTRO=8.0 # e quando si chiede l'altro: 0,8 secondi dopo (il server deve vedere chiuso il primo), più il ritardo della TV simulata
DOMANDA=(2.5,4.4)
class Voce: # un giudizio: [tempo] = è solo una questione di secondi, e può essere la TV simulata che si è fermata: si rifà una volta
    def __init__(s,nome,bene,dati='',tempo=False): s.nome=nome; s.bene=bool(bene); s.dati=dati; s.tempo=tempo
def storia(testo,n,t0): # le righe del fornitore per il canale [n], in secondi da [t0]
    S=[]
    for x in testo.splitlines():
        m=re.match(rf'(?:APRE|LISTA) {n}\.(ts|m3u8) ([\d.]+) ?(\S*)',x)
        if m: S.append(dict(che='ts' if m[1]=='ts' else 'lista',t=round(float(m[2])-t0,1),come=m[3])); continue
        m=re.match(rf'PEZZO {n} \d+ ([\d.]+) ?(\S*)',x)
        if m: S.append(dict(che='pezzo',t=round(float(m[1])-t0,1),come=m[2] or 'ok')); continue
        m=re.match(rf'COLLEGATI \d+ ([+-]){n}\.ts ([\d.]+) (#\d+)',x)
        if m: S.append(dict(che=m[1],t=round(float(m[2])-t0,1),come=m[3])); continue
        m=re.match(rf'MUTOCHIUSO {n}\.m3u8 ([\d.]+)',x)
        if m: S.append(dict(che='zitto',t=round(float(m[1])-t0,1),come=''))
    return S
def tappe(S): # (aperture del lettore in ordine, domande). Una lista chiesta mentre il TS è aperto, e che resta aperto, è la domanda «c'è l'HLS?»
    L=[]; D=[]; vivi={}
    chiude={e['come']:e['t'] for e in S if e['che']=='-'}
    for e in S:
        if e['che']=='ts': L.append(dict(f='ts',da=e['t'],come=e['come'],num=None,fine=None,pezzi=0,liste=0))
        elif e['che']=='+':
            vivi[e['come']]=1
            if L and L[-1]['f']=='ts': L[-1]['num']=e['come']; L[-1]['fine']=chiude.get(e['come'])
        elif e['che']=='-': vivi.pop(e['come'],None)
        elif e['che']=='lista':
            # il TS lasciato e la lista chiesta possono arrivare al server nello stesso momento: se il TS si chiude entro 0,4 secondi è il cambio
            if [q for q in vivi if chiude.get(q,9e9)>e['t']+0.4]: D.append(dict(t=e['t'],come=e['come'],pezzi=0)); continue
            if L and L[-1]['f']=='hls': L[-1]['liste']+=1; L[-1]['come']=e['come']
            else: L.append(dict(f='hls',da=e['t'],come=e['come'],num=None,fine=None,pezzi=0,liste=1))
        elif e['che']=='pezzo':
            if L and L[-1]['f']=='hls': L[-1]['pezzi']+=1
            elif D: D[-1]['pezzi']+=1
        elif e['che']=='zitto' and L:
            h=next((q for q in reversed(L) if q['f']=='hls'),None)
            if h: h['fine']=e['t']
    return L,D
def cambi(L): return [b['da'] for a,b in zip(L,L[1:]) if a['f']!=b['f']] # quando si passa da un formato all'altro
def insieme5(S): # quanti TS aperti nello stesso momento. Fino a un decimo di secondo non è una sovrapposizione: è il server che si accorge dopo di una
    # chiusura già arrivata (giro 52660011690: 3 millesimi di secondo). La stessa regola di insieme() in comuni29.py
    k=m=0
    for i,e in enumerate(S):
        k+=(e['che']=='+')-(e['che']=='-')
        if e['che']=='+' and (k<=1 or not any(x['che']=='-' and x['t']-e['t']<=0.11 for x in S[i+1:])): m=max(m,k)
    return m
def corta5(S): # la storia in poche parole: «ts muto 0.1; domanda 3.2 ok; chiuso 5.1; hls 5.9 ok (4 pezzi)»
    L,D=tappe(S); r=[(q['da'],f"{q['f']} {q['da']} {q['come']}"+(f" ({q['pezzi']} pezzi)" if q['f']=='hls' else '')+(f" chiuso {q['fine']}" if q['fine'] is not None else '')) for q in L]+[(q['t'],f"domanda {q['t']} {q['come']}") for q in D]
    r=[x for _,x in sorted(r)]; return '; '.join(r[:14])+(f'; … in tutto {len(r)}' if len(r)>14 else '') or 'nessuna richiesta'
NOMI={'ts':'TS','hls':'HLS'}
# D = una visione: t = secondi dal tasto OK all'immagine che si muove (999 = mai), r = da quando si muove e non smette più, ferma = quanto resta fermo il video fra i due, rinero = in mezzo è tornato nero,
# prima = quando lo schermo smette di essere nero, S = storia, msg = messaggi di errore visti, w = è nel
# lettore giusto, tol = secondi in più se le foto sono state rade, s e k = quante volte si muove ancora dopo, su quante
def stima(D): # quando è arrivata la prima immagine. Con una macchina lenta c'è una foto ogni secondo e mezzo o due: l'immagine è arrivata fra l'ultima foto nera e la prima che non lo è, e si
    # prende il mezzo. Con le foto fitte (meno di un secondo) vale la prima non nera, come sempre
    p,n=D.get('prima'),D.get('nera'); return p if p is None or n is None or p-n<=1 else (p+n)/2
def comuni(D,k,lim,ferma=4): # [ferma] None = la prima immagine è ferma apposta: contano i secondi fino a quando il video va e non smette più
    t=D['t'] if ferma else D.get('r',D['t']); r=[Voce(f'{k}: il canale si vede',t<999,corta5(D['S']))]
    if t<999: r+=[Voce(f'{k}: immagine entro {lim} s dal tasto OK',t<=lim+D.get('tol',0) or (D.get('nera') is not None and stima(D)+1<=lim and t-D['prima']<=1),(t,corta5(D['S'])),tempo=True),Voce(f'{k}: poi l\'immagine continua',D['s']>=min(D['k']-1,D['k']*0.75),(D['s'],D['k']))]
    if D.get('prima') is not None: r.append(Voce(f'{k}: schermo nero per al massimo {lim-1:g} s',D['prima']<=lim-1+D.get('tol',0) or stima(D)<=lim-1,(D['prima'],corta5(D['S'])),tempo=True))
    if t<999: r.append(Voce(f'{k}: una volta partita l\'immagine non torna nera',not D.get('rinero'),corta5(D['S'])))
    if t<999 and ferma: r.append(Voce(f'{k}: e non resta ferma più di {ferma} s',D.get('ferma',0)<=ferma,(D.get('ferma',0),corta5(D['S'])),tempo=True))
    r+=[Voce(f'{k}: con il canale che va nessun messaggio a schermo',not D['msg'],D['msg']),Voce(f'{k}: resta dove il cliente l\'ha aperto',D['w'],D.get('dove',''))]
    r.append(Voce(f'{k}: mai due collegamenti insieme',insieme5(D['S'])<=1 and all(q['pezzi']<=1 for q in tappe(D['S'])[1]),corta5(D['S']))); return r
def cambia(D,k,da,a,lim,lascia=LASCIA,apre=APRE_ALTRO,aperture=1): # si parte da [da], che resta nero, e si passa ad [a], che va. [lascia] None = si cambia subito (il server ha detto di no)
    L,Q=tappe(D['S']); r=comuni(D,k,lim); st=corta5(D['S']); r.append(Voce(f'{k}: si parte dal formato del pannello ({NOMI[da]})',L and L[0]['f']==da,st))
    prime=[]
    for q in L:
        if q['f']!=da: break
        prime.append(q)
    poi=L[len(prime)] if len(prime)<len(L) else None
    r.append(Voce(f'{k}: passa a {NOMI[a]}',poi is not None,st))
    if not prime or poi is None: return r
    base=prime[0]['da']; v=round(poi['da']-base,1)
    if lascia:
        u=prime[-1]['fine']; u=v if u is None else round(u-base,1)
        r+=[Voce(f'{k}: {NOMI[da]} lasciato non prima di {lascia[0]} s',u>=lascia[0],(u,st)),Voce(f'{k}: {NOMI[da]} lasciato entro {lascia[1]} s',u<=lascia[1],(u,st),tempo=True)]
        r.append(Voce(f'{k}: {NOMI[da]} chiuso prima di aprire {NOMI[a]}',prime[-1]['fine'] is not None and prime[-1]['fine']<=poi['da']+0.4,st))
        r.append(Voce(f'{k}: prima del cambio {NOMI[da]} aperto al massimo {aperture} volt{"a" if aperture==1 else "e"}',len(prime)<=aperture,st))
    r.append(Voce(f'{k}: {NOMI[a]} chiesto entro {apre} s',v<=apre,(v,st),tempo=True))
    r.append(Voce(f'{k}: un cambio solo, non si torna indietro',len(cambi(L))==1,st))
    if a=='ts': r.append(Voce(f'{k}: dopo il cambio niente più HLS',not [e for e in D['S'] if e['che'] in ('lista','pezzo') and e['t']>poi['da']+0.3],st))
    if da=='ts' and lascia:
        r.append(Voce(f'{k}: al server si chiede una volta sola se l\'HLS c\'è',len(Q)==1,st))
        if Q: r.append(Voce(f'{k}: la domanda parte verso i 3 s',DOMANDA[0]<=round(Q[0]['t']-base,1)<=DOMANDA[1],(round(Q[0]['t']-base,1),st),tempo=True))
    if da=='hls': r.append(Voce(f'{k}: il TS non si apre prima del cambio, nemmeno per provare',not Q,st))
    return r
def libera(D,k): # linea da un collegamento solo: quando si chiede l'altro formato il primo è già chiuso da un po', e il server non dice mai «occupato»
    L,_=tappe(D['S']); st=corta5(D['S']); p=next((i for i,q in enumerate(L) if q['f']=='hls'),0); f=L[p-1]['fine'] if p else None
    return [Voce(f'{k}: il TS è già chiuso da almeno 0,2 s quando si chiede l\'HLS',f is not None and f<=L[p]['da']-0.2,st),
            Voce(f'{k}: dopo il cambio mai «linea occupata»',p>0 and not [e for e in D['S'] if e['che']=='lista' and e['come']=='458' and e['t']>=L[p]['da']],st)]
def resta(D,k,lim,minimo,domanda=None,ferma=4): # il TS lento sta per partire: non si tocca. [minimo] = prima di così il video non poteva andare (la scena è vera)
    L,Q=tappe(D['S']); r=comuni(D,k,lim,ferma); st=corta5(D['S']); ts=[q for q in L if q['f']=='ts']
    r+=[Voce(f'{k}: un solo collegamento, il TS non riparte da capo',len(ts)==1 and ts[0]['fine'] is None,st),Voce(f'{k}: non si passa all\'HLS',not [q for q in L if q['f']=='hls'],st)]
    if D['t']<999: r.append(Voce(f'{k}: la scena è vera (il video non andava prima di {minimo} s)',D.get('r',D['t'])>=minimo or (ferma is None and D.get('passo',0)>1),D.get('r',D['t']),tempo=True)) # l'immagine è ferma apposta, e la barra del canale che compare e sparisce la cambia due volte: con una foto ogni secondo e più sembra un video che va. Che il video non arrivi prima lo garantisce il server finto («goccia6»)
    if domanda is not None: r.append(Voce(f'{k}: '+('a 3 s si chiede se l\'HLS c\'è' if domanda else 'niente domanda sull\'HLS: il canale va'),bool(Q)==domanda,st))
    return r
def subito(D,k,f,lim): # si parte da [f] e basta: l'altro formato non si chiede mai
    L,Q=tappe(D['S']); st=corta5(D['S']); altro='hls' if f=='ts' else 'ts'
    return comuni(D,k,lim)+[Voce(f'{k}: la prima richiesta è {NOMI[f]}',L and L[0]['f']==f,st),Voce(f'{k}: {NOMI[altro]} non si chiede mai',not [q for q in L if q['f']==altro] and (not Q or (D.get('prima') or 0)>2.9),st)] # se a 3 secondi è ancora nero la domanda è giusta (è la regola): capita col primo canale su una TV simulata lenta. Il cambio no, mai
def torna(D,k,lim): # TS che parte da solo dopo, HLS muto: si va all'HLS, si torna al TS e lì si resta (due cambi, non di più)
    L,_=tappe(D['S']); st=corta5(D['S']); c=cambi(L)
    return comuni(D,k,lim)+[Voce(f'{k}: finisce sul TS',L and L[-1]['f']=='ts',st),Voce(f'{k}: una prova dell\'HLS e basta',len(c)<=2,(c,st))]
def uscita(S,k,tH,durata): # Home a [tH] secondi, con lo schermo ancora nero: da lì più niente
    dopo=[(e['che'],e['t'],e['come']) for e in S if e['che'] in ('ts','lista','pezzo') and e['t']>tH+1.2]; aperti={e['come']:e['t'] for e in S if e['che']=='+'}; chiusi={e['come']:e['t'] for e in S if e['che']=='-'}
    return [Voce(f'{k}: la scena è vera (Home fra 3,3 e 4,9 s, con il canale aperto)',3.3<=tH<=4.9 and bool(aperti),(tH,corta5(S)),tempo=True),
            Voce(f'{k}: dopo Home nessuna richiesta al fornitore per {durata} s',not dopo,dopo[:8]),
            Voce(f'{k}: il collegamento si chiude entro 5 s da Home',all(q in chiusi and chiusi[q]<=tH+5 for q in aperti),(aperti,chiusi))]
def fitti(c,finestra=20): return max([len([y for y in c if x<=y<x+finestra]) for x in c] or [0]) # al massimo quanti cambi in [finestra] secondi
def morti(N,V,k,conta,scritta,margine=8): # tutti e due i formati morti. N = app nuova, V = quella di prima dei 5 secondi: {S, scr: quando esce la scritta che ferma il canale (None = mai), durata}
    # con due 404 l'app di prima ne faceva già 3 in 12 secondi, e poi usciva la scritta (giro 52522544491): quella nuova non ne deve fare di più
    L,_=tappe(N['S']); c=cambi(L); fv=fitti(cambi(tappe(V['S'])[0])); ric=lambda x:len([e for e in x['S'] if e['che'] in ('ts','lista')]); n,v=ric(N),ric(V); st=corta5(N['S'])
    r=[Voce(f'{k}: l\'app ci prova (ci sono richieste)',n>0,st),Voce(f'{k}: niente rimbalzi, al massimo {max(2,fv)} cambi di formato in 20 s',fitti(c)<=max(2,fv),(c[:12],st)),Voce(f'{k}: mai due collegamenti insieme',insieme5(N['S'])<=1,st),
       Voce(f'{k}: al massimo 4 cambi di formato ogni 2 minuti',len(c)<=4*max(1,N['durata']/120),(len(c),c[:12]))]
    if conta: r.append(Voce(f'{k}: richieste come prima ({v} in {V["durata"]:.0f} s con l\'app di prima, al massimo un terzo in più)',n<=v*1.34+4,(n,v)))
    if scritta:
        if V['scr'] is None: r.append(Voce(f'{k}: la scena è vera (con l\'app di prima la scritta esce)',False,V['durata']))
        else: r.append(Voce(f'{k}: la scritta esce come prima o prima di prima ({V["scr"]} s, più {margine} di lettura dello schermo)',N['scr'] is not None and N['scr']<=V['scr']+margine,(N['scr'],V['scr'])))
    else: r.append(Voce(f'{k}: nessuna scritta che ferma il canale, come prima',N['scr'] is None or V['scr'] is not None,(N['scr'],V['scr'])))
    return r
