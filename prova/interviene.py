# T. LE IMPOSTAZIONI DAL PANNELLO DURANTE LA VISIONE (4.1.29; il titolare: «se il pannello capisce che anche durante la visione il cliente ha
# blocchi rotella che gira o altro può intervenire anche durante la visione»). Il pannello finto le cambia a canale aperto (rc.json):
#  1. il canale va: l'app le riceve e non tocca niente, nessuna riapertura, l'immagine continua;
#  2. il canale è fermo (il server tace, collegamento aperto): il battito dice da quanti secondi, e quando le impostazioni nuove arrivano il
#     canale si riapre UNA volta con quelle (una riga sola, «impostazioni nuove del pannello · riaperto»); un altro cambio subito dopo, a canale
#     ancora fermo, non riapre di nuovo (al massimo una volta ogni due minuti). Tace anche l'HLS, se no il canale ripartiva di lì. E con un server
#     che tace i collegamenti non sono mai due insieme.
# A schermo intero con il lettore di PROFILO (mt, vlc) e, con mt, anche nel riquadro. Il canale fermo lo riapre anche l'app con le regole di
# sempre: per questo si contano le righe, e la riapertura delle impostazioni si riconosce dal momento (entro 3 secondi dal battito che le ha
# portate). Controprova con la 4.1.24: a canale fermo le impostazioni nuove aspettano il canale dopo.
exec(open('prova/comuni29.py').read())
RIGA='impostazioni nuove del pannello'
def nostre(l0,c): return [x for x in righe29(l0,c) if x[0].startswith(RIGA)]
def cambia(rc,**k): # il pannello salva impostazioni nuove: arrivano con la risposta del prossimo battito
    r={**rc,**k}; json.dump(r,open('rc.tmp','w')); os.replace('rc.tmp','rc.json'); return r
def ricevute(l0,v0): # il primo battito che dice di avere una configurazione diversa da [v0]
    return next((e for e in ev29(l0,'BATT') if e['rcv'] and e['rcv']!=v0),None)
def tace(n,si): open(f'tace-{n}','w').close() if si else (os.path.exists(f'tace-{n}') and os.remove(f'tace-{n}'))
def giro(dove,rc,W):
    riq=dove=='anteprima'; regole(VIVI,dove); start(rc); z=zona() if riq else ZONA
    # --- 1. il canale va
    guardo('Canale Vivo',f'{dove}, il canale va',z); time.sleep(12); l0=len(log()); v0=next(e['rcv'] for e in reversed(ev29()) if e['che']=='BATT'); t0=time.time(); r1=cambia(rc,**{'p.buffer':'stable'}); e=fino(lambda:ricevute(l0,v0),60); td=round(e['t']-t0,1) if e else None
    ok(e,f'{dove}, il canale va: l\'app riceve le impostazioni nuove',ev29(l0,'BATT')[-3:]); k=[int(simuove(z)) for _ in range(12)]; time.sleep(25); ap=tocchi(l0,50); ok(not ap and not colleg(l0),f'{dove}, il canale va: non si riapre niente',(colleg(l0),ap)); ok(sum(k)>=11,f'{dove}, il canale va: l\'immagine continua',k); ok(not nostre(l0,'Canale Vivo'),f'{dove}, il canale va: nessuna riga di intervento',nostre(l0,'Canale Vivo'))
    misura29(f'{dove}, il canale va',**{'impostazioni ricevute dopo':td,'riaperture':len([x for x in colleg(l0) if x[1]=='+']),'foto in movimento':f'{sum(k)} su {len(k)}'})
    # --- 2. il canale è fermo (un altro canale, aperto con le impostazioni di adesso)
    if not riq: back(); time.sleep(2)
    p=trova('Canale Secondo'); l1=len(log()); t1=tocca(p); t=muove(t1,45,z); ok(t<999,f'{dove}, canale fermo: prima si vede',(cur(),scritte())); fino(lambda:visioni(l1),30); time.sleep(15); v1=next(e['rcv'] for e in reversed(ev29()) if e['che']=='BATT')
    l2=len(log()); tace(501,True); t2=time.time(); g=fino(lambda:next((e for e in ev29(l2,'BATT') if e['stuck']>0),None),14 if riq else 75,0.1); tg=round(g['t']-t2,1) if g else None; r2=cambia(r1,**{'p.buffer':'balanced','p.start':'5'}); tcam=time.time()
    # il riquadro nel battito non manda le statistiche del lettore: lì i secondi di fermo non ci sono, e le impostazioni si cambiano dopo 14 secondi
    if not riq: ok(g,f'{dove}, canale fermo: il battito dice da quanti secondi è fermo',ev29(l2,'BATT')[-3:])
    x=fino(lambda:ricevute(l2,v1),60,0.1); n1=fino(lambda:nostre(l2,'Canale Secondo'),45); trx=round(x['t']-t2,1) if x else None
    print(f'   {dove}: server muto da 0 s (TS e HLS); il battito dice «fermo» (stuck {g["stuck"] if g else "-"}) dopo {tg} s; configurazione nuova confermata dal battito dopo {trx} s; richieste al fornitore {[round(q-t2,1) for q in tocchi(l2,501)]}; righe {nostre(l2,"Canale Secondo")}')
    ok(len(n1 or [])==1,f'{dove}, canale fermo: riaperto una volta con le impostazioni nuove',(nostre(l2,'Canale Secondo'),righe29(l2)[-5:])); ok(n1 and 'scorta' in n1[0][2],f'{dove}, canale fermo: la riga dice che cosa è cambiato',n1); ok([q for q in tocchi(l2,501) if q>tcam],f'{dove}, canale fermo: il canale è stato richiesto al fornitore',[round(q-t2,1) for q in tocchi(l2,501)])
    # --- un altro cambio subito dopo, a canale ancora fermo. La regola è «al massimo una volta ogni due minuti»: si guarda fino a un attimo prima.
    # Nel riquadro si guarda meno a lungo, perché dopo due minuti senza video si ferma lui con la sua scritta (regola di prima)
    o=orari29(l2,RIGA,'Canale Secondo'); t3=o[0] if o else time.time(); lim=t2+106 if riq else t3+114; l3=len(log()); cambia(r2,**{'p.start':'7'})
    y=fino(lambda:ev29(l3,'BATT'),max(5,lim-6-time.time())); ok(y,f'{dove}, secondo cambio: il pannello lo consegna (con la risposta al battito) a canale ancora fermo',ev29(l2,'BATT')[-3:]); time.sleep(max(0,lim-time.time())); fermo=not simuove(z); o=orari29(l2,RIGA,'Canale Secondo'); fin=round(time.time()-t3)
    ok(fermo,f'{dove}, secondo cambio: il canale è davvero ancora fermo'); ok(len(o)==1,f'{dove}, secondo cambio a canale ancora fermo: per {fin} secondi non si riapre di nuovo',[round(q-t3,1) for q in o]); ok(insieme(l1)<=1,f'{dove}: mai due collegamenti insieme',colleg(l1))
    l4=len(log()); tace(501,False); t4=time.time(); t=muove(t4,75,z); ok(t<999,f'{dove}: il server riprende e il canale si vede',(cur(),scritte())); ok(W in cur(),f'{dove}: si resta dove si era',cur()); time.sleep(25); o=orari29(l2,RIGA,'Canale Secondo')
    # se il canale è ancora fermo quando i due minuti finiscono, le impostazioni arrivate da poco si possono usare: è la regola, non un errore
    ok(1<=len(o)<=2 and all(b-a>=119 for a,b in zip(o,o[1:])),f'{dove}: mai due riaperture a meno di due minuti',[round(q-t3,1) for q in o])
    misura29(f'{dove}, canale fermo',**{'il battito dice «fermo» dopo':tg,'configurazione confermata dopo':trx,'riaperto per le impostazioni dopo':round(t3-t2,1) if o else None,'altre riaperture, dalla prima':[round(q-t3,1) for q in o[1:]] or 'nessuna','collegamenti insieme al massimo':insieme(l1),'server ripreso, in onda dopo':t}); back(); time.sleep(3)
prepara()
giro('VLC' if Q=='vlc' else 'schermo intero',prof(preview='off'),'Vlc' if Q=='vlc' else 'Player')
if Q!='vlc': giro('anteprima',prof(preview='click'),'Live')
chiudi29('interviene')
