# U. LA TV SPENTA CON LA CHIAVETTA ACCESA (4.1.29). Una TV simulata non ha un cavo HDMI né una TV da spegnere: qui si prova quello che si può.
#  1. L'HDMI da solo non ferma mai il canale: l'avviso che Android manda quando l'HDMI si stacca («HDMI_AUDIO_PLUG») lo mandiamo noi, da root,
#     e lo schermo resta acceso. Per più di quattro minuti (la regola ne aspetta tre) il canale va avanti con lo stesso collegamento; al
#     pannello arriva una riga sola, «TV forse spenta: segnale non sicuro, la visione continua». Poi l'HDMI torna: non cambia niente.
#     Perché l'app creda all'HDMI il dispositivo deve dire di essere una chiavetta (ro.hdmi.device_type = 4): lo si scrive prima di aprirla.
#  2. Schermo spento e standby: il canale si ferma e la linea si libera.
# NON SI PUÒ PROVARE QUI, e lo si dice: lo schermo spento con l'app che resta davanti (la chiavetta che non se ne accorge), cioè la strada dei
# tre minuti di TvGuardia fino in fondo. Sulla TV simulata, appena va in standby, Android ferma la schermata da sé: il canale si chiude subito,
# per la strada di sempre. La regola dei due segnali per tre minuti la controllano le prove del codice (TvSpentaTest).
exec(open('prova/comuni29.py').read())
DUBBIO='TV forse spenta: segnale non sicuro, la visione continua'; FERMA='TV spenta: visione fermata, linea libera'
def hdmi(su): return sh(f'am broadcast -a android.media.action.HDMI_AUDIO_PLUG --ei android.media.extra.AUDIO_PLUG_STATE {1 if su else 0}')
radice(); sh('setenforce 0'); print('   HDMI, che cosa dice il dispositivo prima:',repr(sh('getprop ro.hdmi.device_type').strip())); sh('setprop ro.hdmi.device_type 4'); tipo=sh('getprop ro.hdmi.device_type').strip(); print('   e adesso:',repr(tipo)); prepara(); start(prof(preview='off'))
def tieni(nome,secondi,n,l0,s0): # il canale va avanti per [secondi], con lo stesso collegamento. A canale che va l'app manda un battito ogni 40 secondi
    t0=time.time(); k=[]
    while time.time()-t0<secondi: k.append(int(simuove())); time.sleep(4)
    ok(sum(k)>=0.9*len(k),f'{nome}: l\'immagine continua per {secondi} secondi',k); ok(not colleg(l0),f'{nome}: stesso collegamento, mai chiuso né riaperto',colleg(l0)); v=[e for e in visioni(l0) if e['sid']==s0]; ok(len(v)>=max(1,secondi//40) and not saluti(l0),f'{nome}: il pannello lo vede sempre in visione, nessun saluto',(len(v),saluti(l0))); return f'{sum(k)} su {len(k)}'
W='Vlc' if Q=='vlc' else 'Player'
guardo('Canale Vivo','HDMI'); s0=sidora(); o=hdmi(True); print('   avviso «HDMI collegato»:',o.strip()[-120:]); ok('Broadcast completed' in o,'la TV simulata accetta l\'avviso dell\'HDMI',o); time.sleep(5)
l0=len(log()); hdmi(False); f=tieni('HDMI staccato, schermo acceso',255,50,l0,s0); r=righe29(l0); print('   righe',r); d=[x for x in r if x[0]==DUBBIO]
ok(not [x for x in r if x[0]==FERMA],'HDMI staccato: la visione non si ferma mai',r); ok(W in cur() and not scritte(),'HDMI staccato: nessuna scritta sul canale',(cur(),scritte()))
if tipo=='4': ok(len(d)==1,'HDMI staccato: al pannello arriva una riga sola, «segnale non sicuro»',r)
else: nota(len(d)==1,'HDMI staccato: la riga «segnale non sicuro» non è provata, il dispositivo non si lascia dichiarare chiavetta',(tipo,r))
misura29('HDMI staccato da solo',**{'immagine':f,'collegamenti chiusi':len(colleg(l0)),'righe «segnale non sicuro»':len(d)})
l1=len(log()); hdmi(True); time.sleep(3); f=tieni('HDMI tornato',40,50,l1,s0)
# --- 2. standby
s0=sidora(); l2=len(log()); t0=time.time(); sh('input keyevent KEYCODE_SLEEP'); g=fino(lambda:saluti(l2,s0),200,1); c=fino(lambda:[x for x in colleg(l2,50) if x[1]=='-'],30); ts=round(g[0]['t']-t0,1) if g else None; tc=round(c[0][0]-t0,1) if c else None
print('   schermo:',re.findall(r'mWakefulness=\w+|Display Power: state=\w+',sh('dumpsys power'))[:3]); ok(tc is not None and tc<=200,'schermo spento e standby: il canale si ferma e la linea si libera',tc); ok(ts is not None,'schermo spento e standby: il pannello lo sa',ts); time.sleep(60); ok(not [x for x in colleg(l2) if x[1]=='+'] and not visioni(l2),'schermo spento e standby: per un minuto non riparte niente',(colleg(l2),visioni(l2)))
print('   per quale strada:','TvGuardia (tre minuti)' if [x for x in righe29(l2) if x[0]==FERMA] else 'la schermata fermata da Android, quella di sempre'); misura29('schermo spento e standby',saluto=ts,chiusura=tc)
l3=len(log()); t3=time.time(); sveglia(); t=muove(t3,45) if fino(lambda:W in cur(),8) else None; ok(t is not None and t<999,'risveglio: il canale riparte da solo',(cur(),scritte())); misura29('risveglio',**{'in onda dopo':t})
chiudi29('tvspenta')
