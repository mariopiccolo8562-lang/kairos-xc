# la scena «segnale» con «x.fermo» spenta dal pannello, confrontata con la 4.1.24 misurata nello stesso lavoro (vedi in testa a segnale.py)
import os
os.environ['SOLO']='spenta'
exec(open('prova/segnale.py').read())
