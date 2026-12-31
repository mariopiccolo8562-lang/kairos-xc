# L. VISIONE LUNGA (31 dicembre 2026; il titolare: «la XC prova si riavvia da sola durante la visione dopo 50 minuti»). Un canale a schermo intero per
# 70 minuti senza toccare niente. Ogni mezzo minuto: l'app è sempre lo stesso processo? è ancora nel lettore? quanta memoria usa? Ogni cinque: il video si
# muove? Se l'app si chiude o riparte si scrive perché, com'è detto da Android (exit-info, registro dei guasti, memoria).
exec(open('prova/comuni29.py').read())
MIN=70
def mem():
    t=sh('dumpsys meminfo '+P); g=lambda k:int((re.findall(k+r':?\s+(\d+)',t) or [0])[0])//1024
    return g(r'TOTAL(?: PSS)?'),g(r'Java Heap'),g(r'Native Heap')
def pid(): return sh('pidof '+P).split()
def perche(): # che cosa ha scritto Android
    print('   --- exit-info'); print(sh('dumpsys activity exit-info '+P)[:2500]); print('   --- guasti'); print(sh('logcat -d -b crash')[-3500:])
    print('   --- registro'); print('\n'.join(x for x in sh('logcat -d').splitlines() if re.search(r'lowmemorykiller|am_kill|am_proc_died|Process .*died|Force finishing|OutOfMemory|FATAL|has died',x))[-3000:])
# «mtc» = il fornitore chiude il collegamento ogni 40 secondi: in settanta minuti l'app lo riapre un centinaio di volte, e se a ogni riapertura resta indietro qualcosa si vede
if Q=='mtc': VIVI={**VIVI,50:{'ts':'chiude40','hls':'ok'}}
radice(); pannello(); regole(VIVI); sh('settings put system screen_off_timeout 2147483647; svc power stayon true'); installa('nuova.apk',False); radice(); start(prof(preview='off')); l0=len(log())
p=trova('Canale Vivo')
if not p: shot('lista'); print('ERRORE il canale non è in lista'); sys.exit(1)
t0=tocca(p); ok(muove(t0,60)<999,'il canale parte'); time.sleep(20)
P0=pid(); W0=cur(); M=[mem()]; ok(bool(P0) and 'Player' in W0,'app nel lettore',(P0,W0)); print(f'   {ver()} processo {P0} schermata {W0} memoria {M[0]}')
via=None; fermi=0; prove=0; giro=0
while time.time()-t0<MIN*60 and not via:
    time.sleep(30); giro+=1; m=round((time.time()-t0)/60,1); q=pid(); w=cur() or cur()
    if not set(P0)&set(q): via=f'processo cambiato a {m} minuti: {P0} -> {q}'
    elif 'Player' not in w: time.sleep(3); w=cur(); via=None if 'Player' in w else f'uscita dal lettore a {m} minuti: {w}'
    M.append(mem())
    if giro%10==0 and not via: prove+=1; s=simuove() or simuove() or simuove(); fermi+=not s; print(f'   minuto {m}: memoria tutta/java/nativa {M[-1]} MB, video {"si muove" if s else "FERMO"}, aperture {len(tocchi(l0,50))}',flush=True)
ok(not via,f'{MIN} minuti di visione senza chiudersi né ripartire',via)
if via: shot('via'); print('   scritte',txt()[:30]); perche()
ok(not crash(),'nessun guasto scritto da Android'); ok(fermi==0,'il video si muove a ogni controllo',(fermi,prove))
a=sorted(x[0] for x in M[4:14] if x[0]); z=sorted(x[0] for x in M[-10:] if x[0])
if a and z: A,Z=a[len(a)//2],z[len(z)//2]; ok(Z<=A*1.25+15,'la memoria non continua a crescere',(A,Z)); print(f'   memoria: dopo i primi minuti {A} MB, alla fine {Z} MB; java {M[4][1]} -> {M[-1][1]}, nativa {M[4][2]} -> {M[-1][2]}')
fine('lunga38')
