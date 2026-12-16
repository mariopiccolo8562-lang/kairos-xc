package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalRotationTest {
    @Test
    fun rotationIsStableAndDifferentCodesSpreadAcrossCandidates() {
        val candidates = listOf("main", "alt1", "alt2")
        assertEquals(PortalRotation.order(candidates, "DEVICE-123"), PortalRotation.order(candidates, "DEVICE-123"))
        val starts = (0..30).map { PortalRotation.order(candidates, "DEVICE-$it").first() }.toSet()
        assertEquals(candidates.toSet(), starts)
    }

    @Test
    fun firstHealthySkipsBadCandidates() {
        val candidates = listOf("main", "alt1", "alt2")
        val code = "DEVICE-123"
        val order = PortalRotation.order(candidates, code)
        val selected = PortalRotation.firstHealthy(candidates, code) { it == order.first() }
        assertEquals(order[1], selected)
        assertTrue(PortalRotation.firstHealthy(candidates, code) { true } == null)
    }

    @Test
    fun probeKeepsOrderAlsoInAuto() { // 16/12: in automatico il principale finché risponde, non il più veloce
        val candidates = listOf("main", "alt1", "alt2")
        val order = PortalRotation.order(candidates, "DEVICE-123")
        val elapsed = mapOf(order[1] to 10L, order[0] to 20L)

        assertEquals(order[0], PortalRotation.pickProbed("rot", order, elapsed))
        assertEquals(order[0], PortalRotation.pickProbed("auto", order, elapsed))
        assertEquals(order[1], PortalRotation.pickProbed("auto", order, mapOf(order[1] to 10L))) // il primo non risponde: il secondo
    }

    @Test
    fun playingOriginFindsTheCandidateInTheCurrentStreamUrl() {
        val candidates = listOf("https://main.example", "https://backup.example")
        assertEquals(candidates[0], Portals.playingOrigin(candidates, "https://main.example/live/channel.ts"))
    }

    @Test
    fun nextCandidateUsesPlayingHostWhenItIsAlreadyBad() {
        val candidates = listOf("https://main.example", "https://backup.example")
        assertEquals(candidates[1], Portals.nextCandidate(candidates, candidates[0]) { it == candidates[0] })
    }

    @Test
    fun rebaseUrlMovesAQueuedStreamToTheSelectedHost() {
        val url = "https://main.example/series/episode.ts?token=abc#part"
        assertEquals(
            "https://backup.example/series/episode.ts?token=abc#part",
            Portals.rebaseUrl(url, "https://main.example", "https://backup.example"),
        )
    }

    /** 3.5.2: avvio lento → server di riserva solo per quel canale: si spostano i due formati, il percorso resta */
    @Test
    fun rebaseUrlMovesBothLiveFormatsOfOneChannel() {
        val urls = listOf("http://main.example:8080/live/u/p/1.ts", "http://main.example:8080/live/u/p/1.m3u8")
        assertEquals(
            listOf("http://backup.example:8080/live/u/p/1.ts", "http://backup.example:8080/live/u/p/1.m3u8"),
            urls.map { Portals.rebaseUrl(it, "http://main.example:8080", "http://backup.example:8080") },
        )
    }

    /** 3.5.2: dopo il passo «server» non salvato, le versioni dello stesso canale restano sul server scelto */
    @Test
    fun rebaseAllKeepsTheChannelOnTheChosenServer() {
        val cands = listOf("http://main.example:8080", "http://backup.example:8080")
        val lighter = listOf("http://main.example:8080/live/u/p/2.ts", "http://main.example:8080/live/u/p/2.m3u8")
        assertEquals(
            listOf("http://backup.example:8080/live/u/p/2.ts", "http://backup.example:8080/live/u/p/2.m3u8"),
            Portals.rebaseAll(lighter, cands, "http://backup.example:8080"),
        )
        // nessuna scelta per il canale: la lista resta quella del server principale
        assertEquals(lighter, Portals.rebaseAll(lighter, cands, ""))
        // già sul server scelto: invariata
        val onBackup = listOf("http://backup.example:8080/live/u/p/2.ts")
        assertEquals(onBackup, Portals.rebaseAll(onBackup, cands, "http://backup.example:8080"))
        // indirizzo di un server che non è fra i candidati: non si tocca
        val other = listOf("http://altro.example:8080/live/u/p/2.ts")
        assertEquals(other, Portals.rebaseAll(other, cands, "http://backup.example:8080"))
        // un host che comincia come un candidato non è quel candidato
        val lookalike = listOf("http://main.example:80800/live/u/p/2.ts")
        assertEquals(lookalike, Portals.rebaseAll(lookalike, cands, "http://backup.example:8080"))
    }

    @Test
    fun playlistRebaseOriginDoesNotRewriteAnAlreadyExtendedOrigin() {
        assertEquals(
            "http://tv.example:8080/s/1.mp4",
            Playlist.rebaseOrigin(
                "http://tv.example:8080/s/1.mp4",
                "http://tv.example",
                "http://tv.example:8080",
            ),
        )
        assertEquals(
            "http://tv.example:8080/s/1.mp4",
            Playlist.rebaseOrigin(
                "http://tv.example/s/1.mp4",
                "http://tv.example",
                "http://tv.example:8080",
            ),
        )
    }
}
