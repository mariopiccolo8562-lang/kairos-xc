#!/usr/bin/env python3
# Prova dei giudizi di giudizi5.py, senza TV: registri del fornitore scritti apposta. Ogni giudizio deve restare verde con la visione giusta e
# diventare rosso con quella sbagliata, se no la scena sulla TV simulata non vedrebbe il difetto. La lancia banco27.yml prima di tutto il
# resto; a mano: python3 prova/giudizi5_prova.py
import os,sys
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'giudizi5.py')).read())
T=1000.0
def reg(*r): # («ts»,da,a|None,come) TS aperto e chiuso; («ts!»,t,codice) TS rifiutato; («h»,t,come) lista; («m»,da,a) lista muta; («p»,t) pezzo
    e=[]; n=0
    for x in r:
        if x[0]=='ts':
            n+=1; e+=[(x[1],0,f'APRE 7.ts {T+x[1]:.1f} {x[3]}'),(x[1],1,f'COLLEGATI 1 +7.ts {T+x[1]:.1f} #{n}')]
            if x[2] is not None: e.append((x[2],0,f'COLLEGATI 0 -7.ts {T+x[2]:.1f} #{n}'))
        if x[0]=='ts!': e.append((x[1],0,f'APRE 7.ts {T+x[1]:.1f} {x[2]}'))
        if x[0]=='h': e.append((x[1],2,f'APRE 7.m3u8 {T+x[1]:.1f} {x[2]}'))
        if x[0]=='m': e.append((x[1],2,f'APRE 7.m3u8 {T+x[1]:.1f} muto')); (e.append((x[2],0,f'MUTOCHIUSO 7.m3u8 {T+x[2]:.1f}')) if x[2] is not None else None)
        if x[0]=='p': e.append((x[1],3,f'PEZZO 7 12 {T+x[1]:.1f} '))
    return storia('\n'.join(['APRE 8.ts 1.0 vivo']+[q for _,_,q in sorted(e,key=lambda q:q[:2])]),7,T)
def vis(t,*r,**k): return {**dict(t=t,S=reg(*r),msg=[],w=True,s=7,k=7,tol=0),**k}
fatti=rotti=0
def prova(nome,V,rosso=None): # [rosso] = pezzo del nome del giudizio che deve fallire; None = devono essere tutti verdi
    global fatti,rotti
    no=[v.nome for v in V if not v.bene]; bene=(not no) if rosso is None else any(rosso in q for q in no); fatti+=1; rotti+=not bene
    print(('OK   ' if bene else 'ERRORE ')+nome+(f' → rosso «{rosso}»' if rosso else ' → verde'),'' if bene else no)
suH=[('p',5.9),('p',6.0),('p',6.1)]; D3=[('h',3.1,'ok'),('p',3.2)]; A=lambda D,**k:cambia(D,'k','ts','hls',9,**k); B=lambda D,**k:cambia(D,'k','hls','ts',9,**k)
buona=[('ts',0.1,5.1,'muto'),*D3,('h',5.9,'ok'),*suH]
prova('scena 1 giusta',A(vis(7.4,*buona)))
prova('scena 1, regola di prima (27 s)',A(vis(27.0,('ts',0.1,25.1,'muto'),('h',10.0,'ok'),('p',10.1),('h',25.9,'ok'),('p',26.0),('p',26.1))),'immagine entro')
prova('scena 1, regola di prima: TS lasciato tardi',A(vis(12.0,('ts',0.1,10.1,'muto'),*D3,('h',10.9,'ok'),('p',11.0),('p',11.1))),'lasciato entro')
prova('scena 1, mai immagine',A(vis(999,('ts',0.1,None,'muto'))),'il canale si vede')
prova('scena 1, mai il cambio',A(vis(999,('ts',0.1,None,'muto'),*D3)),'passa a HLS')
prova('scena 1, cambio troppo presto',A(vis(4.5,('ts',0.1,3.0,'muto'),('h',2.7,'ok'),('h',3.8,'ok'),*suH)),'non prima di')
prova('scena 1, avanti e indietro',A(vis(8.9,*buona,('ts',7.0,7.8,'muto'),('h',8.1,'ok'),('p',8.2))),'un cambio solo')
prova('scena 1, due collegamenti insieme',A(vis(7.4,('ts',0.1,9.0,'muto'),('h',5.9,'ok'),*suH)),'due collegamenti')
prova('scena 1, senza domanda',A(vis(7.4,('ts',0.1,5.1,'muto'),('h',5.9,'ok'),*suH)),'una volta sola se')
prova('scena 1, domanda tardi',A(vis(7.4,('ts',0.1,5.6,'muto'),('h',5.0,'ok'),('h',6.0,'ok'),*suH)),'verso i 3 s')
prova('scena 1, con un messaggio',A(vis(7.4,*buona,msg=['Canale non disponibile'])),'nessun messaggio')
prova('scena 1, l\'immagine poi si ferma',A(vis(7.4,*buona,s=3)),'continua')
prova('scena 1, schermo nero misurato',A(vis(8.6,*buona,prima=7.3)))
prova('scena 1, nero troppo a lungo',A(vis(8.9,*buona,prima=8.7)),'schermo nero per al massimo 8 s')
prova('scena 2 giusta',B(vis(7.2,('m',0.1,5.1),('ts',5.9,None,'vivo'))))
prova('scena 2, regola di prima',B(vis(17.0,('m',0.1,15.1),('ts',15.9,None,'vivo'))),'lasciato entro')
prova('scena 2, il TS si prova mentre l\'HLS è aperto',B(vis(7.2,('m',0.1,5.1),('ts',3.0,3.4,'vivo'),('ts',5.9,None,'vivo'))),'chiuso prima di aprire TS')
prova('scena 2, poi torna a chiedere l\'HLS',B(vis(7.2,('m',0.1,5.1),('ts',5.9,None,'vivo'),('h',9.0,'muto'))),'niente più HLS')
Q3=lambda D:cambia(D,'k','hls','ts',5,lascia=None,apre=3.0)
prova('scena 3 giusta',Q3(vis(2.4,('h',0.1,'404'),('ts',1.1,None,'vivo'))))
prova('scena 3, si aspetta lo stesso',Q3(vis(7.5,('h',0.1,'404'),('h',2.1,'404'),('ts',5.9,None,'vivo'))),'chiesto entro')
prova('scena 3, resta nero',Q3(vis(999,('h',0.1,'404'),('h',2.1,'404'))),'passa a TS')
Q4=lambda D:cambia(D,'k','ts','hls',11)
prova('scena 4 giusta',Q4(vis(8.8,('ts',0.1,5.1,'muto'),('h',3.1,'458'),('h',5.9,'458'),('h',7.0,'ok'),('p',7.1),('p',7.2))))
prova('scena 4, con «occupato» non si cambia',Q4(vis(999,('ts',0.1,None,'muto'),('h',3.1,'458'))),'passa a HLS')
prova('scena 4, esce «Collegamento rifiutato»',Q4(vis(8.8,('ts',0.1,5.1,'muto'),('h',3.1,'458'),('h',5.9,'ok'),('p',7.1),msg=['Collegamento rifiutato'])),'nessun messaggio')
L4=lambda D:libera(D,'k')
prova('scena 4, il TS si chiude prima e la linea è libera',L4(vis(7.0,('ts',0.1,5.3,'muto'),('h',3.1,'458'),('h',5.9,'ok'),('p',6.0),('p',6.1))))
prova('scena 4, il TS si chiude mentre si chiede l\'HLS',L4(vis(7.7,('ts',0.1,5.9,'muto'),('h',3.1,'458'),('h',5.9,'ok'),('p',6.0),('p',6.1))),'già chiuso da')
prova('scena 4, dopo il cambio ancora «occupato»',L4(vis(7.7,('ts',0.1,5.3,'muto'),('h',3.1,'458'),('h',5.9,'458'),('h',6.9,'ok'),('p',7.0))),'mai «linea occupata»')
prova('scena 4, mai il cambio',L4(vis(999,('ts',0.1,None,'muto'),('h',3.1,'458'))),'già chiuso da')
R=lambda D,**k:resta(D,'k',8.5,5.5,**k)
prova('scena 5 giusta',R(vis(6.4,('ts',0.1,None,'grosso6'),*D3)))
prova('scena 5, ricomincia da capo sull\'HLS a 5 s (la 3.5.0)',R(vis(7.4,('ts',0.1,5.1,'grosso6'),*D3,('h',5.9,'ok'),*suH)),'un solo collegamento')
prova('scena 5, ricomincia da capo sul TS',R(vis(12.4,('ts',0.1,5.1,'grosso6'),('ts',5.9,None,'grosso6'))),'un solo collegamento')
prova('scena 5, passa all\'HLS',R(vis(7.4,('ts',0.1,5.1,'grosso6'),('h',5.9,'ok'),*suH)),'non si passa')
prova('scena 5, il server finto non era lento',R(vis(1.4,('ts',0.1,None,'grosso6'))),'la scena è vera')
Q5=lambda D:cambia(D,'k','ts','hls',11.5,lascia=(6.5,8.8),apre=10.2)
prova('scena 5 ter giusta',Q5(vis(9.5,('ts',0.1,7.2,'grosso14'),*D3,('h',8.0,'ok'),('p',8.1),('p',8.2))))
prova('scena 5 ter, non aspetta i dati',Q5(vis(7.5,('ts',0.1,5.1,'grosso14'),*D3,('h',5.9,'ok'),*suH)),'non prima di')
prova('scena 5 ter, aspetta per sempre',Q5(vis(14.5,('ts',0.1,None,'grosso14'),*D3)),'immagine entro')
prova('scena 6, il TS si sveglia e si torna indietro',A(vis(7.5,*buona,('ts',8.6,None,'tardi8'))),'un cambio solo')
prova('scena 6 bis giusta',resta(vis(8.6,('ts',0.1,None,'tardi8'),('h',3.1,'404')),'k',11,7.5,domanda=True))
prova('scena 6 bis, cambia con l\'HLS che manca',resta(vis(18.0,('ts',0.1,5.1,'tardi8'),('h',3.1,'404'),('h',5.9,'404'),('ts',7.0,None,'tardi8')),'k',11,7.5,domanda=True),'un solo collegamento')
Q6=lambda D:torna(D,'k',30)
prova('scena 6 ter giusta',Q6(vis(22.5,('ts',0.1,6.6,'tardi8'),('m',3.1,6.6),('m',7.4,12.4),('ts',13.2,None,'tardi8'))))
prova('scena 6 ter, rimbalza',Q6(vis(29.5,('ts',0.1,5.1,'tardi8'),('m',5.9,10.9),('ts',11.7,16.7,'tardi8'),('m',17.5,20.0),('ts',20.8,None,'tardi8'))),'una prova dell')
prova('scena 8 giusta',subito(vis(1.7,('h',0.1,'ok'),('p',0.2),('p',0.3)),'k','hls',5))
prova('scena 8, si riparte dal TS nero',subito(vis(7.5,*buona),'k','hls',5),'la prima richiesta è HLS')
prova('scena 8, chiusa e riaperta parte ancora dall\'HLS',A(vis(1.7,('h',0.1,'ok'),('p',0.2),('p',0.3))),'si parte dal formato del pannello')
prova('canale buono, ma l\'app chiede l\'HLS',subito(vis(1.7,('ts',0.1,None,'vivo'),*D3),'k','ts',8),'HLS non si chiede mai')
prova('scena 9 giusta, riaperto allargando',A(vis(7.9,('ts',0.1,2.1,'muto'),('ts',2.5,5.2,'muto'),*D3,('h',5.9,'ok'),*suH),aperture=2))
prova('scena 9, i secondi ricominciano allargando',A(vis(9.6,('ts',0.1,2.1,'muto'),('ts',2.5,7.6,'muto'),('h',5.5,'ok'),('h',8.4,'ok'),('p',8.5),('p',8.6)),aperture=2),'lasciato entro')
U=lambda *r,tH=4.0:uscita(reg(*r),'k',tH,45)
prova('scena 12 giusta',U(('ts',0.1,4.1,'muto'),*D3))
prova('scena 12, il cambio parte lo stesso',U(('ts',0.1,4.1,'muto'),*D3,('h',5.9,'ok'),*suH),'nessuna richiesta')
prova('scena 12, il collegamento resta aperto',U(('ts',0.1,None,'muto'),*D3),'si chiude entro')
prova('scena 12, Home arrivato tardi',U(('ts',0.1,6.1,'muto'),*D3,tH=6.0),'la scena è vera')
gi=lambda n,passo,*r:[x for i in range(n) for x in (('ts',i*2*passo+0.1,(i*2+1)*passo,'muto'),('m',(i*2+1)*passo+0.8,(i*2+2)*passo))]
S7=lambda *r,scr=None,d=120:dict(S=reg(*r),scr=scr,durata=d)
prima7=S7(('ts',0.1,25,'muto'),('ts',26,51,'muto'),('ts',52,77,'muto'),('ts',78,None,'muto')); nuova7=S7(('ts',0.1,6.6,'muto'),('m',3.1,6.6),('m',7.4,12.4),('ts',13.2,38,'muto'),('ts',39,64,'muto'),('ts',65,90,'muto'),('ts',91,None,'muto'))
prova('scena 7 giusta',morti(nuova7,prima7,'k',conta=True,scritta=False))
prova('scena 7, rimbalza ogni 5 secondi',morti(S7(*gi(10,5.0)),prima7,'k',conta=True,scritta=False),'niente rimbalzi')
prova('scena 7, troppe richieste',morti(S7(*[('ts!',i,'404') for i in range(1,60)]),prima7,'k',conta=True,scritta=False),'richieste come prima')
prova('scena 7, scritta prima di prima',morti({**nuova7,'scr':55},{**prima7,'scr':125},'k',conta=False,scritta=True))
prova('scena 7, scritta più tardi di prima',morti({**nuova7,'scr':80},{**prima7,'scr':55},'k',conta=False,scritta=True),'la scritta esce')
prova('scena 7, scritta mai uscita',morti(nuova7,{**prima7,'scr':55},'k',conta=False,scritta=True),'la scritta esce')
print(f'GIUDIZI: {fatti} prove, {rotti} fallite'); sys.exit(1 if rotti else 0)
