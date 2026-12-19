#!/usr/bin/env python3
"""Temi di Kairos XC 4.1.17 (19 dicembre 2026, il titolare: «cambi tema e colore, mettimi almeno 3 anche futuristici»).
Ogni tema e' un insieme di risorse con il qualificatore «mccNNN»: Temi.kt lo mette nella configurazione della schermata e Android
sceglie da solo colori, sfondi e cornici. Il tema «classico» sono le risorse di sempre. Questo programma scrive i colori
(values-mccNNN/colors.xml); le immagini le fa temi.html con Chrome (temi-img.sh)."""
import colorsys, os, re
RES = os.path.join(os.path.dirname(__file__), '../../app/src/main/res')
base = open(f'{RES}/values/colors.xml').read()
B = dict(re.findall(r'<color name="(\w+)">(#[0-9A-Fa-f]{6,8})</color>', base))
# tema: (mcc, accento, accento2, riempimenti con testo bianco, tinta e saturazione dei fondi, luminosita)
T = {
    'fuoco':   (901, '#FF8A2B', '#FF2D6F', '#E65A12', '#E0265F', .86, .34, .92),
    'neon':    (902, '#19E3FF', '#FF2BD6', '#0B83A6', '#A8168F', .70, .62, .95),
    'orbita':  (903, '#9B82FF', '#31C8FF', '#6446E8', '#1C78B8', .645, .55, .95),
    'titanio': (904, '#FFD36B', '#E0A63A', '#9A6A12', '#6E470B', .62, .10, .95),
    'matrix':  (905, '#3DFF9A', '#00D67E', '#0C8450', '#065C38', .43, .50, .80),
    'horror':  (906, '#FF3B3B', '#C4161C', '#A8141A', '#6E0C10', .99, .22, .80),
}
KEEP = {'accent_y', 'text', 'on_accent'}
def split(h):
    h = h[1:]; a = h[:2] if len(h) == 8 else ''; h = h[-6:]
    return a, [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
def tint(h, hue, sat, lum):
    a, c = split(h); hh, l, s = colorsys.rgb_to_hls(*c)
    s2 = min(1, sat * (1 if l < .4 else .45)); l2 = l * (lum if l < .5 else 1)
    r = colorsys.hls_to_rgb(hue, l2, s2)
    return '#' + a + ''.join('%02X' % round(x * 255) for x in r)
for name, (mcc, a1, a2, f1, f2, hue, sat, lum) in T.items():
    out = [f'<?xml version="1.0" encoding="utf-8"?>\n<!-- tema «{name}» (generato da docs/src/temi.py) -->\n<resources>']
    for k, v in B.items():
        if k in KEEP: continue
        if k == 'accent': v = a1
        elif k in ('accent2', 'live'): v = a2 if k == 'accent2' else '#FF2D6F'
        elif k == 'fill1': v = f1
        elif k == 'fill2': v = f2
        elif k == 'fill_edge': v = '#FF' + ''.join('%02X' % round(x * 150) for x in split(f1)[1])
        elif k == 'accent_glow': v = '#CC' + a1[1:]
        elif k == 'accent_half': v = '#80' + a1[1:]
        else: v = tint(v, hue, sat, lum)
        out.append(f'    <color name="{k}">{v}</color>')
    d = f'{RES}/values-mcc{mcc}'; os.makedirs(d, exist_ok=True)
    open(f'{d}/colors.xml', 'w').write('\n'.join(out) + '\n</resources>\n')
