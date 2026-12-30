# film e serie: locandine nella griglia, scheda, video che si muove, con ogni profilo e opzione
src=open('prova/cadute.py').read(); exec(src[:src.index("for nm in ('mt+t'")])
O['mtp']=dict(O['mt'],**{'p.start':'8','lite':'max'})
def foto(): return len(re.findall(r'^FOTO ',open('srv.log').read(),re.M))
def viola(name): # quanta parte dello schermo ha il colore della locandina finta
    shot(name); f=f'{n:02d}-{name}.png'; a=sp.run(['ffmpeg','-v','error','-i',f,'-vf','scale=160:90,format=rgb24','-f','rawvideo','-'],capture_output=True).stdout
    return sum(1 for i in range(0,len(a),3) if a[i]>200 and a[i+1]<60 and a[i+2]>200)
for nm in ('base','mt','mtm','mtp','mxp','mt+tune','mt+d','mt+q','mt+a','mt+v','mt+t'):
    start(O.get(nm,{})); back(); home(); f0=foto(); tap('film',6); v=viola('film-'+nm.replace('+','-')); ok(v>60,nm+': locandine dei film a video',(v,foto()-f0,txt()[:30]))
    a=len(apre()); tap('Azione Pura (2024)',5); t=txt(); shot('scheda-'+nm.replace('+','-')); b=next((x for x in t if x.startswith(('Guarda','Riprendi','Rivedi'))),None); ok(bool(b),nm+': si apre la scheda',t[:20])
    tap(b or 'Guarda',9); d,_=moving('video-'+nm.replace('+','-')); o=[q[0] for q in apre()[a:]]; print('  ',nm,cur(),o,'movimento',round(d,1)); ok(d>1,nm+': il film si vede',(d,cur(),txt()[:15]))
    for _ in range(4):
        if 'Home' not in cur(): key('KEYCODE_BACK',2)
    home(); ok(tap('series',6),nm+': si apre Serie',txt()[:20]); ok(viola('serie-'+nm.replace('+','-'))>60,nm+': locandine delle serie a video',txt()[:20])
    a=len(apre()); ok(tap('Serie Normale',6),nm+': si apre la serie',txt()[:20]); t=txt(); shot('serie-scheda-'+nm.replace('+','-')); ok(any('Episodio' in x for x in t),nm+': si vedono gli episodi',t[:25])
    if tap('Episodio 1',10,True): d,_=moving('episodio-'+nm.replace('+','-')); print('  ',nm,'episodio',cur(),[q[0] for q in apre()[a:]],round(d,1)); ok(d>1,nm+': l episodio si vede',(d,cur(),txt()[:15]))
    for _ in range(4):
        if 'Home' not in cur(): key('KEYCODE_BACK',2)
    key('KEYCODE_BACK',2); ok(not crash(),nm+': nessuna chiusura',sh('logcat -d -b crash')[:1200])
open('logcat.log','w').write(sh('logcat -d -t 6000')); print('ERRORI:',bad); sys.exit(1 if bad else 0)
