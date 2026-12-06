package com.kairos.xc

/** quello che serve per fermare un motore video (ExoPlayer in PlayerActivity, VLC in VlcActivity) */
interface Stoppable { fun stop() }

/**
 * Tutti i motori video aperti nel processo — portato da Kairos Pro (EngineReg del Player) il 6 dicembre 2026.
 * Quando l'app non ha più nessuna schermata visibile (tasto Home, un'altra app davanti) qui si fermano TUTTI (Pulse.foreground
 * false → [silence]), qualunque strada abbia lasciato un motore acceso: niente audio in sottofondo e la connessione della linea
 * si libera. Un motore che dà errore fermandosi non impedisce di fermare gli altri. Niente Android: provato in EngineRegTest.
 */
object EngineReg {
    private val all = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Stoppable, Boolean>())
    /** avvisato prima che i motori si fermino (es. per rimettere a posto un'anteprima) */
    @Volatile var onBackground: (() -> Unit)? = null

    @Synchronized fun add(e: Stoppable) { all.add(e) }
    @Synchronized fun remove(e: Stoppable) { all.remove(e) }
    @Synchronized fun size(): Int = all.size
    @Synchronized private fun snapshot(): List<Stoppable> = all.toList()

    /** app in sfondo: tutto fermo. Restituisce quanti motori ha fermato. Va chiamato sul thread principale (lo vuole ExoPlayer) */
    fun silence(): Int {
        try { onBackground?.invoke() } catch (_: Throwable) {}
        var n = 0
        for (e in snapshot()) try { e.stop(); n++ } catch (_: Throwable) {}
        return n
    }
}
