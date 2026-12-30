# la 4.1.24 installata SOPRA la 4.1.19 (stesso codice dei clienti) con dentro preferiti e cronologia: niente si rompe e niente si perde
import json,re,sys,time,os
src=open('prova/blocchi.py').read(); exec(src[:src.index("MT={'lite'")]) # stessi attrezzi del banco
O=json.load(open('prova/opzioni.json'))['xc']
def back():
    for _ in range(4):
        if 'Player' in cur() or 'Vlc' in cur(): key('KEYCODE_BACK',3)
def crash(): return P in sh('logcat -d -b crash')
def ver(): return (re.findall(r'versionName=(\S+)',sh(f'dumpsys package {P}')) or ['?'])[0]
def prefs(): # con le TV simulate vecchie ogni tanto il comando torna vuoto, senza nemmeno un errore: si rilegge
    for _ in range(5):
        p=sh(f'cat /data/data/{P}/shared_prefs/*.xml')
        if '<map' in p: return p
        time.sleep(1)
    return p
def entra():
    home(); time.sleep(25); t=[y.upper() for y in txt()]
    if 'DOPO' in t: tap('DOPO',3)
def canale(tag):
    home(); tap('live',5); tap('Canale Due',6); tap('Canale Due',8); w=cur(); d,_=moving(tag); back(); return w,d
adb('root'); time.sleep(4); json.dump(O['mt'],open('rc.json','w'))
v0=ver(); print('   versione di partenza',v0); entra(); shot('vecchia-home'); print('  ',cur(),txt()[:14])
w,d=canale('vecchia-canale'); ok('Player' in w and d>1,'versione vecchia: il canale si vede',(w,d))
home(); tap('film',5); tap('Film Azione',3); tap('Azione Pura (2024)',4); tap('fav',1.5); tap('Guarda',30); print('   film',cur()); back(); home()
time.sleep(4); a=prefs(); open('prima.xml','w').write(a); ok('p1:101' in a,'versione vecchia: il film è in cronologia e nei preferiti',a[-600:])
tap('film',5); z=txt(); home(); ok(any('Continua a guardare' in x for x in z),'versione vecchia: «Continua a guardare» c\'è',z[:25])
sh(f'am force-stop {P}'); out=adb('install','-r','nuova.apk').decode('utf8','ignore'); print('   installazione sopra:',out.strip()[-120:]); ok('Success' in out,'la versione nuova si installa sopra la vecchia',out[-300:])
sh('logcat -c'); v1=ver(); print('   versione dopo',v1); ok(v1!=v0,'la versione è cambiata',(v0,v1))
json.dump({**O['mt'],'x.vero':'on'},open('rc.json','w'))
entra(); shot('nuova-home'); print('  ',cur(),txt()[:14]); ok(not crash(),'prima apertura: nessuna chiusura',sh('logcat -d -b crash')[:2000]); ok('Activation' not in cur(),'entra senza chiedere di nuovo il codice',cur())
b=prefs(); open('dopo.xml','w').write(b); ok('p1:101' in b,'preferiti e cronologia restano',b[-600:])
tap('film',5); z=txt(); shot('nuova-film'); ok(any('Continua a guardare' in x for x in z),'«Continua a guardare» c\'è ancora',z[:25]); home()
w,d=canale('nuova-canale'); ok('Player' in w and d>1,'versione nuova: il canale si vede a schermo intero',(w,d))
home(); tap('film',5); tap('Film Azione',3); tap('Azione Pura (2024)',4); t=txt(); tap('Riprendi',12) if 'Riprendi' in t else tap('Guarda',12); d,_=moving('nuova-video'); print('   film dopo',cur(),round(d,1)); ok(d>1,'versione nuova: il film si vede',(d,cur(),t[:12])); back(); home()
time.sleep(45); w,d=canale('nuova-canale-2'); ok('Player' in w and d>1,'dopo un minuto: il canale si vede ancora',(w,d))
ok(not crash(),'alla fine nessuna chiusura',sh('logcat -d -b crash')[:2000])
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
