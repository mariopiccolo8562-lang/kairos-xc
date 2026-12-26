# E. CAMBI DI CANALE A RAFFICA: 60 cambi veloci e 15 entrate e uscite dallo schermo intero, con «x.fermo» accesa e canali di ogni genere
# (buoni, fermi, lenti, che mancano). Niente chiusure, un solo collegamento per volta appena ci si ferma, memoria che non cresce senza fine.
exec(open('prova/comuni27.py').read())
regole({50:{'ts':'vivo','hls':'ok'},81:{'ts':'vivo','hls':'ok'},82:{'ts':'vivo','hls':'404'},83:{'ts':'rotto27','hls':'ok'},84:{'ts':'vivo','hls':'403'},85:{'ts':'404','hls':'404'},86:{'ts':'vivo','hls':'muto'},87:{'ts':'lento5','hls':'404'}})
def pid(): return (sh('pidof '+P).split() or [''])[0]
def peso(): # (memoria PSS in MB dopo la pulizia, fili, file aperti) dell'app
    p=pid(); sh(f'kill -10 {p}'); time.sleep(3); t=sh('dumpsys meminfo '+P); m=re.search(r'TOTAL(?: PSS)?:?\s+(\d+)',t)
    return round(int(m[1])/1024) if m else 0,int((re.findall(r'Threads:\s+(\d+)',sh(f'cat /proc/{p}/status')) or [0])[0]),len(sh(f'ls /proc/{p}/fd').split())
def picco(a): return max([int(x) for x in re.findall(r'^COLLEGATI (\d+)',log()[a:],re.M)] or [0])
def cambi(q,nome): # [q] cambi, un po' uno per uno e un po' tutti insieme, avanti e indietro
    global massimo
    a=len(log()); i=0; giu=False
    while i<q:
        k='20' if giu else '19'; r=(1,1,3,1,5,1,1,2)[i%8]; r=min(r,q-i); sh('input keyevent '+' '.join([k]*r)); i+=r; time.sleep((0.1,0.4,0.9,0.2,0.6,1.3,0.1,0.3)[i%8])
        if i%20<r: giu=not giu
        if 'Player' not in cur(): print('   uscito dal lettore al cambio',i,cur()); break
    ok('Player' in cur(),f'{nome}: dopo {q} cambi il lettore è ancora aperto',cur()); time.sleep(10); n=aperti(); massimo=max(massimo,picco(a)); print(f'   {nome}: aperture {len(re.findall(r"^APRE ",log()[a:],re.M))}, collegamenti insieme al massimo {picco(a)}, dopo 10 secondi fermi {n}'); ok(n<=1,f'{nome}: un solo collegamento appena ci si ferma',n)
massimo=0
def vai(c): p=trova(c); return tocca(p) if p else 0
radice()
# il metro: gli stessi cambi con la 4.1.24 (quanti collegamenti insieme vede il fornitore durante la raffica)
installa('v24.apk',False); start({**MT,'preview':'off'}); vai('Zap Uno'); time.sleep(8); a=len(log()); cambi(60,'4.1.24 (metro)'); vecchio=picco(a); lista(); massimo=0
installa('nuova.apk',False); radice(); sh('logcat -G 8M; logcat -c'); start({**MT,'preview':'off'}); p0=pid()
t0=vai('Zap Uno'); t=partenza(t0,30); print('   primo canale',t); ok(t<20,'il primo canale parte',t)
cambi(20,'riscaldamento'); m0=peso(); print('   peso all\'inizio (MB, fili, file)',m0)
cambi(60,'primo giro'); m1=peso(); print('   peso dopo 60 cambi',m1)
lista(); time.sleep(8); ok(aperti()==0,'nella lista (senza anteprima) nessun collegamento resta aperto',aperti())
# 15 entrate e uscite, qualcuna prima ancora che l'immagine arrivi
a=len(log()); N=['Zap Uno','Zap Due','Zap Fermo','Zap Tre','Canale Vivo']; dove={c:trova(c) for c in N}
for i in range(15):
    c=N[i%5]; tocca(dove[c]); time.sleep((0.6,2.5,6,1.2,4)[(i+i//5)%5]); key('KEYCODE_BACK',0.5)
    if 'Player' in cur(): key('KEYCODE_BACK',1)
    if i%5==4: print('   entrata',i+1,cur(),'aperti',aperti())
    if 'Live' not in cur(): lista(); dove={c:trova(c) for c in N}
time.sleep(10); print('   entrate e uscite: collegamenti insieme al massimo',picco(a),'alla fine',aperti()); ok(aperti()==0,'dopo 15 entrate e uscite nessun collegamento resta aperto',aperti()); m2=peso(); print('   peso dopo le entrate',m2)
vai('Zap Uno'); time.sleep(8); cambi(60,'secondo giro'); m3=peso(); print('   peso dopo altri 60 cambi',m3); lista()
vai('Zap Uno'); time.sleep(8); cambi(60,'terzo giro'); m4=peso(); print('   peso dopo altri 60 cambi',m4)
ok(m4[0]-m1[0]<60,'la memoria non cresce senza fine (dal primo al terzo giro)',(m0,m1,m2,m3,m4)); ok(m4[1]-m1[1]<15,'i fili non crescono senza fine',(m0,m1,m2,m3,m4)); ok(m4[2]-m1[2]<40,'i file aperti non crescono senza fine',(m0,m1,m2,m3,m4))
lista(); t0=vai('Canale Vivo'); t=partenza(t0,30); s,k=guarda(12); print('   alla fine un canale buono parte dopo',t,'s; si muove',s,'su',k); ok(t<20 and s>=k-1,'alla fine un canale buono parte e va',(t,s,k)); ok(aperti()==1,'alla fine un solo collegamento',aperti())
print('   collegamenti insieme durante le raffiche: 4.1.24',vecchio,', nuova',massimo); ok(massimo<=vecchio+1,'durante la raffica non più collegamenti insieme della 4.1.24 (al massimo uno in più, per un attimo)',(vecchio,massimo))
ok(pid()==p0,'l\'app è sempre la stessa: mai chiusa e riaperta',(p0,pid())); lista(); key('KEYCODE_HOME',8); ok(aperti()==0,'app in sottofondo: nessun collegamento',aperti())

fine('zapping')
