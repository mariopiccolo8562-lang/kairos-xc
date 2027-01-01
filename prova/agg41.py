# G. LA SCHERMATA DELL'AGGIORNAMENTO OBBLIGATORIO della 4.1.41 (1 gennaio 2027: «che cazzo è? non riesce ad aggiornare»): il file che non risponde, poi lo scaricamento
# lento. Si deve leggere perché si è fermato, poi la percentuale che sale, e alla fine si apre l'installazione. Si passa alla 4.1.42, che è anche il ritorno alla 4.1.36.
import shutil
s0=open('prova/aggiorna.py').read(); exec(s0[:s0.index("radice(); certificato(); print(")])
NUOVA='4.1.42'; radice(); certificato()
sh('settings put global policy_control immersive.preconfirms=*; settings put secure install_non_market_apps 1; settings put global package_verifier_enable 0; settings put global verifier_verify_adb_installs 0')
installa('nuova.apk',False); ok('41' in ver(),'si parte dalla 4.1.41',ver()); radice(); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); regole(BUONO); start(RC); home()
shutil.copy('r29.apk','x.apk'); os.replace('x.apk','nuova.apk'); open('nuova.txt','w').write(NUOVA)
open('rotto.txt','w').write('1'); json.dump({'v':NUOVA,'attesa':1,'t':int(time.time())},open('lock.tmp','w')); os.replace('lock.tmp','lock.json')
def leggi(limite,basta):
    v=[]; t0=time.time()
    while time.time()-t0<limite:
        for x in txt():
            if re.search('scaric|fermato|riuscit|pronta|%',x,re.I) and x not in v: v.append(x); print('  ',round(time.time()-t0),'s:',x,flush=True)
        if basta(v): break
        time.sleep(1)
    return v
v=leggi(150,lambda v:any('fermato' in x for x in v)); shot('fermato'); print('   scarichi',re.findall(r'^SCARICO .*',log(),re.M)[-6:]); ok(any('fermato' in x and 'Aggiorna ora' in x for x in v),'il file non risponde: la schermata dice perché e che cosa premere',(v,txt()[:12]))
os.remove('rotto.txt'); open('lento.txt','w').write('1'); sh('am force-stop '+P); time.sleep(2); home() # riaperta: lo scaricamento parte di nascosto e la schermata dell'obbligo dice a che punto è
v=leggi(240,lambda v:'nstall' in cur()); shot('in-corso'); num=[int(q) for x in v for q in re.findall(r'(\d+) ?%',x)]; print('   percentuali',num); ok(len(set(num))>=3 and num==sorted(num),'la percentuale si vede e sale',(num,v))
ok('nstall' in cur(),'finito lo scaricamento si apre da sola l\'installazione',(cur(),txt()[:12])); ok(installatore(),'si installa',ver()); os.remove('lento.txt'); os.remove('lock.json')
for q in ('DONE','Done','FINE'):
    if q in txt(): tap(q,2)
home(); time.sleep(15); lista(); tap('Canale Due',6); tap('Canale Due',8); s,k=guarda(8); ok('Player' in cur() and s>=k-1,'dopo l\'aggiornamento il canale si vede',(cur(),s,k)); fine('agg41')
