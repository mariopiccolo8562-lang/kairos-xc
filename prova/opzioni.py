# prova delle opzioni accanto a MirkoTeam e MaxPlayer: le voci sono quelle vere che manda il pannello (opzioni.json)
import json,re,sys,time
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
import os; APP=os.environ.get('APP','xc'); P=os.environ.get('PKG',P); O=json.load(open('prova/opzioni.json'))[APP]; HOME=os.environ.get('LIVE','live')
def apre(): return re.findall(r'^APRE (\S+) (\S+)',open('srv.log').read(),re.M)
def back():
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def told(): # ultimo stato detto al pannello
    r=[x for x in open('srv.log').read().splitlines() if '"x.mode"' in x or 'x.mode' in x]; m=re.findall(r'x\.mode\\?":\\?"(\w+)',r[-1]) if r else []; return m[-1] if m else ''
def start(x):
    json.dump(x,open('rc.json','w')); sh('am force-stop '+P); time.sleep(2); home(); time.sleep(11)
    t=[y.upper() for y in txt()]
    if 'DOPO' in t: tap('DOPO',3)
    tap(HOME,5,True)
def crash(): return P in sh('logcat -d -b crash')
def giro(nm,x):
    start(x); a=len(apre()); tap('Canale Due',6); tap('Canale Due',7); w=cur(); time.sleep(10 if '+d' in nm or '+v' in nm or '+m' in nm else 5); d,_=moving(nm.replace('+','-')); o=[q[0] for q in apre()[a:]]; m=told(); print('  ',nm,w,o,'modo',m,'movimento',round(d,1))
    ok('Player' in w or 'Vlc' in w,nm+': schermo intero',w); ok(d>1,nm+': il video si muove',d)
    want='mxp' if nm.startswith('mxp') else 'mt'; ok(m==want,nm+': il profilo resta '+want,m)
    if '+v' in nm: ok('Vlc' in cur(),nm+': legge VLC',cur())
    elif '+tune' not in nm: ok('Vlc' not in cur(),nm+': legge ExoPlayer',cur())
    if '+m' in nm: ok(any('m3u8' in q for q in o),nm+': chiede HLS',o)
    ok(not any('non disponibile' in q for q in txt()),nm+': nessun messaggio',txt()[:8]); back(); ok(not crash(),nm+': nessuna chiusura',sh('logcat -d -b crash')[:1500])
shot('avvio'); home(); time.sleep(15); shot('home'); print(txt()[:30])
for nm in O: giro(nm,O[nm])
# tolleranza: il server chiude il collegamento a meta' e il video va avanti
for nm in ('mt','mt+t'):
    start(O[nm]); open('cade.txt','w').write('1'); a=len(apre()); tap('Canale Cade',6); tap('Canale Cade',6); time.sleep(14); open('cade.txt','w').write('0'); time.sleep(2); open('cade.txt','w').write('1'); k=0
    for i in range(8):
        d,_=moving('cade-'+nm.replace('+','-')); k+=d>1
    print('   caduta di 2 secondi',nm,k,'su 8',[q[0] for q in apre()[a:]]); ok(k>=(7 if nm=='mt+t' else 4),nm+': regge una caduta breve',k); os.remove('cade.txt'); back()
# «Torna al profilo»: di nuovo pulito
giro('mt',O['mt'])
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
