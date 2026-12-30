# 4.1.25 «Film stabili» (x.film): un film che arriva piu piano di quanto si guarda (0,8 secondi di film al secondo, vedi finto.mjs CASI=lento).
# Spenta: tanti blocchi corti, come nella 4.1.24. Accesa: una pausa sola con la percentuale a video, poi il film va. Nella riga del blocco
# i Mbps ricevuti e quelli che servivano.
src=open('prova/cadute.py').read(); exec(src[:src.index("for nm in ('mt+t'")])
def righe(): # righe del diario dei blocchi arrivate al pannello finto
    r=[]
    for x in re.findall(r'\{[^{}]*"problem":"block"[^{}]*\}',open('srv.log').read()):
        try: r.append(json.loads(x))
        except Exception: pass
    return r
def detto(): # la voce come la dice l'app al pannello
    m=re.findall(r'x\.film\\?":\\?"(\w+)',open('srv.log').read()); return m[-1] if m else ''
def giro(nm,x,sec=240):
    start(x); back(); home(); ok(tap('film',6),nm+': si apre Film',txt()[:20]); tap('Azione Pura (2024)',5); t=txt()
    tap('Guarda',9) if 'Guarda' in t else tap("Dall'inizio",9) # la seconda volta c'è «Riprendi da…»: si riparte dall'inizio, così i due giri sono uguali
    r0=len(righe()); t0=time.time(); scritta=0; k=[]; pc=[]
    while time.time()-t0<sec:
        # l'avviso della scorta si riconosce dalla foto (il testo cambia due volte al secondo e il lettore dello schermo non lo prende):
        # riquadro scuro al centro mentre sopra o sotto si vede ancora il film (giallo della mira)
        d,g=moving('lento-'+nm); k.append(int(d>1))
        if len(g)>=32*18:
            centro=[g[r*32+c] for r in (8,9) for c in range(10,22)]; film=max(g[2*32+12],g[15*32+12])
            if max(centro)<130 and film>150: scritta+=1; pc.append(max(centro))
        time.sleep(2)
    shot('lento-fine-'+nm); fine=cur()
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',2)
    home(); time.sleep(80); home(); time.sleep(15) # le righe partono con il battito, o dopo un minuto
    R=righe()[r0:]; print('  ',nm,'voce',detto(),'schermo',fine,'movimento',''.join(map(str,k)),'scritta',scritta,pc[:12]); print('   righe',json.dumps(R)[:1500])
    ok('Player' in fine,nm+': alla fine si e ancora nel lettore di casa (niente VLC, niente uscita)',fine); ok(not crash(),nm+': nessuna chiusura',sh('logcat -d -b crash')[:1500])
    return R,k,scritta,pc
O1=dict(O['mt']); O2=dict(O['mt'],**{'x.film':'on'})
A,ka,sa,_=giro('spenta',O1)
ok(detto()=='off','spenta: l app dice al pannello che la voce e spenta',detto()); ok(sa==0,'spenta: nessuna scritta della scorta',sa)
ok(len(A)>=3,'spenta: tanti blocchi, come nella 4.1.24 (controprova del banco)',len(A))
ok(any(r.get('br',0)>r.get('bw',0)>0 for r in A),'spenta: la misura c e lo stesso (Mbps ricevuti meno di quelli che servivano)',[(r.get('bw'),r.get('br')) for r in A])
ok(not any(r.get('film') for r in A),'spenta: le righe non dicono «film stabili»',A[:2])
B,kb,sb,pc=giro('accesa',O2)
ok(detto()=='on','accesa: l app dice al pannello che la voce e accesa',detto()); ok(sb>=2,'accesa: a video l avviso della scorta (riquadro sopra il film)',sb)
ok(1<=len(B)<=2,'accesa: una pausa sola (al massimo due)',len(B)); ok(len(B)<len(A),'accesa: meno blocchi che spenta',(len(B),len(A)))
F=[r for r in B if r.get('film')]; ok(len(F)>=1,'accesa: la riga dice «film stabili»',B[:2])
q=[r['bw']/r['br'] for r in F if r.get('br',0)>0 and r.get('bw',0)>0]; ok(len(q)>=1 and all(0.6<=x<=0.95 for x in q),'accesa: misura giusta (il film arrivava a 0,8)',q)
ok(sum(kb[-12:])>=11,'accesa: nell ultimo tratto il film non si ferma piu',''.join(map(str,kb)))
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
