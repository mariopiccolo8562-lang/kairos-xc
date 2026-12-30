package com.kairos.xc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 4.1.29: VLC, Home durante l'apertura o la riprova: non parte niente di nascosto, e al ritorno il canale si riapre */
class AperturaTest {
    @Test fun homeDuranteLApertura() {
        val t = Apertura()
        val a = t.apre()
        assertTrue(t.vale(a))
        t.ferma() // Home mentre si aspetta la VPN o l'archivio
        assertFalse("quello che arriva dopo non apre niente", t.vale(a))
        assertFalse("nemmeno una riprova cominciata a schermata ferma", t.vale(t.apre()))
    }

    @Test fun alRitornoSiRiapreUnaVolta() {
        val t = Apertura()
        assertFalse("prima apertura: ci pensa chi apre la schermata", t.riparte())
        val a = t.apre(); t.ferma()
        assertTrue("era ferma: si riapre", t.riparte())
        assertFalse("l'apertura di prima di Home non vale nemmeno adesso", t.vale(a))
        assertTrue(t.vale(t.apre()))
        assertFalse("già ripartita", t.riparte())
    }

    @Test fun canaleNuovoAnnullaQuelloPrima() {
        val t = Apertura()
        val a = t.apre(); val b = t.apre()
        assertFalse(t.vale(a)); assertTrue(t.vale(b)); assertTrue(t.vale(t.ora()))
    }

    /** fermarsi due volte (la schermata e poi tutti i motori) non cambia niente */
    @Test fun fermarsiDueVolte() {
        val t = Apertura(); t.apre(); t.ferma(); t.ferma()
        assertTrue(t.riparte()); assertTrue(t.vale(t.apre()))
    }

    /** nella schermata VLC il controllo sta subito prima di collegarsi, dentro la coda del lettore: dopo c'è solo «fermati» */
    @Test fun ilControlloEDavantiAlCollegamento() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        val play = s.indexOf("mp.play()"); assertTrue(play > 0)
        val chk = s.lastIndexOf("apertura.vale(t)", play); val run = s.lastIndexOf("io.execute", play)
        assertTrue("il controllo è nella stessa coda di «play»", chk > run && run > 0)
        assertTrue("un solo punto apre il canale", s.indexOf("mp.play()", play + 1) < 0)
    }

    /** l'attesa della VPN e quella del permesso del pannello non sono colpa del canale: i secondi per partire non le contano, e il controllo
     *  della VPN non annulla l'apertura che la sta aspettando */
    @Test fun leAtteseNonSonoColpaDelCanale() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        val vpn = s.substringAfter("private fun checkVpn() {").substringBefore("\n    }")
        assertTrue(vpn.contains("halt(tieni = vpnWaiting()); vPickAt = 0L"))
        val play = s.substringAfter("private fun play(value: String, position: Long) {").substringBefore("\n    }")
        assertTrue("VPN giù", play.contains("halt(); vPickAt = 0L; showInfo(VpnGate.BLOCKED_MSG")); assertTrue("VPN lenta", play.contains("vPickAt += waited"))
        assertTrue("tornata la VPN si conta da qui", s.contains("if (live && !vShown && !vCapDone && vPickAt == 0L) vPickAt = openingAt"))
        val ask = s.substringAfter("private fun askThen(").substringBefore("\n    }")
        assertTrue("dal sì del pannello", ask.indexOf("vPickAt = mono()") in 1 until ask.indexOf("go(); yes()"))
        assertTrue(s.contains("vPickAt > 0L && !vpnWaiting() && now - vPickAt > StartCap.CAP_MS"))
        assertTrue("senza internet in casa", s.contains("else if (Net.type() == \"none\") vPickAt = 0L"))
    }

    /** l'attesa del permesso del pannello non corre nei secondi per partire, e chi aspetta il posto non viene disturbato da un errore in ritardo */
    @Test fun lAttesaDelPermesso() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        assertTrue(s.contains("now - vPickAt > StartCap.CAP_MS && !askWaiting()"))
        val ask = s.substringAfter("private fun askThen(").substringBefore("\n    }")
        assertTrue(ask.indexOf("askWait = t") in 1 until ask.indexOf("Limite.first("))
        assertTrue(ask.indexOf("if (askWait == t) askWait = 0") in 1 until ask.indexOf("apertura.vale(t)"))
        assertTrue(s.substringAfter("private fun fail(why: String) {").substringBefore("\n        errors++").contains("posto.aspetta"))
    }

    /** VLC continua a parlare mentre si ferma: vale solo quello che dice l'apertura in corso */
    @Test fun gliEventiInRitardoNonContano() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        val ev = s.substringAfter("mp.setEventListener { e ->").substringBefore("if (live) {\n            val requested")
        assertFalse("tutti passano dal controllo", Regex("\\bui \\{").containsMatchIn(ev)); assertTrue(Regex("\\bdal \\{").findAll(ev).count() >= 7)
        val open = s.substringAfter("private fun open(value: String")
        assertTrue("il numero si segna subito prima di collegarsi", open.indexOf("suona = t") in 1 until open.indexOf("mp.play()"))
        assertTrue(s.substringAfter("private fun fail(why: String) {").substringBefore("mp.stop()").contains("apertura.apre()"))
        // la regola: fermato, o già su un'altra apertura, quello che arriva non vale
        val a = Apertura(); val t = a.apre(); assertTrue(a.vale(t))
        a.apre(); assertFalse("davanti a una scritta", a.vale(t))
        val u = a.apre(); a.ferma(); assertFalse("uscito", a.vale(u))
    }

    /** un canale che non si può aprire non lascia in giro l'indirizzo di quello prima, e lo dice sempre */
    @Test fun ilCanaleSparito() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        val sp = s.substringAfter("private fun sparito(text: String) {").substringBefore("\n    }")
        assertTrue(sp.contains("halt()")); assertTrue(sp.contains("url = \"\"")); assertTrue(sp.contains("showInfo(text"))
        val tune = s.substringAfter("private fun tune(id: Long").substringBefore("\n    }\n")
        assertEquals("le quattro strade che non aprono", 4, Regex("sparito\\(").findAll(tune).count())
        assertFalse("niente uscite mute", tune.contains("?: return@bg"))
        for (f in listOf("VlcActivity", "PlayerActivity")) assertTrue("$f: dopo un aggiornamento delle liste vale la chiave", File("src/main/java/com/kairos/xc/$f.kt").readText().contains("Db.liveOf(id, k"))
    }

    /** VLC torna al lettore normale dicendo quale canale non va: è quello che si apre, non quello di partenza */
    @Test fun ilRitornoDaVlcDiceIlCanale() {
        val v = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        assertEquals("tutti e due i ritorni", 2, Regex("setResult\\(RESULT_FAILED, fallito\\(").findAll(v).count()); assertEquals(2, Regex("setResult\\(RESULT_FAILED").findAll(v).count())
        val p = File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText().substringAfter("resultCode == VlcActivity.RESULT_FAILED").substringBefore("RESULT_RIAPRI")
        assertTrue(p.indexOf("if (altro) {") in 1 until p.indexOf("vlcFailed = true"))
    }

    /** lettore normale: Home e rientro dopo un secondo non aprono il film due volte, e una riprova del canale di prima non apre quello nuovo */
    @Test fun ilLettoreNormaleApreUnaVolta() {
        val s = File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val vod = s.substringAfter("private fun startVod() {").substringBefore("\n    }\n")
        assertTrue(vod.contains("val my = ++tuneSeq")); assertTrue(vod.contains("my == tuneSeq && player != null")); assertTrue(vod.contains("player == null || isFinishing || my != tuneSeq"))
        assertTrue("uscendo il numero cambia", s.substringAfter("private fun chiudi() {").substringBefore("\n    }\n").contains("tuneSeq++"))
        val tune = s.substringAfter("private fun tune(id: Long").substringBefore("        chan {")
        assertTrue(tune.contains("if (!variant) for (r in arrayOf(netWaitR, giveUpR, vpnRetryR)) App.main.removeCallbacks(r)"))
        assertTrue(s.substringAfter("private fun retryByHand() {").substringBefore("\n    }\n").contains("arrayOf(giveUpR, netWaitR, slotR, vpnRetryR)"))
    }

    /** VPN obbligatoria giù: niente esce dal tunnel, nemmeno il riquadro, nemmeno con OK */
    @Test fun laVpnObbligatoria() {
        val s = File("src/main/java/com/kairos/xc/PlayerActivity.kt").readText()
        val url = s.substringAfter("private fun startUrl(pos: Long? = null) {").substringBefore("\n    }\n")
        assertTrue(url.indexOf("if (Vpns.gateClosed()) { vpnDown(); return }") in 1 until url.indexOf("p.prepare()"))
        val l = File("src/main/java/com/kairos/xc/LiveActivity.kt").readText()
        assertTrue(l.substringAfter("private fun pvVpn() {").substringBefore("\n    }").contains("Vpns.gateClosed()"))
        val tick = l.lines().single { it.contains("private val pvTick") }
        assertTrue("il riquadro fermo non lascia un timer", tick.contains("previewId != 0L) App.main.postDelayed(this"))
        assertTrue("dopo una riapertura il giro è quello nuovo", tick.indexOf("val my = videoSeq") in 1 until tick.indexOf("pvVpn()"))
    }

    /** VLC senza internet in casa: si aspetta la rete, non si consumano i tentativi del canale (TV simulata, 29 dicembre 2026) */
    @Test fun vlcSenzaInternetAspettaLaRete() {
        val r = SenzaRete()
        assertFalse("la rete c'è: è un guasto del canale, regole di sempre", r.guasto("wifi")); assertFalse(r.aspetta); assertFalse(r.ancora("wifi"))
        assertFalse("non si sa che rete è: come se ci fosse", r.guasto(""))
        assertTrue(r.guasto("none")); assertTrue(r.aspetta)
        repeat(100) { assertTrue("non smette mai da sola", r.ancora("none")) }
        assertFalse("tornata: si riapre", r.ancora("eth")); assertFalse(r.aspetta)
        assertFalse("una riprova che non aspettava la rete va avanti come sempre", r.ancora("none"))
        assertTrue(r.guasto("none")); assertFalse("un guasto dopo, con la rete, non aspetta più", r.guasto("mobile")); assertFalse(r.aspetta)
    }

    /** e nel lettore: prima di ogni rimedio, con i secondi per partire fermi, i tentativi da capo e senza lasciare il canale */
    @Test fun vlcSenzaInternetNonDiceCanaleNonDisponibile() {
        val s = File("src/main/java/com/kairos/xc/VlcActivity.kt").readText()
        fun corpo(di: String) = s.substringAfter(di).substringBefore("\n    }\n")
        val primo = corpo("private fun fail(why: String) {"); assertTrue("4.1.31: poi si guarda la strada, e solo dopo i rimedi di sempre", primo.indexOf("senzaRete.guasto(") in 1 until primo.indexOf("strada(why)"))
        val fail = primo + corpo("private fun rimedi(why: String) {")
        val riga = fail.lines().single { it.contains("senzaRete.guasto(Net.type())") }
        for (q in listOf("errTries = 0", "vPickAt = 0L", "ancoraSenzaRete()", "return }")) assertTrue(q, riga.contains(q))
        for (q in listOf("Http.tryClear(url)", "errTries++", "exoTried = true", "halt()", "giveUps++")) assertTrue("prima di: $q", fail.indexOf("senzaRete.guasto(") in 1 until fail.indexOf(q))
        val riprova = s.substringAfter("private val retryR").substringBefore("\n    }\n")
        assertTrue("finché manca non si apre niente", riprova.indexOf("senzaRete.ancora(Net.type())") in 1 until riprova.indexOf("play(url"))
        assertTrue("i secondi ripartono quando si apre davvero", s.contains("vPickAt == 0L) vPickAt = openingAt"))
    }
}
