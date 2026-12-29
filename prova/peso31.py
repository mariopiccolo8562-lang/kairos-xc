# S. QUANTO PESA (il titolare: «la xc si appesantisce?»). La 4.1.29 e la nuova sulla stessa TV simulata, nello stesso modo: secondi di apertura a
# freddo (Android stesso, sei volte, si tiene la metà), memoria nei menu e guardando, secondi per vedere un canale, grandezza del file.
exec(open('prova/comuni29.py').read())
def meta(v): v=sorted(v); return v[len(v)//2]
def mem(): return int((re.findall(r'TOTAL(?: PSS)?:?\s+(\d+)',sh('dumpsys meminfo '+P)) or [0])[0])//1024
R={}; radice(); pannello(); regole(VIVI)
for giro in (1,2):
    for app in ('p29','nuova'):
        installa(app+'.apk',False); radice(); start(prof(preview='off')); time.sleep(20); a=[]
        for _ in range(6): sh('am force-stop '+P); time.sleep(3); a.append(int((re.findall(r'TotalTime: (\d+)',sh(f'am start -W -n {P}/com.kairos.xc.ActivationActivity')) or [99999])[0])); time.sleep(4)
        tap('live',5); time.sleep(15); m=[]; 
        for _ in range(3): m.append(mem()); time.sleep(4)
        v=[]; g=[]
        for c in ('Canale Vivo','Canale Secondo','Canale Vivo'): p=trova(c); t0=tocca(p); v.append(muove(t0,45)); time.sleep(12); g.append(mem()); lista(); time.sleep(2)
        R[(app,giro)]=(meta(a),meta(m),meta(g),meta(v)); print(f'   giro {giro}, {app} {ver()}: apertura {meta(a)} ms {a}; memoria nei menu {meta(m)} MB, guardando {meta(g)} MB; canale {meta(v)} s; file {os.path.getsize(app+".apk")/1e6:.2f} MB')
def med(app,i): return (R[(app,1)][i]+R[(app,2)][i])/2
ok(med('nuova',0)<=med('p29',0)*1.15+80,'apertura: non più lenta della 4.1.29',(med('p29',0),med('nuova',0))); ok(med('nuova',1)<=med('p29',1)*1.08+4,'memoria nei menu: come la 4.1.29',(med('p29',1),med('nuova',1)))
ok(med('nuova',2)<=med('p29',2)*1.08+6,'memoria guardando: come la 4.1.29',(med('p29',2),med('nuova',2))); ok(med('nuova',3)<=med('p29',3)+1.5,'il canale si vede presto come nella 4.1.29',(med('p29',3),med('nuova',3)))
ok(os.path.getsize('nuova.apk')<=os.path.getsize('p29.apk')*1.03,'il file non cresce',(os.path.getsize('p29.apk'),os.path.getsize('nuova.apk'))); fine('peso31')
