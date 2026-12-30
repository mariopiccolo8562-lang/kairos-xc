# CINQUE SECONDI DI NERO, nell'anteprima (regola in cima a giudizi5.py). Il primo OK apre il riquadro, il secondo allarga.
#  - scene 1, 2 e 5 dentro il riquadro: stessi secondi dello schermo intero (prima un TS nero nel riquadro restava nero per sempre);
#  - scena 9: OK, e dopo 2 secondi un altro OK. I secondi di nero passati nel riquadro contano: l'immagine a schermo intero arriva entro 9
#    secondi dal PRIMO OK, non dal secondo, con una domanda sola e un collegamento alla volta;
#  - scena 8 nel riquadro: ci si torna dopo un altro canale e si parte dal formato buono, che vale anche allargando;
#  - scena 12 nel riquadro: Home a 4 secondi di nero, e da lì più niente.
# Controprova: l'app di prima della regola (p10) deve fallire la scena 9.
exec(open('prova/comuni5.py').read())
prepara(); h={'o.liveFmt':'hls'}
avvia5(prof5(preview='click')); riquadro(); Z=ZP[0]; g0=len(log())
fai('scena 1 nel riquadro, TS nero e HLS buono','Nero uno',lambda D,k:cambia(D,k,'ts','hls',9),z=Z)
fai('scena 5 nel riquadro, TS lento con i dati che arrivano','Nero grosso',lambda D,k:resta(D,k,8.5,5.5),z=Z)
fai('scena 9, anteprima allargata a 2 s, TS nero e HLS buono','Nero allarga',lambda D,k:cambia(D,k,'ts','hls',9,aperture=2),allarga=2)
fai('scena 8 nel riquadro, prima volta','Nero ritorna',lambda D,k:cambia(D,k,'ts','hls',9),z=Z,tieni=15)
fai('scena 8 nel riquadro, un altro canale in mezzo','Canale Vivo',lambda D,k:subito(D,k,'ts',8),z=Z,ripasso=lambda:visita('Nero ritorna',z=Z))
fai('scena 8 nel riquadro, ritorno sul canale','Nero ritorna',lambda D,k:subito(D,k,'hls',5),z=Z,ripasso=lambda:(visita('Nero ritorna',z=Z),visita('Canale Vivo',7,z=Z)))
righe5(g0,['Nero uno','Nero allarga'])
avvia5(RC5[0]); esce5('scena 12 nel riquadro, Home a 4 s di nero','Nero esce',z=Z)
avvia5(prof5(preview='click',**h)); g1=len(log())
fai('scena 2 nel riquadro, HLS che non risponde e TS buono','Nero due',lambda D,k:cambia(D,k,'hls','ts',9),z=Z)
fai('scena 9 dall\'HLS, anteprima allargata a 2 s','Nero cambia',lambda D,k:cambia(D,k,'hls','ts',9,aperture=2),allarga=2)
righe5(g1,['Nero due'])
chiudi29('nero5ante')
