# doppio OK veloce: quanti secondi prima che il video a schermo intero si muova (server a velocità vera)
src=open('prova/cadute.py').read(); exec(src[:src.index("for nm in ('mt+t'")])
O['mtp']=dict(O['mt'],**{'p.start':'8','lite':'max'}); ris={}
def scatto(): return sp.run(['ffmpeg','-v','error','-i','-','-vf','scale=32:18,format=gray','-f','rawvideo','-'],input=adb('exec-out','screencap','-p'),capture_output=True).stdout
for nm in ('mt','mt+t','mtm','mtm+t','mxp+t'):
    for giro_n in (1,2):
        start(O[nm]); c=[a for a in nodes() if a[0]=='Canale Due']
        if not c: ok(False,nm+': canale in lista',txt()[:20]); continue
        b=c[0][2]; t=f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'; a0=len(apre()); t0=time.time(); sh(t+'; sleep 1; '+t); prev=None; moved=0; first=0; serie=[]
        while time.time()-t0<22:
            g=scatto(); now=round(time.time()-t0,1)
            if prev: m=diff(prev,g)>1 and max(full(g))>20; serie.append((now,int(m))); 
            if prev and m and not first: first=now
            prev=g
        fermi=sum(1 for x,m in serie if first and x>first and not m); ris.setdefault(nm,[]).append(first)
        print('  ',nm,'giro',giro_n,'si muove dopo',first,'fermi dopo',fermi,cur(),'aperture',[q[0] for q in apre()[a0:]]); ok(first>0,nm+': parte',serie[-5:]); ok(len(apre()[a0:])==1 and 'Over' in cur(),nm+': canale aperto una volta sola',apre()[a0:]); back()
print('   riepilogo',ris); ok(all(abs(sum(ris[k])-sum(ris['mt']))/2<2 for k in ('mtm','mtp') if k in ris and 'mt' in ris),'Medio e Piano partono come Ottimale',ris); ok(not crash(),'nessuna chiusura')
print('ERRORI:',bad); sys.exit(1 if bad else 0)
