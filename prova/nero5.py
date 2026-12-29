# CINQUE SECONDI DI NERO, a schermo intero (29 dicembre 2026; il titolare: «se il cliente apre un canale non aspetta 10 secondi, cambia prima il
# canale… meglio 4/5 secondi e poi se il canale va bene tiene il nuovo ts o hls»). La regola è scritta in cima a giudizi5.py, i canali in
# comuni5.py. I numeri fra parentesi sono i secondi attesi dal conto fatto al computer con il codice della regola, e prima della regola:
#  scena 1  TS che accetta e non manda niente, HLS buono: immagine entro 9 s (7,5; prima 27-29)
#  scena 2  HLS scelto dal pannello che non risponde, TS buono: entro 9 s (7,5; prima 17-19)
#  scena 3  HLS scelto che dà 404, TS buono: subito, entro 5 s (2,8)
#  scena 4  TS nero su una linea da un collegamento solo, HLS buono: entro 9 s (7,5), mai due insieme, il TS si chiude prima di
#           chiedere l'HLS e il server non dice mai «occupato», mai «Collegamento rifiutato»
#  scena 4 bis  lo stesso, e il server conta il collegamento chiuso per altri 3 secondi (10,1-11,1): si misura, non fa fallire
#  scena 5  TS lento con i dati che arrivano, immagine a 6-7 s: un collegamento solo, NON si ricomincia da capo. È l'errore della 3.5.0
#  scena 5 bis  lo stesso con la prima immagine già a schermo e ferma
#  scena 5 ter  dati che arrivano ma immagine a 14 s: si aspettano due secondi in più e poi si cambia, entro 11,5 s (9,5)
#  scena 6  TS che tace e parte da solo a 7 s, HLS buono: si cambia lo stesso e non si torna indietro quando il TS si sveglia (7,5)
#  scena 6 bis  lo stesso con l'HLS che non c'è: il TS non si tocca (7-8)
#  scena 6 ter  lo stesso con l'HLS che non risponde: finché il server non dice che l'HLS c'è il TS non si tocca (7-8; con la prima stesura della
#           regola erano 22, e la scena ne accettava 30)
#  scena 8  ritorno sul canale dopo averne visto un altro: subito dal formato buono, entro 5 s (1,7). Se quello poi non va si dimentica. Chiusa
#           e riaperta l'app si riparte da quello normale, e sul disco non c'è niente
#  scena 10 è questa stessa prova con PROFILO=mxp («Come MaxPlayer») PROFILO=no (MirkoTeam senza «x.vero» dal lato TS, lettore normale dal lato HLS) e PROFILO=nop (lettore normale sempre)
#  scena 12 Home a 4 secondi di nero: da lì non parte più niente
# Controprove: l'app di prima della regola (p10) deve fallire la scena 1; un'app che non guarda i dati (cieca) deve fallire la scena 5.
exec(open('prova/comuni5.py').read())
prepara(); h={'o.liveFmt':'hls'}
# --- «Formato TS»
avvia5(prof5(preview='off')); g0=len(log())
fai('canale buono, TS','Canale Vivo',lambda D,k:subito(D,k,'ts',8))
fai('scena 1, TS nero e HLS buono','Nero uno',lambda D,k:cambia(D,k,'ts','hls',9))
fai('scena 4, TS nero su linea da un collegamento, HLS buono','Nero quattro',lambda D,k:cambia(D,k,'ts','hls',9)+libera(D,k))
fai('scena 4 bis, il server conta il TS chiuso per altri 3 s','Nero coda',lambda D,k:cambia(D,k,'ts','hls',13,apre=9),severo=False)
# con «no» (MirkoTeam senza «x.vero») la scena 5 si misura e basta. Con il lettore normale vero («nop») c'era una regola più vecchia (StartCap, dalla 4.0.8): a 6 secondi l'altro formato
# senza guardare se c'è e se i dati arrivano. Dal 29 dicembre aspetta anche lei (Nero.waits), e la scena 5 vale come per i profili. La 5 bis no: l'immagine si è vista, valgono le regole di prima
PR=Q not in ('no','nop')
fai('scena 5, TS lento con i dati che arrivano','Nero grosso',lambda D,k:resta(D,k,8.5,5.5),severo=PR or Q=='nop')
fai('scena 5 bis, TS lento con la prima immagine ferma','Nero goccia',lambda D,k:resta(D,k,8.5,5 if PR else 3,ferma=None),severo=PR)
fai('scena 5 ter, dati che arrivano e immagine a 14 s','Nero lungo',lambda D,k:cambia(D,k,'ts','hls',11.5,lascia=(6.5 if PR or Q=='nop' else 5.4,8.8),apre=10.2))
fai('scena 6, TS che parte da solo a 7 s, HLS buono','Nero tardi',lambda D,k:cambia(D,k,'ts','hls',9))
fai('scena 6 bis, TS che parte da solo a 7 s, HLS che manca','Nero solo',lambda D,k:resta(D,k,10,6.5,domanda=True))
fai('scena 6 ter, TS che parte da solo a 7 s, HLS muto','Nero doppio',lambda D,k:resta(D,k,10,6.5,domanda=True))
# scena 8: si guarda più di dieci secondi (da lì l'app sa che quel formato va), poi un altro canale, poi si torna
def server612(ts,hls): R5[612]={'ts':ts,'hls':hls}; regole(R5,'nero5 '+hls)
def impara8(): server612('muto','ok'); visita('Nero ritorna')
def manca8(): impara8(); server612('vivo','404')
fai('scena 8, prima volta','Nero ritorna',lambda D,k:cambia(D,k,'ts','hls',9),tieni=15)
fai('scena 8, un altro canale in mezzo','Canale Vivo',lambda D,k:subito(D,k,'ts',8),ripasso=impara8)
fai('scena 8, ritorno sul canale','Nero ritorna',lambda D,k:subito(D,k,'hls',5),tieni=12,ripasso=lambda:(impara8(),visita('Canale Vivo',7)))
server612('vivo','404')
fai('scena 8, il formato buono non c\'è più','Nero ritorna',lambda D,k:cambia(D,k,'hls','ts',5,lascia=None,apre=3.0),tieni=12,ripasso=manca8)
fai('scena 8, e si dimentica','Nero ritorna',lambda D,k:subito(D,k,'ts',5),ripasso=lambda:(manca8(),visita('Nero ritorna',12)))
server612('muto','ok')
fai('scena 8, si impara di nuovo','Nero ritorna',lambda D,k:cambia(D,k,'ts','hls',9),tieni=15)
ok(not ricordi(),'scena 8: sul disco nessun ricordo del formato buono',ricordi()); righe5(g0,['Nero uno','Nero quattro','Nero tardi'])
avvia5(RC5[0]) # chiusa del tutto e riaperta
fai('scena 8, app chiusa e riaperta','Nero ritorna',lambda D,k:cambia(D,k,'ts','hls',9))
esce5('scena 12, Home a 4 s di nero','Nero esce')
# --- «Formato HLS» scelto dal pannello
avvia5(prof5(preview='off',**h)); g1=len(log())
fai('canale buono, HLS','Canale Vivo',lambda D,k:subito(D,k,'hls',8))
fai('scena 2, HLS che non risponde e TS buono','Nero due',lambda D,k:cambia(D,k,'hls','ts',9))
fai('scena 3, HLS 404 e TS buono','Nero tre',lambda D,k:cambia(D,k,'hls','ts',5,lascia=None,apre=3.0))
fai('scena 8 dall\'HLS, prima volta','Nero cambia',lambda D,k:cambia(D,k,'hls','ts',9),tieni=15)
fai('scena 8 dall\'HLS, un altro canale in mezzo','Canale Vivo',lambda D,k:subito(D,k,'hls',8),ripasso=lambda:visita('Nero cambia'))
fai('scena 8 dall\'HLS, ritorno sul canale','Nero cambia',lambda D,k:subito(D,k,'ts',5),ripasso=lambda:(visita('Nero cambia'),visita('Canale Vivo',7)))
ok(not ricordi(),'scena 8 dall\'HLS: sul disco nessun ricordo del formato buono',ricordi()); righe5(g1,['Nero due','Nero tre'])
avvia5(RC5[0])
fai('scena 8 dall\'HLS, app chiusa e riaperta','Nero cambia',lambda D,k:cambia(D,k,'hls','ts',9))
chiudi29('nero5')
