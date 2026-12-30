# CINQUE SECONDI DI NERO, scena 7: TS e HLS morti tutti e due. La regola nuova non deve peggiorare niente: il canale resta nero, l'app riprova
# come prima, senza rimbalzare da un formato all'altro ogni 5 secondi, e la scritta di oggi esce quando usciva prima o prima di allora. Per
# questo la stessa prova si fa due volte sulla stessa TV simulata: con l'app di prima della regola (p10.apk, il codice di 1cf5e0e) e con quella
# nuova, e si confrontano i numeri. Quattro casi (con PROFILO=no solo i due senza «x.vero», che lì non c'è):
#  - «Nero spento», muti tutti e due (rispondono e non mandano niente), senza «x.vero»: quando esce «Canale non disponibile»;
#  - lo stesso con «x.vero», come su tutte le TV dal 20 dicembre: due minuti, quante richieste e quanti cambi. Quella scritta qui non esce mai, né
#    prima né adesso; c'è la riga piccola «Il canale non risponde: riprovo da solo», che resta 4 secondi e mezzo e si può perdere: si scrive e basta;
#  - «Nero assente», 404 tutti e due, senza «x.vero»: quando esce la scritta;
#  - lo stesso con «x.vero»: un minuto, quante richieste e quanti cambi.
exec(open('prova/comuni5.py').read())
if not os.path.exists('p10.apk'): print('ERRORE manca p10.apk, l\'app di prima della regola'); sys.exit(1)
def morto(c,durata,ferma): # si apre e si guarda lo schermo di continuo per [durata] secondi; [ferma] = basta appena esce la scritta che ferma il canale
    n=N5[c]; p=trova(c); l0=len(log()); t0=tocca(p); scr=riga=altra=None
    while time.time()-t0<durata:
        a=time.time()-t0; t=txt()
        if scr is None and brutto(t): scr=round(a,1); print(f'   «{c}»: a {scr} s {brutto(t)}')
        if riga is None and any('non risponde' in q.lower() for q in t): riga=round(a,1); print(f'   «{c}»: a {riga} s {[q for q in t if "non risponde" in q.lower()]}')
        if altra is None and any('non risponde in questo momento' in q.lower() for q in t): altra=round(a,1)
        if ferma and (scr is not None or (app=='p10' and altra is not None)): break
        time.sleep(0.3)
    testo=log()[l0:]; v=re.findall(rf'^APRE {n}\.\S+ ([\d.]+)',testo,re.M); base=min([t0]+[float(x) for x in v[:1]]); # con due 404 l'app di prima finiva a volte con «Canale non disponibile» e a volte, se i rimedi finivano un attimo prima, con «Riprovo da solo tra poco» (giri 52547719607 e 52552410288):
    # per lei vale la prima delle due. Quella nuova deve dire sempre quella che ferma il canale
    d=dict(S=storia(testo,n,base),scr=scr or (altra if app=='p10' else None),riga=riga,durata=round(time.time()-t0,1)); L,_=tappe(d['S'])
    print(f'   «{c}», {d["durata"]} s: {len(chiesti(l0,n))} richieste del TS, {len(liste(l0,n))} della lista HLS, cambi di formato a {cambi(L)[:12]}; scritta {scr}; riga piccola {riga}; {corta5(d["S"])}')
    lista(); time.sleep(2); return d
CASI5=[('senza x.vero',False,[('muti tutti e due','Nero spento',190,True),('404 tutti e due','Nero assente',60,True)])]+([] if Q in ('no','nop') else [('con x.vero',True,[('muti tutti e due','Nero spento',120,False),('404 tutti e due','Nero assente',60,False)])])
X={}
for app in ('p10','nuova'):
    radice(); installa(app+'.apk',False); radice(); sh('logcat -c'); pannello(); print('   ===',app,'versione',ver(),'; profilo',Q)
    for come,vero,casi in CASI5:
        rc=prof5(preview='off'); rc.pop('x.vero',None); avvia5({**rc,**({'x.vero':'on'} if vero else {})})
        for nome,c,durata,ferma in casi:
            if app=='nuova' and ferma and X[('p10',come,nome)]['scr']: durata=X[('p10',come,nome)]['scr']+20 # la scritta deve uscire entro il tempo di prima
            X[(app,come,nome)]=morto(c,durata,ferma)
for come,vero,casi in CASI5:
    for nome,c,durata,ferma in casi:
        V,N=X[('p10',come,nome)],X[('nuova',come,nome)]; k=f'scena 7, {nome}, {come}'
        for v in morti(N,V,k,conta=not ferma,scritta=ferma): ok(v.bene,v.nome,v.dati)
        if vero: nota(N['riga'] is None or V['riga'] is None or N['riga']<=V['riga']+8,f'{k}: la riga piccola «riprovo da solo» non esce dopo di prima',(N['riga'],V['riga']))
        misura29(k,**{'scritta (prima, adesso)':(V['scr'],N['scr']),'riga piccola':(V['riga'],N['riga']),'richieste':tuple(len([e for e in q['S'] if e['che'] in ('ts','lista')]) for q in (V,N)),'secondi':(V['durata'],N['durata']),'cambi di formato':tuple(len(cambi(tappe(q['S'])[0])) for q in (V,N))})
chiudi29('nero5due')
