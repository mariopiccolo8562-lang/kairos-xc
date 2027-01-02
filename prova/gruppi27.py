#!/usr/bin/env python3
# Banco 4.1.27: quali gruppi girano in questo giro. Legge prova/giro27.txt: una riga «tutti», oppure i nomi dei lavori da fare, uno per
# riga (il nome è gruppo-Android-profilo-app, come lo stampa questo file con «python3 prova/gruppi27.py nomi»; i gruppi di sempre hanno
# solo il nome del gruppo). Scrive le due tabelle che banco27.yml legge.
import json,os,sys
def nome(g): return '-'.join(str(g[k]) for k in ('p','api','profilo','app') if g.get(k))
NUOVI=[
 # giro del 29 dicembre sera, «cinque secondi di nero» (codice di claude/xc-5-secondi; la regola è in cima a giudizi5.py, che cosa fa ogni scena in
 # cima al suo file): a schermo intero, nell'anteprima, con i due formati morti, con la scorta lunga di MirkoTeam Medio (mtm) e Piano (mtp). «con»
 # = un'app in più accanto alla nuova: nero5due le prova tutte e due sulla stessa TV simulata e confronta i numeri
 dict(p='nero5',api=30,profilo='mt'),dict(p='nero5',api=30,profilo='mxp'),dict(p='nero5',api=30,profilo='no'),
 dict(p='nero5ante',api=30,profilo='mt'),dict(p='nero5ante',api=30,profilo='mxp'),dict(p='nero5ante',api=30,profilo='no'),
 dict(p='nero5due',api=30,profilo='mt',con='p10'),dict(p='nero5due',api=30,profilo='mxp',con='p10'),dict(p='nero5due',api=30,profilo='no',con='p10'),
 # «nop» = lettore normale, nessun profilo (con «no» e il TS l'app riconosceva lo stesso MirkoTeam: visto nelle righe del giro 52539953894)
 dict(p='nero5',api=30,profilo='nop'),dict(p='nero5ante',api=30,profilo='nop'),dict(p='nero5casi',api=30,profilo='nop'),dict(p='nero5due',api=30,profilo='nop',con='p10'),
 dict(p='nero5',api=30,profilo='nop',app='p10',contro='scena 1, TS nero e HLS buono: al server si chiede una volta sola'),dict(p='nero5casi',api=30,profilo='nop',app='p10',contro='scena 14, TS che parte da solo a 7 s, HLS 403: a 3 s si chiede'),
 dict(p='nero5scorta',api=30,profilo='mtm'),dict(p='nero5scorta',api=30,profilo='mtp'),
 # i casi difficili trovati dalle due revisioni della regola
 dict(p='nero5casi',api=30,profilo='mt'),dict(p='nero5casi',api=30,profilo='mxp'),dict(p='nero5casi',api=30,profilo='no'),
 # controprove: l'app di prima della regola aspetta 25 secondi; quella «cieca» interrompe un canale che sta per partire, come la 3.5.0
 dict(p='nero5',api=30,profilo='mt',app='p10',contro='scena 1, TS nero e HLS buono: immagine entro'),
 dict(p='nero5ante',api=30,profilo='mt',app='p10',contro='scena 9, anteprima allargata a 2 s, TS nero e HLS buono: '),
 dict(p='nero5casi',api=30,profilo='mt',app='p10',contro='scena 13, TS 404 e HLS buono: il canale si vede'),
 dict(p='nero5casi',api=30,profilo='no',app='p10',contro='scena 14, TS che parte da solo a 7 s, HLS 403: a 3 s si chiede'),
 dict(p='nero5',api=30,profilo='mt',app='cieca',contro='scena 5, TS lento con i dati che arrivano: un solo collegamento'),
 dict(p='nero5scorta',api=30,profilo='mtp',app='cieca',contro='scena 11, e la prima immagine a 8 s: un solo collegamento'),
 # giro del 29 dicembre, XC 4.1.29 (che cosa controlla ognuno è scritto in cima al suo file): l'uscita (anche con VLC e sugli Android delle
 # chiavette più vecchie), una sola connessione, il fornitore che dice «linea già in uso», VLC, le impostazioni durante la visione, la TV
 # spenta. Controprove con la 4.1.24, dove quei difetti c'erano tutti
 dict(p='uscita',api=30,profilo='mt'),dict(p='uscita',api=30,profilo='vlc'),dict(p='uscita',api=28,profilo='mt'),dict(p='uscita',api=25,profilo='mt'),
 dict(p='posto',api=30),dict(p='piena',api=30,profilo='mt'),dict(p='piena',api=30,profilo='mxp'),dict(p='piena',api=30,profilo='no'),
 dict(p='vlcrete',api=30),dict(p='interviene',api=30,profilo='mt'),dict(p='interviene',api=30,profilo='vlc'),dict(p='tvspenta',api=30),dict(p='tvspenta',api=28),
 dict(p='uscita',api=30,profilo='mt',app='v24',contro='Home: al rientro un sid nuovo'),
 dict(p='posto',api=30,app='v24',contro='anteprima: la scritta resta dopo 50 secondi'),
 dict(p='piena',api=30,profilo='mt',app='v24',contro='schermo intero: esce la scritta giusta'),
 dict(p='vlcrete',api=30,app='v24',contro='VLC, internet tolto prima di aprire: mai'),
 dict(p='interviene',api=30,profilo='mt',app='v24',contro='schermo intero, canale fermo: riaperto una volta con le impostazioni nuove'),
 # secondo controllo del 29 dicembre: due difetti della 4.1.29 di 1cf5e0e («p1c»), corretti dopo. Le scene devono trovarli
 dict(p='uscita',api=30,profilo='mt',app='p1c',contro='rete spenta davvero per 40 secondi: il saluto arriva lo stesso'),
 dict(p='piena',api=30,profilo='mt',app='p1c',contro='schermo intero: davanti alla scritta nel pannello risulta in visione solo'),
 dict(p='lenti',api=30,profilo='mt'),dict(p='lenti',api=30,profilo='mxp'),dict(p='lentitv',api=30,profilo='mt'),dict(p='lentitv',api=30,profilo='mxp'),
 dict(p='ritorno2',api=30,profilo='mt'),dict(p='ritorno2',api=30,profilo='mxp'),dict(p='ante2',api=30),dict(p='zapping',api=30),
 dict(p='aggiorna',api=30),dict(p='aggiorna',api=28),dict(p='aggiorna',api=25),dict(p='aggiorna',api=22),
 # giro del 28 dicembre: visioni corte, server lento con tutti e due i formati, cambi veloci sui canali fermi
 dict(p='corte',api=30,profilo='mt'),dict(p='corte',api=30,profilo='mxp'),dict(p='lentidue',api=30,profilo='mt'),dict(p='lentidue',api=30,profilo='mxp'),
 dict(p='zapfermi',api=30,profilo='mt'),dict(p='zapfermi',api=30,profilo='mxp'),dict(p='zapfermi',api=30,profilo='mxn'),
 # controprove: la stessa prova con un'app dove il difetto c'è. Il lavoro riesce solo se la prova trova l'errore scritto in «contro»:
 #  - «corte» con la 4.1.24, che un TS fermo non lo lascia mai;
 #  - «zapfermi» con la 4.1.27 di prima della seconda revisione (231229b), che scriveva l'appunto sul canale dove si arrivava dopo
 #    (con il profilo «mxn», Come MaxPlayer senza «x.vero»: il giro corto di zapfermi.py, fatto apposta per arrivare su «Taglia» nei
 #    dieci secondi dopo la domanda)
 dict(p='corte',api=30,profilo='mt',app='v24',contro='Corte fermo apertura 1: nella visione'),
 dict(p='zapfermi',api=30,profilo='mxn',app='prima',contro='appunti solo sui canali'),
 # giro finale del 28 dicembre, con il codice di e090155: il canale scelto non si può più aprire (esce la scritta) e quello di prima, rimasto
 # dietro, si ferma. Deve riaprirsi da solo, come nella 4.1.24. Controprova con la 4.1.27 di 8dbd58b («p8d»), che non lo riapriva più
 dict(p='dietro',api=30,profilo='mt'),dict(p='dietro',api=30,profilo='mxp'),
 dict(p='dietro',api=30,profilo='mt',app='p8d',contro='fermo dietro la scritta, si riapre'),
 # giro del 28 dicembre con il codice di a5f214f, «l'app lo dice»: un blocco che l'app cura da sola passando all'HLS nel battito è «curato
 # dall'app» e non un blocco visto; il cliente che va via a metà è «lasciato a metà»; fermo in tutti e due i formati è un blocco visto, come
 # oggi (segnale.py). «segnaleoff» è lo stesso canale con «x.fermo» spenta, confrontato con la 4.1.24. Controprova con la 4.1.27 di e090155
 # («p09»): il canale lo cura allo stesso modo, ma al pannello dice «blocco visto»
 dict(p='segnale',api=30,profilo='mt'),dict(p='segnale',api=30,profilo='mxp'),dict(p='segnaleoff',api=30,profilo='mt'),
 dict(p='segnale',api=30,profilo='mt',app='p09',contro='il blocco curato non conta come blocco visto'),
 # giro del 28 dicembre sera con il codice di 9d071f2, «l'app lo dice» passo 4 (segnale4.py): gli appunti della domanda (il «no» sicuro e
 # quello che può passare), le visite corte dopo il «no» del server contate come blocchi visti, il blocco curato dalla scala dopo un «no»
 # che può passare, la pausa durante il passaggio all'HLS, il blocco già vero lasciato dopo un cambio di versione. Due controprove con le
 # app di prima: quella di a5f214f («pa5») e quella di 5fded4f («p5f»). Riescono solo se la prova trova tutte le differenze attese
 dict(p='segnale4',api=30,profilo='mt'),dict(p='segnale4',api=30,profilo='mxp'),
 dict(p='segnale4',api=30,profilo='mt',app='pa5',contro='controprova completa a5f214f'),
 dict(p='segnale4',api=30,profilo='mt',app='p5f',contro='controprova completa 5fded4f'),
 # giro del 28 dicembre notte con il codice di 4b3cf95, «l'app lo dice» passo 5 (segnale5.py, con la scorta vera dei profili): ogni rifiuto
 # 4xx che non è «occupato» è un «no» sicuro; il tempo scaduto alla domanda e poi l'HLS che cura; «slow-hls» solo dopo 7 secondi dal cambio,
 # e da lì i blocchi sono blocchi visti. Controprova con l'app di 9d071f2 («p9d»), che riesce solo se si trovano tutte le differenze attese
 dict(p='segnale5',api=30,profilo='mt'),dict(p='segnale5',api=30,profilo='mxp'),
 dict(p='segnale5',api=30,profilo='mt',app='p9d',contro='controprova completa 9d071f2'),
 # giro del 29 dicembre (il titolare: «già attivato hls e non va»): «Formato HLS» acceso e l'HLS che non si apre, in anteprima e a schermo
 # intero (hlsno.py). Controprova con la 4.1.24, dove con l'HLS 404 il canale resta nero
 dict(p='hlsno',api=30,profilo='mt'),dict(p='hlsno',api=30,profilo='mxp'),
 dict(p='hlsno',api=30,profilo='mt',app='v24',contro='controprova completa 4.1.24'),
 # giro del 30 dicembre, XC 4.1.31: l'operatore che dà un indirizzo finto (finto31.py), le regole dal pannello (regole31.py), quanto pesa (peso31.py)
 dict(p='finto31',api=30,profilo='mt'),dict(p='finto31',api=30,profilo='mxp'),dict(p='finto31',api=30,profilo='nop'),dict(p='finto31',api=30,profilo='mt',app='p29',contro='pagina: la lista si carica'),
 # 4.1.34: i canali TS letti un'immagine alla volta (pezzi34.py), anche sugli Android delle chiavette più vecchie
 dict(p='pezzi34',api=30,profilo='mt'),dict(p='pezzi34',api=30,profilo='mxp'),dict(p='pezzi34',api=30,profilo='nop'),dict(p='pezzi34',api=28,profilo='mt'),dict(p='pezzi34',api=25,profilo='mt'),
 # 4.1.38: lista ridotta (ridotta.py). Controprova con la 4.1.36: il film dopo l'errore del server non parte più
 dict(p='ridotta',api=30),dict(p='ridotta',api=25),dict(p='ridotta',api=30,app='p36',contro='film: dopo due errori'),
 # 4.1.38: film e serie si riparano da soli (film38.py). Controprova con la 4.1.36: un film che il server rifiuta non parte mai
 dict(p='film38',api=30),dict(p='film38',api=25),dict(p='film38',api=30,app='p36',contro='film rifiutato: parte da solo'),
 dict(p='regole31',api=30,profilo='mt'),dict(p='regole31',api=30,profilo='mxp'),dict(p='peso31',api=30,profilo='mt',con='p29'),
 # 4.1.41: la schermata di ricerca vera (cerca41.py) e quella dell'aggiornamento obbligatorio dalla 4.1.41 alla 4.1.42 (agg41.py)
 dict(p='cerca41',api=30),dict(p='cerca41',api=25),dict(p='agg41',api=30,con='r29'),dict(p='agg41',api=28,con='r29'),
 # 4.1.39: l'app dice perché si è chiusa, e il permesso con il solo «Apri» (chiude39.py)
 dict(p='chiude39',api=30,profilo='mt'),dict(p='chiude39',api=28,profilo='mt'),dict(p='chiude39',api=25,profilo='mt'),
 # 2 gennaio 2027: film che arrivano piano, quanto serve «Film stabili» (lentomet.py), anche sulle TV da 1 GB e con la 4.1.36
 dict(p='lentomet',api=30),dict(p='lentomet',api=28,mem=1024),dict(p='lentomet',api=25,mem=1024),dict(p='lentomet',api=30,app='p36'),
 # 2 gennaio 2027: la diretta che tace otto e dodici secondi ogni minuto, contata bene (gigad.py)
 *[dict(p='gigad',api=25,mem=1024,profilo=f'{q}-{n}') for q in ('oggi','legg','sc','scl','leggsc','piano','pianosc') for n in (1,2,3)],*[dict(p='gigad',api=30,profilo=f'{q}-1') for q in ('oggi','sc','sc20')],
# 2 gennaio 2027: un film FHD che arriva a ondate, «Film stabili» spenta, accesa, accesa con l'attesa corta dal pannello (filmonde.py)
 *[dict(p='filmonde',api=a,profilo=q,**(dict(mem=1024,basso=1) if a==25 else {})) for a in (25,30) for q in ('off','on','on20')],
# 2 gennaio 2027: fino a quanta memoria resiste l'app su una chiavetta da 1 GB («v»), e vuoti di 12 secondi («b»), più volte (gigac.py)
 *[dict(p='gigac',api=25,mem=1024,profilo=f'v-{q}-{n}') for q in ('oggi','legg','on','tutto','leggsc') for n in (1,2,3,4)],*[dict(p='gigac',api=25,mem=1024,profilo=f'b-{q}-{n}') for q in ('oggi','legg','sc','leggsc') for n in (1,2)],
# 2 gennaio 2027: la diretta che tace ogni tanto, quali impostazioni la reggono su una chiavetta da 1 GB (gigab.py), e su una TV normale
 *[dict(p='gigab',api=a,mem=1024,basso=1,profilo=q) for a in (28,25) for q in ('oggi','legg','sc','leggsc')],*[dict(p='gigab',api=30,profilo=q) for q in ('oggi','sc')],
# 2 gennaio 2027: chiavette da 1 GB, che cosa le alleggerisce davvero (giga.py)
 *[dict(p='giga',api=a,mem=1024,basso=1,profilo=q) for a in (28,25) for q in ('oggi','legg','tutto','senza')],
 # 4.1.38: settanta minuti di fila sullo stesso canale (lunga38.py), accanto la stessa prova con la 4.1.36
 dict(p='lunga38',api=30,profilo='mt'),dict(p='lunga38',api=30,profilo='mtc'),dict(p='lunga38',api=28,profilo='mt',mem=1536),dict(p='lunga38',api=25,profilo='mtc',mem=1024),dict(p='lunga38',api=30,profilo='mtc',app='p36'),
]
# i gruppi di sempre (quelli di build.yml), con la stessa app «nuova»
VECCHI=[dict(p=x) for x in ('lento','nuove','area','filmi','blocchi','cadute','vero','modi','sopra24','fermo')]
# 30 dicembre: la 31 sopra le versioni che i clienti hanno davvero (sopra24 da solo parte ancora dalla 4.1.19). «da» = app di prima, dai giri di run27.txt
VECCHI+=[dict(p='sopra24',da='v24'),dict(p='sopra24',da='p29'),dict(p='sopra24',da='p31'),dict(p='sopra24',da='p36'),dict(p='sopra24',da='nuova',a='r29')] # l'ultima: dalla 34 si torna alla 29 (numero 4.1.35)
def nomev(g): return g['p']+('-'+g['da'] if g.get('da') else '')
if __name__=='__main__':
    tutti=[nome(g) for g in NUOVI]+[nomev(g) for g in VECCHI]
    if sys.argv[1:]==['nomi']: print('\n'.join(tutti)); sys.exit(0)
    sel=[l.strip() for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'giro27.txt')) if l.strip() and not l.lstrip().startswith('#')]
    prove='prove' in sel; sel=[x for x in sel if x!='prove'] # «prove» = le prove del codice (JVM), nel lavoro «prove» di banco27.yml
    ignoti=[x for x in sel if x!='tutti' and x not in tutti]
    if ignoti or not (sel or prove): sys.exit('giro27.txt: nomi che non conosco (o file vuoto): '+', '.join(ignoti))
    nu=[{**g,'nome':nome(g)} for g in NUOVI if 'tutti' in sel or nome(g) in sel]; ve=[{**g,'nome':nomev(g)} for g in VECCHI if 'tutti' in sel or nomev(g) in sel]
    vuoto=[{'p':'niente','nome':'niente'}]
    print('nuovi='+json.dumps({'include':nu or vuoto})); print('ha_nuovi='+('1' if nu else ''))
    print('vecchi='+json.dumps({'include':ve or vuoto})); print('ha_vecchi='+('1' if ve else ''))
    print('prove='+('1' if prove else ''))
    print('app='+' '.join(sorted({g[k] for g in nu+ve for k in ('app','con','a','da') if g.get(k)}))) # le app in più che servono a questo giro (v24, prima, p8d, p09, pa5, p5f, p9d, p10, cieca)
