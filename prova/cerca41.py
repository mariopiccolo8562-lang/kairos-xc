# R. LA SCHERMATA DI RICERCA (4.1.40, qui vista intera): parole in qualunque ordine, senza accenti, parola scritta male, titoli suggeriti, Invio che non apre
# niente, niente adulti, e il risultato scelto che si apre davvero.
exec(open('prova/comuni27.py').read())
def scrivi(t):
    q=next((a for a in nodes() if a[1]=='query'),None)
    if not q: print('   niente casella',cur(),txt()[:20]); return
    sh(f"input tap {(q[2][0]+q[2][2])//2} {(q[2][1]+q[2][3])//2}"); time.sleep(1.5); sh('input keyevent KEYCODE_MOVE_END; input keyevent '+' '.join(['KEYCODE_DEL']*40)); time.sleep(1); sh('input text '+t.replace(' ','%s')); time.sleep(5)
def esiti(): return [a[0] for a in nodes() if a[0] and a[1]!='query']
def casella(): return next((a[0] for a in nodes() if a[1]=='query'),'')
radice(); regole({2:{'ts':'vivo','hls':'ok'}}); installa('nuova.apk',False); radice(); start(MT); home()
t=[a[1] for a in nodes()]; c=next((x for x in ('search','cerca') if x in t),'Cerca'); tap(c,5); ok('Search' in cur(),'si apre la ricerca',(cur(),t[:40])); shot('ricerca')
scrivi('anelli signore'); t=esiti(); shot('ordine'); ok('Il Signore degli Anelli (2001)' in t and 'Anelli di Fumo (2019)' not in t,'parole in un altro ordine',t)
scrivi('citta'); t=esiti(); ok('Città Violenta (1970)' in t,'senza accenti',t)
scrivi('anellli'); t=esiti(); shot('male'); ok(any('Anelli' in x for x in t) and any('simili' in x for x in t),'parola scritta male: i più simili, e lo dice',t)
scrivi('due canale'); t=esiti(); ok('Canale Due' in t,'canali: parole in un altro ordine',t)
scrivi('riservato'); t=esiti(); ok(not leak(t),'niente adulti nei risultati',t) if 'leak' in globals() else ok(not any('Film Riservato' in x for x in t),'niente adulti nei risultati',t)
scrivi('zzzqqq'); t=esiti(); ok(any('Nessun risultato' in x for x in t),'niente trovato: lo dice',t)
scrivi('anelli'); t=nodes(); sug=[a for a in t if a[0].startswith('Anelli di Fumo') or a[0].startswith('Il Signore')]; print('   righe',[(a[0],a[1],a[2]) for a in t if a[0]])
key('KEYCODE_ENTER',4); ok('Search' in cur(),'Invio non apre il primo risultato',cur()); ok(casella()=='anelli','dopo Invio la scritta è la stessa',casella())
if sug: b=min(sug,key=lambda a:a[2][1])[2]; sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(5); shot('suggerito'); ok('Search' in cur() and len(casella())>6,'il titolo suggerito completa la scritta e non apre niente',(cur(),casella()))
else: ok(False,'ci sono i titoli suggeriti')
scrivi('canale due'); key('KEYCODE_ENTER',4); r=[a for a in nodes() if a[0]=='Canale Due' and a[1]!='query']; print('   ',[(a[1],a[2]) for a in r]); b=max(r,key=lambda a:a[2][1])[2] if r else None
if b: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(12); s,k=guarda(10); shot('canale'); ok('Search' not in cur(),'il canale scelto si apre',cur()); print('   in movimento',s,k,cur())
else: ok(False,'il canale è nei risultati')
fine('cerca41')
