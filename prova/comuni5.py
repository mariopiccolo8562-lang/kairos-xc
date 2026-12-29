# attrezzi delle scene «cinque secondi di nero» (nero5, nero5ante, nero5due, nero5scorta, nero5casi), sopra quelli di comuni29.py. I giudizi stanno in
# giudizi5.py. I secondi partono dal tasto OK: sulla TV simulata è un tocco sulla riga del canale, che per l'app è la stessa cosa. Se la prima
# richiesta arriva al server prima che il comando del tocco sia tornato indietro (0,1-0,4 secondi, misurato), si parte da quella: mai a
# favore dell'app. L'immagine è «vista» quando si muove e continua (partenza2 di comuni27.py): la prima immagine ferma non basta.
exec(open('prova/comuni29.py').read())
exec(open('prova/giudizi5.py').read())
# PROFILO: mt, mxp, no (lettore normale, senza profilo), mtm = MirkoTeam Medio (5 secondi di scorta prima di partire), mtp = MirkoTeam Piano
# (8 secondi e canali al massimo in HD, che è la voce «mt+l» di opzioni.json)
def prof5(q=None,**k):
    q=q or Q; return {**O[{'mtm':'mtm','mtp':'mt+l'}[q]],'x.vero':'on',**k} if q in ('mtm','mtp') else prof(q,**k)
N5={'Canale Vivo':50,'Nero uno':601,'Nero due':602,'Nero tre':603,'Nero quattro':604,'Nero coda':605,'Nero grosso':606,'Nero goccia':607,'Nero lungo':608,'Nero tardi':609,'Nero solo':610,'Nero doppio':611,
    'Nero ritorna':612,'Nero cambia':613,'Nero esce':614,'Nero allarga':615,'Nero spento':616,'Nero assente':617,'Nero scorta':618,'Nero riserva':619,
    'Nero pieno':620,'Nero piano':621,'Nero lento':622,'Nero linea':623,'Nero vieta':624,'Nero manca':625,'Nero rifiuta':626,'Nero conta':627}
R5={50:{'ts':'vivo','hls':'ok'},
    601:{'ts':'muto','hls':'ok'},            # 1. il TS accetta e non manda niente, l'HLS va
    602:{'ts':'vivo','hls':'muto'},          # 2. l'HLS scelto dal pannello non risponde, il TS va
    603:{'ts':'vivo','hls':'404'},           # 3. l'HLS scelto non c'è, il TS va
    604:{'ts':'muto','hls':'ok','uno':0},    # 4. linea da un collegamento solo: finché il TS nero è aperto l'HLS dice «occupato»
    605:{'ts':'muto','hls':'ok','uno':3},    # 4 bis. come sopra, e il server conta il TS per altri 3 secondi dopo che si è chiuso
    606:{'ts':'grosso6','hls':'ok'},         # 5. TS lento con i dati che arrivano: schermo nero, immagine fra 6 e 7 secondi
    607:{'ts':'goccia6','hls':'ok'},         # 5 bis. TS lento: la prima immagine c'è e resta ferma, il video va dopo 6 secondi
    608:{'ts':'grosso14','hls':'ok'},        # 5 ter. i dati arrivano ma l'immagine sarebbe a 14 secondi: si aspettano due secondi in più, non di più
    # «parte da solo»: 7 secondi, non 8. Con MirkoTeam l'app chiude un server che tace da 8 secondi e lo riapre (era così anche prima della regola): a 8 secondi
    # giusti si giocava sul filo, e a volte il canale ripartiva da capo tre volte (giro 52522544491: 33,6 secondi con l'app nuova, 8,6 con quella di prima)
    609:{'ts':'tardi7','hls':'ok'},          # 6. il TS tace e parte da solo a 7 secondi; l'HLS va
    610:{'ts':'tardi7','hls':'404'},         # 6 bis. lo stesso, ma l'HLS non c'è: il TS non si tocca
    611:{'ts':'tardi7','hls':'muto'},        # 6 ter. lo stesso, ma l'HLS non risponde
    612:{'ts':'muto','hls':'ok'},613:{'ts':'vivo','hls':'muto'}, # 8. ci si torna dopo un altro canale (613: partendo dall'HLS)
    614:{'ts':'muto','hls':'ok'},            # 12. Home a 4 secondi di nero
    615:{'ts':'muto','hls':'ok'},            # 9. aperto in anteprima e allargato a 2 secondi
    616:{'ts':'muto','hls':'muto'},617:{'ts':'404','hls':'404'}, # 7. morti tutti e due
    618:{'ts':'filo2','hls':'ok'},619:{'ts':'grosso8','hls':'ok'}, # 11. TS buono con la scorta lunga; e con la prima immagine che tarda
    # i casi difficili trovati dalle due revisioni della regola (nero5casi)
    620:{'ts':'tardi7','hls':'458'},         # il TS tace e parte da solo a 7 secondi; l'HLS su questa linea dice sempre «occupato»
    621:{'ts':'muto','hls':'pigro6'},        # TS nero; l'HLS va, ma ci mette 6 secondi a mandare il primo pezzo
    622:{'ts':'muto','hls':'pigro7'},        # HLS scelto dal pannello, buono ma lento (7 secondi); il TS è nero
    623:{'ts':'muto','hls':'ok'},            # si impara l'HLS, e quando ci si torna la linea è ancora occupata per 6 secondi
    624:{'ts':'tardi7','hls':'403'},         # il TS tace e parte da solo a 7 secondi; l'HLS è vietato
    625:{'ts':'404','hls':'ok'},             # il TS non c'è, l'HLS va
    626:{'ts':'vivo','hls':'458'},           # HLS scelto dal pannello che dice sempre «occupato»; il TS va
    627:{'ts':'muto','hls':'ok','uno':8}}    # linea da un collegamento, e il server conta il TS chiuso per altri 8 secondi
RC5=[None]; ZP=[None]
def trova(c): # qui la lista ha quasi trenta canali: quella di comuni27 si fermava dopo quattro scorrimenti e un canale in fondo, o in cima, non lo trovava più. Si scorre finché la lista si muove
    for giro in ('800 300','300 800'):
        prima=None
        for _ in range(25):
            a=nodes(); b=next((q[2] for q in a if q[0]==c and q[1]=='name'),None)
            if b: return (b[0]+b[2])//2,(b[1]+b[3])//2
            v=[q[0] for q in a if q[1]=='name']
            if v==prima: break
            prima=v; y=giro.split(); sh(f'input swipe 900 {y[0]} 900 {y[1]} 400'); time.sleep(1.2)
    print('   NON TROVO',c,'in',txt()[:40]); return None
def avvia5(rc): # l'app riparte con queste impostazioni e si sta nella lista dei canali: in memoria non resta niente
    RC5[0]=rc; start(rc); regole(R5,'nero5')
def riquadro(): # dove guardare nell'anteprima; si misura con un canale buono, e il riquadro resta aperto
    p=trova('Canale Vivo'); tocca(p); time.sleep(7); ZP[0]=zona(); ok(ZP[0],'il riquadro dell\'anteprima c\'è',txt()[:20]); print('   riquadro',ZP[0])
def partenza5(t0,limite,z=ZONA): # come partenza2 di comuni27, e in più dice quando lo schermo ha smesso di essere nero, anche con l'immagine ancora ferma: (si muove, non è più nero). Quale
    # schermata è davanti si chiede ogni sei foto e non a ogni foto: è una domanda pesante, e rallentava la TV simulata proprio mentre si misura
    global PASSO
    l=[]; r=None; i=0; dentro=False
    while r is None and time.time()-t0<limite:
        if not dentro or i%6==0: w=cur(); dentro='Player' in w or ('Live' in w and z!=ZONA)
        i+=1; t=time.time()-t0; q=foto(z)
        if q is not None and dentro: l.append((t,q))
        PASSO=round((time.time()-t0-l[0][0])/len(l),1) if l else 0.5; r=conta2(l); time.sleep(0.1)
    p=next((round(a[0],1) for a,b in zip(l,l[1:]+l[-1:]) if not nero(a[1]) and not nero(b[1])),None)
    if p is not None and (r is None or r-p>1.5): # l'immagine c'è ma non si muove: si scrive che cosa si è visto, e se è l'uscita dell'audio della TV simulata che è ferma (il video segue l'audio)
        print('   immagine ferma da',p,'· scarti',' '.join(f'{a[0]:.1f}:'+('nero' if nero(a[1]) else f'{scarto(a[1],b[1]):.1f}') for a,b in zip(l,l[1:]))[:400])
        print('   carico',sh('cat /proc/loadavg').strip(),'·',' · '.join(re.sub(r'\s+',' ',x) for x in sh('dumpsys media.audio_flinger | grep -iE "blocked in write|delayed writes|total writes|last write"').splitlines()[:6])[:300])
    return (999 if r is None else r),p
def apri5(c,limite,z=ZONA,allarga=0,tieni=7,lettore=None):
    n=N5[c]; p=trova(c)
    if not p: return dict(t=999,S=[],msg=['canale non trovato nella lista'],w=False,dove=cur(),s=0,k=1,tol=0,passo=0)
    l0=len(log()); t0=tocca(p); t2=None
    if allarga: time.sleep(max(0,allarga-(time.time()-t0)-0.1)); t2=round(tocca(p)-t0,1)
    t,p=partenza5(t0,limite,z); pa=PASSO; s,k=guarda(tieni,z) if t<999 else (0,1); m=scritte(); w=cur(); testo=log()[l0:]
    v=re.findall(rf'^APRE {n}\.\S+ ([\d.]+)',testo,re.M); base=min([t0]+[float(x) for x in v[:1]]); t=t if t==999 else round(t+t0-base,1); p=None if p is None else round(p+t0-base,1)
    D=dict(t=t,prima=p,S=storia(testo,n,base),msg=m,w=(lettore or ('Live' if z!=ZONA else 'Player')) in w,dove=w,s=s,k=k,tol=max(0,round(pa-1,1)),passo=pa,t2=t2)
    print(f'   «{c}»: schermo nero fino a {p if p is not None else "MAI"} s, immagine che si muove dopo {t if t<999 else "MAI"} s; {corta5(D["S"])}'+(f'; allargato a {t2} s' if t2 else '')+f'; una foto ogni {pa} s'+(f'; messaggi {m}' if m else '')); return D
def fai(k,c,giudizio,limite=45,severo=True,**a): # una scena: si apre, si giudica ([severo] falso = si scrive soltanto, non fa fallire). Se è solo fuori tempo si rifà una volta con l'app riaperta (la memoria del formato buono falserebbe la seconda)
    for giro in (1,2):
        D=apri5(c,limite,**a); V=giudizio(D,k); no=[v for v in V if not v.bene]
        if severo and giro==1 and no and all(v.tempo for v in no) and not CONTRO:
            nota(False,f'{k}: fuori tempo, si riapre l\'app e si rifà una volta (se è la TV simulata che si è fermata la volta dopo va)',[(v.nome,v.dati) for v in no][:3]); lista(); avvia5(RC5[0]); continue
        break
    if no: shot(re.sub(r'\W+','-',k)[:60])
    for v in V: (ok if severo else nota)(v.bene,v.nome,v.dati)
    misura29(k,**{'prima immagine':f'{D["prima"]} s' if D.get('prima') is not None else 'MAI','si muove da':f'{D["t"]} s' if D['t']<999 else 'MAI','richieste':corta5(D['S'])}); lista(); return D
def esce5(k,c,z=ZONA,durata=45): # Home a circa 4 secondi di nero: il comando del tasto ci mette qualche decimo ad arrivare
    for giro in (1,2):
        n=N5[c]; p=trova(c); l0=len(log()); t0=tocca(p); fino(lambda:tocchi(l0,n),5,0.1); v=tocchi(l0,n); base=min([t0]+v[:1]); time.sleep(max(0,base+3.6-time.time())); sh('input keyevent KEYCODE_HOME'); tH=round(time.time()-base,1)
        time.sleep(durata); S=storia(log()[l0:],n,base); V=uscita(S,k,tH,durata); no=[v for v in V if not v.bene]; print(f'   «{c}»: Home a {tH} s; {corta5(S)}')
        if giro==1 and no and all(v.tempo for v in no) and not CONTRO: nota(False,f'{k}: Home fuori tempo, si rifà una volta',no[0].dati); avvia5(RC5[0]); continue
        break
    for v in V: ok(v.bene,v.nome,v.dati)
    ok(P not in davanti(),f'{k}: l\'app non torna davanti da sola',davanti()); misura29(k,**{'Home a':f'{tH} s','richieste':corta5(S)}); avvia5(RC5[0])
def righe5(l0,quali): # le righe arrivate al pannello: per ogni canale cambiato di formato il motivo c'è, e mai «non risolto»
    fatta=lambda c:[r for r in righe29(l0,c) if r[1]=='applicato' and ('altro formato' in r[0] or 'formato alternativo' in r[0])]
    fino(lambda:all(fatta(c) for c in quali),75,3)
    for c in quali:
        r=righe29(l0,c); print(f'   righe «{c}»:',[x[:3] for x in r]); ok(not [x for x in r if x[1]=='non risolto'],f'righe {c}: mai «non risolto», il canale si è visto',r); nota(fatta(c),f'righe {c}: il pannello sa del cambio di formato e perché',r)
