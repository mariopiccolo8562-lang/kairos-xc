# 4.1.23: un film guardato fino alla fine in VLC non e' un blocco
import json,re,sys,time,os
src=open('prova/blocchi.py').read(); exec(src[:src.index("\nstart({})\n")])
start({'o.engMovie':'vlc'}); back(); home(); tap('film',6); e0=len(ev()); a0=len(apre())
if tap('Azione Pura',5,True):
    tap('guarda',6,True) or key('KEYCODE_DPAD_CENTER',6); time.sleep(12); w=cur(); print('   film',w,[q[0] for q in apre()[a0:]]); ok('Vlc' in w,'film aperto con VLC',w)
    time.sleep(125); shot('fine-film'); print('   alla fine',cur(),txt()[:10]); time.sleep(45); back(); key('KEYCODE_BACK',3); time.sleep(30)
    e=ev()[e0:]; print('   righe',e); ok(not e,'film finito: nessun blocco nel diario',e); a=[x for x in allev() if x.get('kind')!='live'][-5:]; print('   eventi film',[(x.get('problem'),x.get('action'),x.get('outcome')) for x in a])
else: ok(False,'film non trovato',txt()[:30])
ok(P not in sh('logcat -d -b crash'),'nessuna chiusura'); open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
