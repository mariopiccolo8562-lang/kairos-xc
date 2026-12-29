package com.kairos.xc

/**
 * 4.1.29: una domanda al server («c'è anche in HLS?», [Players.askHls]) che si può interrompere. Prima andava avanti fino in fondo, anche per 8 secondi, con il
 * canale già cambiato, l'app chiusa con Home o la VPN caduta: un collegamento in più sulla linea del cliente, proprio mentre si apriva un altro
 * canale. Adesso chi la fa la chiude appena non serve più ([close]).
 *
 * La lettura gira su un filo suo e di solito è ferma ad aspettare il server: non basta dirle «basta», bisogna chiuderle il collegamento sotto. Lo fa un
 * altro filo, perché chi chiama è quello delle schermate, e insiste finché la lettura non è finita: mentre il collegamento si sta ancora
 * aprendo non c'è niente da chiudere. Dopo [close] la risposta non arriva più. Niente Android qui dentro (DomandaTest).
 */
class Domanda {
    /** chi legge lo guarda prima e dopo ogni collegamento: con «basta» non se ne aprono altri */
    @Volatile var basta = false
        private set
    private var filo: Thread? = null
    private var chiudi: (() -> Unit)? = null

    /** la domanda parte adesso. [chiudi] = chiude il collegamento, da qualunque filo e anche più volte; [legge] = la domanda, fino alla risposta */
    @Synchronized fun parte(chiudi: () -> Unit, legge: () -> Unit) {
        if (basta) return
        this.chiudi = chiudi
        filo = Thread(legge, "kx-ask").apply { isDaemon = true; start() }
    }

    /** non serve più. Anche due volte, anche a domanda finita */
    @Synchronized fun close() {
        if (basta) return
        basta = true
        val f = filo ?: return; val c = chiudi ?: return
        filo = null; chiudi = null
        if (!f.isAlive) return
        f.interrupt()
        Thread({
            for (i in 1..VOLTE) {
                try { c() } catch (_: Throwable) {}
                try { f.join(OGNI_MS) } catch (_: InterruptedException) { break }
                if (!f.isAlive) break
            }
        }, "kx-ask-basta").apply { isDaemon = true; start() }
    }

    companion object {
        const val OGNI_MS = 200L
        /** in tutto 10 secondi: più del tempo massimo di un collegamento (8) */
        const val VOLTE = 50
    }
}
