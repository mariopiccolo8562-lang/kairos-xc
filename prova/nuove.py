# 4.1.25: icona «Area riservata» nella Home accanto a SETTINGS, PIN di sole 4 cifre, schermata «CANALE NON DISPONIBILE» (finto.mjs CASI=modi)
src=open('prova/cadute.py').read(); exec(src[:src.index("for nm in ('mt+t'")])
start(O['mt']); back(); home(); time.sleep(4); shot('home-area'); N=nodes()
a=[x for x in N if x[1]=='area']; s=[x for x in N if x[1]=='settings']
ok(len(a)==1 and len(s)==1,'Home: c e l icona Area riservata, e SETTINGS resta',[x[1] for x in N if x[1]][:40])
if a and s: ok(a[0][2][0]>=s[0][2][2]-2 and abs(a[0][2][1]-s[0][2][1])<6,'Home: sta a destra di SETTINGS, in basso',(a[0][2],s[0][2]))
ok(tap('area',4),'Home: l icona si preme'); shot('pin'); t=txt(); ok(any('PIN' in x or 'Area riservata' in x for x in t),'si apre la richiesta del PIN',t[:12])
typ('1234567890',2); shot('pin-scritto'); e=[x for x in nodes() if 'EditText' in x[3]]
ok(len(e)==1 and len(e[0][0])==4,'il PIN accetta solo 4 cifre',[x[0] for x in e])
key('KEYCODE_BACK',2); key('KEYCODE_BACK',2)
if 'Home' not in cur(): key('KEYCODE_BACK',2)
# canale che il server rifiuta: dopo i tentativi resta la schermata nuova, con il messaggio di prima sotto (invisibile ma presente)
start(O['mt']); tap('Canale Rifiuta',5); tap('Canale Rifiuta',3); t0=time.time(); visto=''
while time.time()-t0<75 and not visto:
    tt=' '.join(txt()).lower()
    if 'non disponibile' in tt or 'non risponde' in tt: visto=tt
    else: time.sleep(3)
ok(bool(visto),'canale rifiutato: il messaggio arriva',cur()); time.sleep(3); d,_=moving('non-disponibile'); f=f'{n:02d}-non-disponibile-2.png'
px=sp.run(['ffmpeg','-v','error','-i',f,'-vf','scale=320:180,format=rgb24','-f','rawvideo','-'],capture_output=True).stdout
rossi=sum(1 for i in range(0,len(px),3) if px[i]>190 and px[i+1]<110 and px[i+2]<110); chiari=sum(1 for i in range(0,len(px),3) if px[i]>225 and px[i+1]>225 and px[i+2]>225); neri=sum(1 for i in range(0,len(px),3) if px[i]<8 and px[i+1]<8 and px[i+2]<8)
print('   schermata: rossi',rossi,'chiari',chiari,'neri',neri,'movimento',round(d,2),'schermo',cur())
ok(rossi>80,'schermata: scritta rossa a video',rossi); ok(chiari>120,'schermata: cornice e scritta KAIROS a video',chiari); ok(neri<len(px)//3//2,'schermata: non e piu il fondo nero',neri)
ok('Player' in cur(),'si resta nel lettore',cur()); key('KEYCODE_DPAD_CENTER',6); shot('dopo-ok'); ok(not crash(),'OK per riprovare: nessuna chiusura',sh('logcat -d -b crash')[:1500])
back(); time.sleep(2); tap('Canale Due',6); tap('Canale Due',8); d,_=moving('poi-canale-buono'); px=open(f'{n:02d}-poi-canale-buono-2.png','rb').read()
ok(d>1,'poi un canale buono si vede: la schermata non resta sopra',d); ok(not any('non disponibile' in x.lower() for x in txt()),'e il messaggio non c e piu',txt()[:8])
back(); ok(not crash(),'nessuna chiusura',sh('logcat -d -b crash')[:1500])
# «Partite fluide» (x.fluid): sulla TV simulata lo schermo ha solo i 60 Hz, quindi si controlla che non rompa niente e cosa dice l'app al pannello
def dice(k):
    m=re.findall(k.replace('.','\\.')+r'\\?":\\?"([\w/]*)',open('srv.log').read()); return m[-1] if m else ''
start(dict(O['mt'],**{'x.fluid':'on'})); tap('Canale Due',6); tap('Canale Due',9); d,_=moving('fluide')
ok(d>1,'Partite fluide accesa: il canale in diretta si vede',d); ok('Player' in cur(),'Partite fluide: si e nel lettore',cur()); ok(not crash(),'Partite fluide: nessuna chiusura',sh('logcat -d -b crash')[:1500])
key('KEYCODE_DPAD_DOWN',5); d,_=moving('fluide-zap'); ok(d>1,'Partite fluide: cambiando canale si vede ancora',d)
back(); back(); home(); time.sleep(70)
ok(dice('x.fluid')=='on','Partite fluide: l app dice al pannello che la voce e accesa',dice('x.fluid')); ok(re.match(r'^\d{2,3}(/50)?$',dice('_hz') or '') is not None,'Partite fluide: l app dice a quanti Hz e lo schermo',dice('_hz'))
ok(not crash(),'Partite fluide: nessuna chiusura alla fine',sh('logcat -d -b crash')[:1500])
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
