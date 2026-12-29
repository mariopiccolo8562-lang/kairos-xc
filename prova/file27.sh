#!/usr/bin/env bash
# file finti dei gruppi della 4.1.27 (guidati.mjs): fatti qui, niente di vero
set -euo pipefail
FF="ffmpeg -hide_banner -loglevel error -y"
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 900 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 500k -maxrate 500k -bufsize 500k -pix_fmt yuv420p -c:a aac -b:a 96k vivo.ts
$FF -i vivo.ts -c copy -f hls -hls_time 4 -hls_list_size 0 -hls_segment_filename 'vs%03d.ts' vivo.m3u8
for g in 5 8; do
  # primi fotogrammi (0,2 secondi), poi un buco di g secondi con l'audio che continua, poi il video parte da solo
  $FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 120 -vf "select='lt(t,0.2)+gte(t,$g.2)'" -fps_mode vfr -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 600k -pix_fmt yuv420p -c:a aac -b:a 96k lento$g.ts
  # lo stesso canale con il peso di una TV vera (4 Mbit/s, il resto è riempitivo): con pochi dati la 4.1.27 lo prende per una radio con la copertina
  $FF -i lento$g.ts -c copy -muxrate 4000k -f mpegts pesante$g.ts
done
# primi fotogrammi e poi un'immagine ogni 20 secondi: per il lettore è «immagine ferma con l'audio che va» (come rotto.ts di fermo.py)
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 120 -vf "select='lt(t,0.4)+not(mod(n,500))'" -fps_mode vfr -c:v libx264 -preset ultrafast -bf 0 -g 1 -pix_fmt yuv420p -c:a aac -b:a 96k rotto27.ts
# lo stesso flusso fermo, da dare un po' alla volta come una diretta vera: qui i fotogrammi stanno al loro posto nel file («zerolatency»: in
# rotto27.ts il codificatore li scrive in ritardo, e per questo quello si manda tutto intero). Il peso di una TV (l'app deve vedere arrivare
# qualche MB, se no lo prende per una radio con la copertina) ce lo mette il server finto, con dei pacchetti vuoti (guidati.mjs, «rottotv»).
# Dopo le prime, due immagini ogni 14 secondi: due, perché il lettore dà per arrivata un'immagine solo quando vede cominciare quella dopo (con
# una sola crederebbe di avere in mano meno di mezzo secondo di video e resterebbe a caricare, senza l'immagine ferma con l'audio che va); e
# 14 secondi, non 20, perché prima di partire il lettore deve leggere fino a lì: con 20 secondi a 4 Mbit/s sulla TV simulata partiva 3 secondi
# più tardi dei canali «pesante». 150 secondi bastano: le prove lo guardano per meno di mezzo minuto
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 150 -vf "select='lt(t,0.4)+lt(mod(n,350),2)'" -fps_mode vfr -c:v libx264 -preset ultrafast -tune zerolatency -bf 0 -g 1 -pix_fmt yuv420p -c:a aac -b:a 96k rottotv.ts
# video buono per 112 secondi e poi fermo, con l'audio che continua (due immagini ogni 14 secondi, come sopra): l'immagine si ferma dopo un po'
# di visione. Serve a «dietro»: il canale di prima che si ferma sotto la scritta «Canale non più disponibile»
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 270 -vf "select='lt(t,112)+lt(mod(n,350),2)'" -fps_mode vfr -c:v libx264 -preset ultrafast -tune zerolatency -bf 0 -g 25 -b:v 600k -maxrate 600k -bufsize 600k -pix_fmt yuv420p -c:a aac -b:a 96k poifermo.ts
# tre secondi di video che si muove (a metà dei fotogrammi: 38 in tutto, sotto i 50 dei «primi fotogrammi» dell'app) e poi fermo, con l'audio che
# continua (due immagini ogni 14 secondi, come sopra). Serve a «segnale»: perché l'app conti un blocco visto dal cliente il canale deve essere
# partito davvero (due secondi di fila di video che va), e con «rottotv», che di video ne ha 0,4 secondi, succede solo per caso. Il peso di
# una TV ce lo mette il server finto, come per «rottotv» (guidati.mjs, «mossofermo»)
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 150 -vf "select='lt(t,3)*not(mod(n,2))+gte(t,3)*lt(mod(n,350),2)'" -fps_mode vfr -c:v libx264 -preset ultrafast -tune zerolatency -bf 0 -g 1 -pix_fmt yuv420p -c:a aac -b:a 96k mossofermo.ts
# sedici secondi di video buono e poi fermo, con l'audio che continua (due immagini ogni 14 secondi, come «poifermo», ma subito e non dopo
# due minuti). Serve a «segnale4», punto c: a ogni apertura il canale va per un quarto di minuto e poi l'immagine si ferma, così in un
# minuto e mezzo il cliente vede tre blocchi e l'app scende da sola alla versione più leggera dello stesso canale
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 150 -vf "select='lt(t,16)+gte(t,16)*lt(mod(n-400,350),2)'" -fps_mode vfr -c:v libx264 -preset ultrafast -tune zerolatency -bf 0 -g 25 -b:v 600k -maxrate 600k -bufsize 600k -pix_fmt yuv420p -c:a aac -b:a 96k vafermo.ts
# la prima immagine è pesante (rumore: circa 130 kB, le altre 15 al massimo), poi un canale come gli altri. Serve a «nero5», il TS lento che sta per
# partire: il server finto manda quella prima immagine un pezzetto alla volta («grosso6»), così lo schermo resta nero mentre i dati arrivano. Non
# deve passare i 170 kB: di più, a questa misura, il lettore non ne accetta in un'immagine sola
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 150 -vf "noise=alls=35:allf=t:enable='eq(n,0)'" -c:v libx264 -preset ultrafast -bf 0 -g 25 -crf 30 -pix_fmt yuv420p -c:a aac -b:a 96k grosso.ts
python3 - <<'P'
import subprocess as s
v=[int(x.split(',')[0]) for x in s.run('ffprobe -v error -select_streams v -show_entries packet=size -read_intervals %+4 -of csv=p=0 grosso.ts'.split(),capture_output=True,text=True).stdout.split()]
print('grosso.ts: prima immagine',v[0],'byte, poi al massimo',max(v[1:]))
if not 80000<v[0]<170000 or max(v[1:])>60000: raise SystemExit('grosso.ts non è come serve: '+str(v[:5]))
P
# un film che il lettore normale non apre (formato ASF/WMV) e VLC sì: serve a «vlcrete», il passaggio da un lettore all'altro a film cominciato
$FF -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 240 -c:v wmv2 -b:v 700k -g 25 -c:a wmav2 -b:a 96k strano.wmv; ls -la strano.wmv
ls vs*.ts | wc -l; ls -la vivo.ts lento5.ts lento8.ts pesante5.ts pesante8.ts rotto27.ts rottotv.ts poifermo.ts mossofermo.ts vafermo.ts grosso.ts
