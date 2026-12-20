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
for nm in ('mt+t','mxp+t','mtm','mt+v'): giro(nm,O[nm])
# il server cade per 2 secondi e poi: riparte da zero / continua da dove sarebbe / salta a meta' / manda un flusso diverso
def caduta(nm,dopo,minimo,prima='zero'):
    start(O[nm]); open('dopo.txt','w').write(prima); open('cade.txt','w').write('1'); a=len(apre()); tap('Canale Cade',6); tap('Canale Cade',6); time.sleep(14)
    open('dopo.txt','w').write(dopo); open('cade.txt','w').write('0'); time.sleep(2); open('cade.txt','w').write('1'); k=[]
    for i in range(10):
        d,_=moving(f"cade-{nm.replace('+','-')}-{dopo}"); k.append(int(d>1))
    print('   caduta',nm,dopo,k,[q[0] for q in apre()[a:]]); ok(sum(k)>=minimo,f'{nm}: caduta, il server poi «{dopo}»',k); ok(k[-1]==1 and k[-2]==1,f'{nm}: alla fine il video va («{dopo}»)',k); back(); os.remove('cade.txt'); ok(not crash(),f'{nm} {dopo}: nessuna chiusura',sh('logcat -d -b crash')[:1500])
caduta('mt+t','zero',9); caduta('mt+t','segue',9,'segue'); caduta('mt+t','meta',9); caduta('mt+t','altro',5); caduta('mtm+t','zero',9); caduta('mxp+t','zero',9); caduta('mt','zero',6)
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
