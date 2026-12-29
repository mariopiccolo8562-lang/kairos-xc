# CINQUE SECONDI DI NERO, i casi difficili trovati dalle due revisioni della regola (29 dicembre 2026). Fin qui erano stati contati solo al computer: qui
# si vedono con l'app vera. Fra parentesi i secondi attesi da quel conto (profilo Mirko con «x.vero»), e prima della regola.
#  scena 13 TS che non c'è (404), HLS buono: subito, entro 5 s (2,6; prima il canale non partiva mai)
#  scena 14 TS che tace e parte da solo a 7 s, HLS vietato (403): il TS non si tocca (7-8, come prima)
#  scena 15 linea da un collegamento, e il server conta il TS chiuso per altri 8 s: entro 20 s, nessuna scritta (14,6; prima 36,8)
#  scena 16 TS nero, HLS buono che ci mette 6 s a partire: entro 20 s (15,5; prima 31,8), e la seconda volta entro 10 (6)
#  scena 17 ritorno sul formato imparato con la linea ancora occupata per 6 s: si aspetta lì, il formato buono non si dimentica, entro 11 s (6-8)
#  scena 18 TS che tace e parte da solo a 7 s, HLS che su quella linea dice sempre «occupato». È IL PREZZO DELLA REGOLA: la prima volta 35 s al posto di 8,
#           la seconda di nuovo 8. Deve vedersi entro 42 s senza scritte, e la seconda volta il TS non si tocca più. Si comincia con l'app riaperta: se su
#           questa linea un HLS è già andato, «occupato» vuol dire davvero occupato e si aspetta di più
#  scena 19 HLS scelto dal pannello che dice sempre «occupato», TS buono: entro 11 s (7,9; prima 21,8)
#  scena 20 HLS scelto dal pannello, buono ma lento (7 s), e TS nero. È L'ALTRO PREZZO: la prima volta 40 s al posto di 7, la seconda 7. Entro 46 s
# Senza profilo il canale ha 12 secondi in tutto prima della scritta, da sempre: lì le scene 15, 18 e 20 si misurano e basta.
# Controprova: l'app di prima della regola (p10) deve fallire la scena 13.
exec(open('prova/comuni5.py').read())
prepara(); h={'o.liveFmt':'hls'}; PR=Q!='no'
avvia5(prof5(preview='off'))
fai('scena 13, TS 404 e HLS buono','Nero manca',lambda D,k:cambia(D,k,'ts','hls',5,lascia=None,apre=3.0))
fai('scena 14, TS che parte da solo a 7 s, HLS 403','Nero vieta',lambda D,k:resta(D,k,10,6.5,domanda=True))
fai('scena 15, il server conta il TS chiuso per 8 s','Nero conta',lambda D,k:cambia(D,k,'ts','hls',20),severo=PR)
fai('scena 16, HLS buono che parte in 6 s','Nero piano',lambda D,k:cambia(D,k,'ts','hls',20),tieni=15,severo=PR)
fai('scena 16, seconda volta','Nero piano',lambda D,k:subito(D,k,'hls',10),severo=PR)
fai('scena 17, si impara l\'HLS','Nero linea',lambda D,k:cambia(D,k,'ts','hls',9),tieni=15)
R5[623]={'ts':'muto','hls':'occupato6'}; regole(R5,'nero5casi linea')
fai('scena 17, ritorno con la linea occupata per 6 s','Nero linea',lambda D,k:subito(D,k,'hls',11))
R5[623]={'ts':'muto','hls':'ok'}; regole(R5,'nero5casi dopo')
fai('scena 17, e il formato buono non si è dimenticato','Nero linea',lambda D,k:subito(D,k,'hls',5))
avvia5(prof5(preview='off'))
fai('scena 18, TS lento e HLS sempre occupato','Nero pieno',lambda D,k:torna(D,k,42),limite=60,tieni=15,severo=PR)
fai('scena 18, seconda volta','Nero pieno',lambda D,k:resta(D,k,10,6.5),severo=PR)
avvia5(prof5(preview='off',**h))
fai('scena 19, HLS sempre occupato e TS buono','Nero rifiuta',lambda D,k:cambia(D,k,'hls','ts',11,lascia=None,apre=9.5))
fai('scena 20, HLS buono che parte in 7 s e TS nero','Nero lento',lambda D,k:comuni(D,k,46),limite=70,tieni=15,severo=PR)
fai('scena 20, seconda volta','Nero lento',lambda D,k:subito(D,k,'hls',11),severo=PR)
ok(not ricordi(),'casi difficili: sul disco nessun ricordo del formato buono',ricordi())
chiudi29('nero5casi')
