# 4.1.38 «Film e serie si riparano da soli» (il titolare: «combattere gli errori anche sui film», «deve sempre risolvere il pannello»).
#  1. il server rifiuta sempre il film (453): l'app passa da sola all'altra copia dello stesso film, mai al film con lo stesso titolo di un altro anno;
#  2. il server dice «già in uso» (403) per i primi secondi: si riapre lo stesso film, senza messaggi;
#  3. nessuna copia: al cliente si dice che il titolo non è disponibile;
#  4. un episodio rifiutato: lo stesso episodio dall'altra copia della serie;
#  5. il film si ferma mentre si guarda: il pannello cambia un'impostazione e l'app riapre una volta, dallo stesso minuto; poi passa a VLC;
#  6. il pannello spegne «altra copia» con un numero (film.copy = 0): nessun aggiornamento dell'app.
# Controprova con la 4.1.36: il film del punto 1 non parte mai.
exec(open('prova/comuni27.py').read())
CFG={**MT,'preview':'off'}
def guarda(t,dove='film'): # dalla Home al film: da qui conta il tempo
    for _ in range(4):
        if 'Home' in cur(): break
        key('KEYCODE_BACK',2)
    if 'Home' not in cur(): home()
    tap(dove,6); a=nap(); tap(t,5)
    if dove=='series': tap('Episodio 2',0.3,True)
    else: tap(next((x for x in txt() if x.startswith(('Guarda','Riprendi','Rivedi'))),'Guarda'),0.3)
    return a,time.time()
def ap(a): return [(q[0],q[2]) for q in dalog(a)]
def esci(): back(); key('KEYCODE_BACK',2)
def batt(l0,k): # il valore più grande di [k] nei battiti dopo il punto [l0]
    m=[0]
    for x in log()[l0:].splitlines():
        if x.startswith('/api/player/heartbeat'):
            try: m.append(json.loads(x.split(' ',1)[1]).get('stats',{}).get(k,0) or 0)
            except Exception: pass
    return max(m)
def fino(f,s,p=1):
    t=time.time()
    while time.time()-t<s:
        r=f()
        if r: return r
        time.sleep(p)
    return None
def cambia(**k): r=json.load(open('rc.json')); r.update(k); json.dump(r,open('rc.tmp','w')); os.replace('rc.tmp','rc.json')
def nostre(l0,t): return [x for x in righe27(l0,t) if x[0].startswith('impostazioni nuove del pannello')]
installa('nuova.apk',False); radice(); start(CFG); back()
a,t0=guarda('Rifiutato Uno (2011)'); t=partenza2(t0,60); o=ap(a); shot('rifiutato'); print('   rifiutato',o,'in',t,cur(),txt()[:8])
ok(t<25 and '132' in [q[0] for q in o],'film rifiutato: parte da solo con l\'altra copia',(t,o,txt()[:8])); ok('133' not in [q[0] for q in ap(0)],'mai il film con lo stesso titolo di un altro anno',o); ok(not brutto(),'nessun messaggio al cliente',brutto())
time.sleep(12); ok('Player' in cur() and partenza2(time.time(),15)<15,'e continua',cur()); esci()
a,t0=guarda('Rifiutato Uno (2011)'); t=partenza2(t0,40); o=ap(a); print('   seconda volta',o,'in',t); ok(t<20 and o and o[0][0]=='132','la seconda volta parte subito dalla copia che va',(t,o)); esci()
a,t0=guarda('Occupato Uno (2012)'); t=partenza2(t0,40); o=ap(a); print('   occupato',o,'in',t); ok(t<20 and {q[0] for q in o}=={'134'},'film con la linea ancora occupata: si riapre lo stesso, da solo',(t,o,txt()[:8])); esci()
a,t0=guarda('Assente Uno (2014)'); m=fino(lambda:[x for x in txt() if 'non è disponibile' in x],75); o=ap(a); shot('assente'); print('   assente dopo',round(time.time()-t0),'s',o,cur(),m); ok(m,'film che il server non dà: al cliente si dice chiaro',(cur(),txt()[:10])); ok({q[0] for q in o}=={'136'},'e non si apre un altro film',o); esci()
a,t0=guarda('Serie Doppia (2015)','series'); t=partenza2(t0,60); o=ap(a); shot('episodio'); print('   episodio',o,'in',t,txt()[:8]); ok(t<30 and '932' in [q[0] for q in o] and '931' not in [q[0] for q in o],'episodio rifiutato: lo stesso episodio dall\'altra copia',(t,o,txt()[:8])); esci()
# il pannello, mentre il film è fermo
a,t0=guarda('Fermo Uno (2013)'); t=partenza2(t0,40); ok(t<20,'il film parte',(t,ap(a),txt()[:8])); time.sleep(20); l0=len(log()); open('tace-135','w').close()
g=fino(lambda:batt(l0,'stuck'),75); print('   il battito dice fermo da',g,'s'); ok(g,'film fermo: il pannello lo sa',log()[l0:].count('heartbeat'))
b=nap(); cambia(**{'x.film':'on'}); rg=fino(lambda:nostre(l0,'Fermo Uno (2013)'),60); print('   righe',rg,ap(b)); ok(rg and len(rg)==1,'il pannello cambia, il film si riapre una volta',(rg,righe27(l0,'Fermo Uno (2013)')))
b=nap(); os.remove('tace-135'); t1=time.time(); t=partenza2(t1,60); o=ap(b); shot('ripreso'); print('   ripreso',o,'in',t); ok(t<60,'il film riprende',(t,txt()[:8],cur()))
dopo=[int(q[1][2:]) for q in ap(a) if q[1].startswith('da')]; ok(dopo and max(dopo)>=8,'dallo stesso minuto, non da capo',ap(a))
time.sleep(max(0,125-(time.time()-t1))); l1=len(log()); e=cur(); print('   dopo due minuti',e)
esci(); a,t0=guarda('Fermo Uno (2013)'); t=partenza2(t0,40); time.sleep(8); l1=len(log()); open('tace-135','w').close(); fino(lambda:batt(l1,'stuck'),75); cambia(**{'o.engMovie':'vlc'}); v=fino(lambda:'Vlc' in cur(),60); print('   motore',cur(),nostre(l1,'Fermo Uno (2013)')); ok(v,'il pannello sceglie VLC: il film passa a VLC da solo',(cur(),righe27(l1,'Fermo Uno (2013)')))
# (la misura di comuni27 guarda solo il lettore di casa: qui si confrontano le foto di VLC, che deve restare aperto e muoversi)
def vlcva(limite):
    t0=time.time(); si=0
    while time.time()-t0<limite:
        a=foto(ZONA) if 'Vlc' in cur() else None; time.sleep(1.2); b_=foto(ZONA) if 'Vlc' in cur() else None
        si=si+1 if a is not None and b_ is not None and not nero(a) and not nero(b_) and scarto(a,b_)>MUOVE else 0
        if si>=4: return round(time.time()-t0,1)
    return 999
os.remove('tace-135'); t=vlcva(60); shot('vlc'); print('   vlc riprende in',t,ap(a)); ok(t<60,'e riprende',(t,txt()[:8],cur())); esci()
# un numero dal pannello, senza aggiornare l'app
json.dump({'v':7,'r':{'film.copy':0}},open('regs.json','w')); start(CFG); back(); time.sleep(25)
a,t0=guarda('Rifiutato Uno (2011)'); m=fino(lambda:[x for x in txt() if 'non è disponibile' in x],75); o=ap(a); print('   senza copie',o,m); ok({q[0] for q in o}=={'131'} and m,'«altra copia» spenta dal pannello, senza aggiornare l\'app',(o,cur(),txt()[:10])); esci()
fine('film38')
