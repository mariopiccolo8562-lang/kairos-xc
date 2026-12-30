#!/usr/bin/env bash
# canali finti di pezzi34.py: la stessa diretta con e senza il separatore fra le immagini (AUD), e con molti pezzi per immagine (SEI e quattro fette)
set -euo pipefail
python3 prova/togli.py vivo.ts vivono.ts
ffmpeg -hide_banner -loglevel error -y -f lavfi -i testsrc2=size=640x360:rate=25 -f lavfi -i sine=440 -t 900 -c:v libx264 -preset ultrafast -bf 0 -g 25 -b:v 500k -maxrate 500k -bufsize 500k -x264-params nal-hrd=vbr:slices=4 -pix_fmt yuv420p -c:a aac -b:a 96k vivosei.ts
python3 prova/togli.py vivosei.ts vivoseino.ts
ls -la vivono.ts vivosei.ts vivoseino.ts
