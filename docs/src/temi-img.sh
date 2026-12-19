#!/bin/bash
# Scatta le immagini dei temi da temi.html (Chrome senza finestra) e le mette nelle risorse. Serve: Google Chrome, ffmpeg.
set -e; ONLY="$1"; cd "$(dirname "$0")"; RES=../../app/src/main/res; W=$(mktemp -d)
C="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
ln -sf "$(cd $RES/drawable-nodpi && pwd)/home_bg.jpg" home_bg.jpg
shot() { "$C" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files --user-data-dir="$W/c" --force-device-scale-factor=$5 --default-background-color=00000000 --window-size=$2,$3 --virtual-time-budget=1500 --screenshot="$W/$4.png" "file://$PWD/temi.html?$1" >/dev/null 2>&1; }
# l'alone sfuma a zero sui bordi: senza, attorno al riquadro scelto si vede un rettangolo
FADE="format=rgba,geq=r='r(X,Y)':g='g(X,Y)':b='b(X,Y)':a='alpha(X,Y)*min(1,min(min(X,W-1-X),min(Y,H-1-Y))/16)'"
for x in classico:0 fuoco:901 neon:902 orbita:903 titanio:904 matrix:905 horror:906; do t=${x%:*}; m=${x#*:}
  [ -z "$ONLY" ] || [ "$ONLY" = "$t" ] || continue # ./temi-img.sh horror = solo quel tema
  D=$RES/drawable-nodpi; [ $m != 0 ] && D=$RES/drawable-mcc$m-nodpi; mkdir -p $D
  for i in 0 1 2; do for f in 0 1; do [ $m$f = 01 ] || [ $f = 0 ] || continue; shot "t=$t&p=ic&i=$i&f=$f" 96 96 i 2; ffmpeg -v error -y -i $W/i.png $D/hn_${i}_$f.png; done; done
  [ $m = 0 ] && continue
  if [ $t != fuoco ]; then shot "t=$t&p=bg" 960 540 b 1.33334; ffmpeg -v error -y -i $W/b.png -vf scale=1280:720 -q:v 4 $D/home_bg.jpg; shot "t=$t&p=app" 960 540 a 1; ffmpeg -v error -y -i $W/a.png -vf scale=960:540 -q:v 5 $D/app_bg.jpg; fi
  case $t in fuoco) s="244 254";; neon) s="256 280";; orbita) s="226 298";; titanio) s="258 254";; matrix) s="284 254";; horror) s="248 274";; esac
  set -- $s
  for f in 0 1; do n=n; [ $f = 1 ] && n=f; shot "t=$t&p=card&f=$f" $1 $2 c 1.5; ffmpeg -v error -y -i $W/c.png -vf "$FADE" $D/circle_$n.png; shot "t=$t&p=tile&f=$f" 60 60 t 2; ffmpeg -v error -y -i $W/t.png $D/tile_$n.png; done
done; rm -f home_bg.jpg; rm -rf "$W"
