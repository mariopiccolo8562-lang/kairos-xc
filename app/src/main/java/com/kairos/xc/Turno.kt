package com.kairos.xc

/**
 * 4.1.24: richieste che si fanno una alla volta e di cui serve solo l'ultima (la guida TV del canale su cui sta il cursore). Prima ogni
 * canale toccato dal cursore faceva partire la sua richiesta al fornitore (fino a 25 secondi l'una), due insieme, sugli stessi due
 * thread che facevano partire l'anteprima: con il server lento il primo OK restava a guardare la rotellina.
 * Chi chiede prende un numero; chi lavora prende l'ultima richiesta in attesa e alla fine consegna solo se nessuno ha chiesto altro.
 * Logica pura (TurnoTest).
 */
class Turno<T : Any> {
    private var seq = 0
    private var wait: T? = null

    /** nuova richiesta: prende il posto di quella in attesa. Ritorna il suo numero */
    @Synchronized fun ask(x: T): Int { wait = x; return ++seq }

    /** la richiesta in attesa, senza toglierla */
    @Synchronized fun peek(): T? = wait

    /** la richiesta in attesa passa in lavorazione: (numero, richiesta) */
    @Synchronized fun take(): Pair<Int, T>? { val x = wait ?: return null; wait = null; return seq to x }

    /** il risultato della richiesta [n] serve ancora: nessuna più nuova, nessun [drop] */
    @Synchronized fun fresh(n: Int): Boolean = n == seq

    /** il cursore si è spostato: né quella in attesa né quella in lavorazione servono più */
    @Synchronized fun drop() { wait = null; seq++ }
}
