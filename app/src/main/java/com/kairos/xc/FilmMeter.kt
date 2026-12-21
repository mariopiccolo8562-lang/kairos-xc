package com.kairos.xc

import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import java.util.concurrent.atomic.AtomicLong

/**
 * 4.1.25: quanti dati arrivano davvero al lettore a schermo intero. Il misuratore di ExoPlayer non conta i flussi progressivi (TS in
 * diretta, film): arrivano alla velocità del contenuto, non della linea. Qui si contano e basta i byte arrivati dalla rete, per sapere
 * durante un blocco quanto stava mandando il server ([Film.mbps]). Tutto il resto passa al misuratore di prima, senza cambiare niente.
 */
@OptIn(UnstableApi::class)
class FilmMeter(private val inner: BandwidthMeter) : BandwidthMeter, TransferListener {
    override fun getBitrateEstimate(): Long = inner.bitrateEstimate
    override fun getTimeToFirstByteEstimateUs(): Long = inner.timeToFirstByteEstimateUs
    override fun getTransferListener(): TransferListener = this
    override fun addEventListener(eventHandler: Handler, eventListener: BandwidthMeter.EventListener) = inner.addEventListener(eventHandler, eventListener)
    override fun removeEventListener(eventListener: BandwidthMeter.EventListener) = inner.removeEventListener(eventListener)

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        inner.transferListener?.onTransferInitializing(source, dataSpec, isNetwork)
    }
    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        inner.transferListener?.onTransferStart(source, dataSpec, isNetwork)
    }
    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork && bytesTransferred > 0) { bytes.addAndGet(bytesTransferred.toLong()); lastAt = SystemClock.elapsedRealtime() }
        inner.transferListener?.onBytesTransferred(source, dataSpec, isNetwork, bytesTransferred)
    }
    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        inner.transferListener?.onTransferEnd(source, dataSpec, isNetwork)
    }

    companion object {
        /** byte arrivati dalla rete al lettore a schermo intero, da quando l'app è aperta (serve la differenza fra due momenti) */
        val bytes = AtomicLong(0L)
        /** quando è arrivato l'ultimo byte (orologio di [SystemClock.elapsedRealtime]); 0 = mai */
        @Volatile var lastAt = 0L
    }
}
