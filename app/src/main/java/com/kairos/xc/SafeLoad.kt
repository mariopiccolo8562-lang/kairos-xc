package com.kairos.xc

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator

/**
 * Scorta della diretta con il freno sulla memoria (4.1.20). Le app vere (MirkoTeam, MaxPlayer) contano la scorta in secondi e basta; noi
 * sulle chiavette da 1 GB la fermavamo a 16 MB, che in FHD bastano ma in 4K sono circa 5 secondi. Ora il tetto ([capMb]) lascia entrare
 * gli stessi secondi anche in 4K; se Android dice che la memoria sta finendo ([tight]) non si carica oltre [floor], la misura di prima.
 */
@OptIn(UnstableApi::class)
class SafeLoad(private val mem: DefaultAllocator, b: Players.Buf, capMb: Int, private val floor: Int, private val tight: () -> Boolean) :
    DefaultLoadControl(mem, b.min, b.max, b.start, b.rebuffer, capMb shl 20, false, b.back, false) {

    private fun held() = tight() && mem.totalBytesAllocated >= floor

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val go = super.shouldContinueLoading(parameters)
        return go && !(held() && parameters.bufferedDurationUs >= 2_000_000L)
    }

    /** con il freno tirato la scorta piena è quella: il canale non deve restare ad aspettare secondi che non entrano */
    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        super.shouldStartPlayback(parameters) || (held() && parameters.bufferedDurationUs >= 2_000_000L)

    companion object {
        /** un canale 4K porta circa 3,2 MB al secondo (25 mega) */
        private const val MB_SEC_4K = 3.2

        /** tetto in MB: i secondi [maxMs] anche in 4K, ma mai oltre un sesto della memoria dell'app ([heapMb]) e un quinto di quella
         *  libera ([freeMb]); mai meno di [base] (la misura di prima), che resta anche quando la memoria è già poca */
        fun capMb(base: Int, maxMs: Int, heapMb: Int, freeMb: Int, tight: Boolean): Int =
            if (tight) base else maxOf(base, minOf((maxMs.coerceAtMost(25_000) / 1000.0 * MB_SEC_4K).toInt(), heapMb / 6, freeMb / 5))
    }
}
