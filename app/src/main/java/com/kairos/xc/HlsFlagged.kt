package com.kairos.xc

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory

/*
 * 4.0.2 (16 dicembre 2026, notte; il titolare: «Sì, preparala»). I canali in HLS letti come fa l'app MirkoTeam: i pezzi TS dentro
 * l'HLS possono partire da un fotogramma non completo (FLAG_ALLOW_NON_IDR_KEYFRAMES) e il lettore cerca da solo dove comincia ogni
 * fotogramma (FLAG_DETECT_ACCESS_UNITS). Sono le stesse due opzioni che la XC usa già da tempo per il TS diretto (Players.build):
 * con i flussi «sporchi» di alcuni fornitori evitano nero, verde e immagine ferma all'avvio. Prima l'HLS non le aveva (il lettore HLS
 * lo crea ExoPlayer con le sue regole di serie). Non sulle chiavette da 1 GB (Line.device() == "D"): lì, come per il TS (3.6.2),
 * le due opzioni possono lasciare l'immagine ferma sui decoder MediaTek.
 * Tutto il resto (TS, film, serie, distanza dalla diretta) resta come prima: per l'HLS si rifà qui quello che faceva
 * DefaultMediaSourceFactory (distanza dalla diretta e velocità, solo se il canale non le dice già).
 */
@OptIn(UnstableApi::class)
class HlsFlagged(
    private val base: DefaultMediaSourceFactory,
    dataSource: DataSource.Factory,
    private val offsetMs: Long = C.TIME_UNSET,
    private val minSpeed: Float = C.RATE_UNSET,
    private val maxSpeed: Float = C.RATE_UNSET,
) : MediaSource.Factory {
    private val hls = HlsMediaSource.Factory(dataSource)
        .setExtractorFactory(DefaultHlsExtractorFactory(FLAGS, true))
        .setAllowChunklessPreparation(true)

    override fun setDrmSessionManagerProvider(p: DrmSessionManagerProvider): MediaSource.Factory {
        base.setDrmSessionManagerProvider(p); hls.setDrmSessionManagerProvider(p); return this
    }

    override fun setLoadErrorHandlingPolicy(p: LoadErrorHandlingPolicy): MediaSource.Factory {
        base.setLoadErrorHandlingPolicy(p); hls.setLoadErrorHandlingPolicy(p); return this
    }

    override fun getSupportedTypes(): IntArray = base.supportedTypes

    override fun createMediaSource(item: MediaItem): MediaSource {
        if (item.localConfiguration?.mimeType != MimeTypes.APPLICATION_M3U8) return base.createMediaSource(item)
        return hls.createMediaSource(withLive(item, offsetMs, minSpeed, maxSpeed))
    }

    companion object {
        /** 4.1.4 (17 dicembre 2026, prova per un cliente: Fire TV AFTMM, audio che va e immagine ferma con la XC, mentre la Pro 2.8.43
         *  sulla stessa TV va): sulle AFTMM l'HLS si legge come nella Pro, nel modo normale di ExoPlayer, senza le due opzioni [FLAGS].
         *  Mai sulle chiavette da 1 GB ([device] «D»), come prima. Logica pura (HlsFlaggedTest) */
        private val PLAIN_MODELS = setOf("AFTMM")
        fun useFor(device: String?, model: String?): Boolean = device != "D" && !PLAIN_MODELS.contains(model ?: "")
        const val FLAGS = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS

        /** come DefaultMediaSourceFactory: la distanza dalla diretta e le velocità della XC valgono solo se il canale non le dice già */
        fun withLive(item: MediaItem, offsetMs: Long, minSpeed: Float, maxSpeed: Float): MediaItem {
            val lc = item.liveConfiguration
            val b = lc.buildUpon()
            var changed = false
            if (lc.targetOffsetMs == C.TIME_UNSET && offsetMs != C.TIME_UNSET) { b.setTargetOffsetMs(offsetMs); changed = true }
            if (lc.minPlaybackSpeed == C.RATE_UNSET && minSpeed != C.RATE_UNSET) { b.setMinPlaybackSpeed(minSpeed); changed = true }
            if (lc.maxPlaybackSpeed == C.RATE_UNSET && maxSpeed != C.RATE_UNSET) { b.setMaxPlaybackSpeed(maxSpeed); changed = true }
            return if (changed) item.buildUpon().setLiveConfiguration(b.build()).build() else item
        }
    }
}
