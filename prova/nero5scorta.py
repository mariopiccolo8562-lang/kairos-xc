# CINQUE SECONDI DI NERO, scena 11: MirkoTeam Medio (PROFILO=mtm, 5 secondi di scorta prima di partire) e Piano (PROFILO=mtp, 8 secondi) con un TS
# buono. La scorta è lunga e il video parte dopo i 5 secondi della regola: non si deve cambiare formato per questo.
#  - «Nero scorta»: dopo due secondi il server manda il video a velocità vera, senza nessun anticipo. Il canale parte quando la scorta è piena
#    (circa 6-7 e 10 secondi, sempre dopo i 5 della regola): un collegamento solo, mai l'HLS. Senza quei due secondi Medio partiva a 3,7-4,8
#    secondi e la regola non c'entrava: la scena non provava niente (giro 52522544491);
#  - «Nero riserva»: anche la prima immagine tarda (arriva tutta dopo 8 secondi, con i dati che arrivano di continuo): lo schermo è nero oltre i 7
#    secondi, e qui contano i secondi in più di Medio (fino a 9,5) e Piano (fino a 12,5);
#  - «Nero uno»: con il TS nero e senza dati anche Medio e Piano cambiano a 5 secondi. La scorta lunga vale solo se i dati arrivano.
# Controprova: un'app che non guarda i dati (cieca) deve fallire «Nero riserva».
exec(open('prova/comuni5.py').read())
prepara(); SEC=8 if Q=='mtp' else 5
avvia5(prof5(preview='off'))
fai('scena 11, TS buono con la scorta lunga','Nero scorta',lambda D,k:resta(D,k,SEC+4.5,5 if SEC==5 else 8.5))
fai('scena 11, e la prima immagine a 8 s','Nero riserva',lambda D,k:resta(D,k,SEC+(4.5 if Q=='mtp' else 5.5),7.5)) # con Piano l'immagine c'è a 8 secondi e il video parte a 10, quando la scorta è piena
fai('scena 11, seconda volta','Nero scorta',lambda D,k:resta(D,k,SEC+4.5,5 if SEC==5 else 8.5))
fai('scena 11, TS nero senza dati e HLS buono','Nero uno',lambda D,k:cambia(D,k,'ts','hls',9+(3 if Q=='mtp' else 1)))
avvia5(prof5(preview='click')); riquadro()
fai('scena 11 nel riquadro, TS buono','Nero scorta',lambda D,k:resta(D,k,8,0.5),z=ZP[0]) # nel riquadro si parte con la scorta di sempre, non con i 5 o 8 secondi
chiudi29('nero5scorta')
