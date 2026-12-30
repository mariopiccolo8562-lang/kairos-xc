package com.kairos.xc

import android.net.Uri
import android.util.SparseArray
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.CodecSpecificDataUtil
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.ElementaryStreamReader
import androidx.media3.extractor.ts.H264Reader
import androidx.media3.extractor.ts.PesReader
import androidx.media3.extractor.ts.SeiReader
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader

/*
 * 4.1.34 (30 dicembre 2026; il titolare: «trova la causa, sistema tutto una volta per sempre», «sistema anche XC»). «Immagine ferma con l'audio che
 * va» sui canali TS.
 *
 * Causa, misurata sulla TV simulata con la Kairos Pro, che leggeva i canali allo stesso modo: il lettore apriva ogni canale TS con
 * FLAG_DETECT_ACCESS_UNITS, un'opzione nata per i canali H.264 SENZA il separatore fra un'immagine e l'altra (AUD). Leggendo la libreria
 * (H264Reader.endNalUnit, media3 1.4.1): con quell'opzione a ogni pezzo che non è un'immagine (separatore, SPS, PPS, SEI) parte un pacchetto a
 * sé. Il decoder riceve due o più pacchetti per immagine, con lo stesso orario e quasi tutti senza niente da disegnare, e c'è chi si pianta dopo
 * poche immagini mentre l'audio prosegue: stesso canale e stesso decoder, 9 immagini con l'opzione, tutte senza. In HLS l'opzione non c'è
 * ([Players.HLS_FLAGGED] spento), e infatti lì non succedeva; sulle chiavette da 1 GB era già stata tolta nella 3.6.2 per lo stesso guaio.
 *
 * Quindi l'opzione non si usa più, per nessun canale: si legge sempre nel modo normale, un pacchetto per immagine, che però vuole il separatore.
 * La norma del TS lo chiede e quasi tutti ce l'hanno; dove manca lo aggiunge [AudReader] prima che il lettore veda i dati.
 *
 * Il pannello può rimettere la lettura di prima senza un'app nuova: regola «ts.sep» a 0 ([Reg.TS_SEP]).
 */

/**
 * Mette il separatore dove manca e passa tutto il resto com'è, byte per byte, a [out] (dati, da, a). Si guarda solo l'inizio di ogni pacchetto
 * video, fino alla prima fetta dell'immagine: per i canali che il separatore ce l'hanno sono poche decine di byte. Se manca si guarda fino in
 * fondo, perché lo stesso pacchetto può portare più immagini. Solo conti: si prova senza lettore.
 */
class AudFill(private val out: (ByteArray, Int, Int) -> Unit) {
    private var zeros = 0
    /** gli ultimi byte visti erano 00 00 01: il prossimo è il tipo del pezzo */
    private var head = false
    private var look = false
    /** un'immagine è già cominciata (separatore, SPS, PPS, SEI) ma la sua prima fetta non è ancora arrivata */
    private var open = false
    /** in questo pacchetto il separatore l'abbiamo messo noi */
    private var mio = false
    /** il tipo di una fetta arrivato proprio in fondo ai dati: per sapere se è la prima dell'immagine serve il byte dopo */
    private val held = ByteArray(1)
    private var hold = false

    fun reset() { zeros = 0; head = false; look = false; open = false; mio = false; hold = false }
    /** comincia un pacchetto video */
    fun packet() { look = true; mio = false }
    /** finito il canale: esce anche il byte tenuto da parte */
    fun end() { if (hold) { hold = false; out(held, 0, 1) } }

    fun feed(d: ByteArray, from: Int, to: Int) {
        if (to <= from) return
        if (hold) {
            hold = false
            if (first(d[from])) { mio = true; out(SEP, 0, SEP.size) }
            out(held, 0, 1)
        }
        if (!look) { tail(d, from, to); out(d, from, to); return }
        var a = from // da qui in poi non è ancora uscito
        var i = from
        while (i < to) {
            val x = d[i].toInt() and 0xFF
            if (head) {
                head = false; zeros = 0
                if (x and 0x80 == 0) when (x and 0x1F) {
                    9 -> open = true
                    6, 7, 8, 14, 15, 16, 17, 18 -> if (!open) { open = true; a = sep(d, a, i) }
                    1, 2, 5 -> if (open) {
                        open = false
                        // il canale il separatore ce l'ha: per questo pacchetto basta così
                        if (!mio) { look = false; tail(d, i + 1, to); break }
                    } else if (i + 1 < to) { if (first(d[i + 1])) a = sep(d, a, i) }
                    else { if (i > a) out(d, a, i); held[0] = d[i]; hold = true; return }
                }
            } else if (x == 1 && zeros >= 2) { head = true; zeros = 0 } else if (x == 0) zeros++ else zeros = 0
            i++
        }
        out(d, a, to)
    }

    /** la prima fetta di un'immagine comincia dal primo quadretto: il primo bit dopo il tipo vale 1 */
    private fun first(x: Byte) = x.toInt() and 0x80 != 0

    private fun sep(d: ByteArray, a: Int, i: Int): Int { mio = true; if (i > a) out(d, a, i); out(SEP, 0, SEP.size); return i }

    /** senza guardare tutto: resta solo da sapere se i dati finiscono a metà di un 00 00 01 */
    private fun tail(d: ByteArray, from: Int, to: Int) {
        val n = to - from
        if (n >= 3) { zeros = 0; head = false }
        for (i in maxOf(from, to - 3) until to) {
            val x = d[i].toInt()
            if (head) { head = false; zeros = 0 } else if (x == 1 && zeros >= 2) { head = true; zeros = 0 } else if (x == 0) zeros++ else zeros = 0
        }
    }

    companion object {
        /** quello che si scrive davanti al tipo del pezzo: il 00 00 01 già passato diventa del separatore, e questo ne porta uno nuovo */
        val SEP = byteArrayOf(9, 0xF0.toByte(), 0, 0, 1)
    }
}

/** Il lettore H.264 della libreria, con il separatore aggiunto dove manca ([AudFill]). I dati del canale non cambiano di una virgola. */
@OptIn(UnstableApi::class)
class AudReader(private val r: ElementaryStreamReader) : ElementaryStreamReader {
    private val view = ParsableByteArray()
    private val fill = AudFill { d, a, b -> view.reset(d, b); view.setPosition(a); r.consume(view) }
    override fun seek() { fill.reset(); r.seek() }
    override fun createTracks(extractorOutput: ExtractorOutput, idGenerator: TsPayloadReader.TrackIdGenerator) = r.createTracks(extractorOutput, idGenerator)
    override fun packetStarted(pesTimeUs: Long, flags: Int) { fill.packet(); r.packetStarted(pesTimeUs, flags) }
    override fun packetFinished(isEndOfInput: Boolean) { if (isEndOfInput) fill.end(); r.packetFinished(isEndOfInput) }
    override fun consume(data: ParsableByteArray) { fill.feed(data.data, data.position, data.limit()); data.setPosition(data.limit()) }
}

/** Le letture di sempre, senza opzioni speciali; solo l'H.264 passa da [AudReader]. [nonIdr] = si può partire da un'immagine non completa */
@OptIn(UnstableApi::class)
class TsReaders(private val nonIdr: Boolean) : TsPayloadReader.Factory {
    private val base = DefaultTsPayloadReaderFactory(if (nonIdr) DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES else 0)
    override fun createInitialPayloadReaders(): SparseArray<TsPayloadReader> = base.createInitialPayloadReaders()
    override fun createPayloadReader(streamType: Int, esInfo: TsPayloadReader.EsInfo): TsPayloadReader? =
        if (streamType == TsExtractor.TS_STREAM_TYPE_H264) PesReader(AudReader(H264Reader(SeiReader(captions(esInfo)), nonIdr, false)))
        else base.createPayloadReader(streamType, esInfo)

    /** i sottotitoli dentro il video dichiarati dal canale: le stesse regole della libreria (lì la funzione è privata) */
    private fun captions(es: TsPayloadReader.EsInfo): List<Format> {
        val d = ParsableByteArray(es.descriptorBytes); var l: List<Format> = emptyList()
        while (d.bytesLeft() > 0) {
            val tag = d.readUnsignedByte(); val len = d.readUnsignedByte(); val next = d.position + len
            if (tag == 0x86) l = List(d.readUnsignedByte() and 0x1F) {
                val lang = d.readString(3); val type = d.readUnsignedByte(); val digital = type and 0x80 != 0; val fl = d.readUnsignedByte()
                d.skipBytes(1)
                Format.Builder().setSampleMimeType(if (digital) MimeTypes.APPLICATION_CEA708 else MimeTypes.APPLICATION_CEA608).setLanguage(lang)
                    .setAccessibilityChannel(if (digital) type and 0x3F else 1)
                    .setInitializationData(if (digital) CodecSpecificDataUtil.buildCea708InitializationData(fl and 0x40 != 0) else null).build()
            }
            d.setPosition(next)
        }
        return l
    }
}

/** Gli estrattori di sempre; solo quello del TS nasce con [TsReaders]. */
@OptIn(UnstableApi::class)
class KxExtractors(private val nonIdr: Boolean) : ExtractorsFactory {
    private val base = DefaultExtractorsFactory()
    private var subs: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var cues = true

    @Deprecated("come nella libreria")
    @Suppress("DEPRECATION")
    override fun experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled: Boolean): ExtractorsFactory {
        cues = textTrackTranscodingEnabled; base.experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled); return this
    }
    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        subs = subtitleParserFactory; base.setSubtitleParserFactory(subtitleParserFactory); return this
    }
    override fun createExtractors(): Array<Extractor> = ts(base.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> = ts(base.createExtractors(uri, responseHeaders))

    private fun ts(l: Array<Extractor>): Array<Extractor> {
        for (i in l.indices) if (l[i] is TsExtractor) l[i] = TsExtractor(TsExtractor.MODE_SINGLE_PMT, if (cues) 0 else TsExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA,
            subs, TimestampAdjuster(0), TsReaders(nonIdr), TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES)
        return l
    }
}
