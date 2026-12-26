package it.franc.casttokodi

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

// Controllo dell'impianto (#179): ogni passo con il suo esito e il consiglio, contro il Kodi finto
class SetupCheckTest {
    @After
    fun italiano() {
        Lang.english = false
    }

    @Test
    fun indirizzi() {
        assertEquals("192.168.1.50", ipv4Of("192.168.1.50:8080"))
        assertEquals("10.0.0.2", ipv4Of(" 10.0.0.2 "))
        assertNull(ipv4Of("firetv.local:8080"))
        assertNull(ipv4Of("192.168.1.300:8080"))
        assertNull(ipv4Of("192.168.1:8080"))
        assertTrue(sameSubnet("192.168.1.50", "192.168.1.7", 24))
        assertFalse(sameSubnet("192.168.1.50", "192.168.0.7", 24))
        assertTrue(sameSubnet("192.168.1.50", "192.168.0.7", 16))
        assertTrue(sameSubnet("10.1.2.3", "99.1.2.3", 0))
    }

    @Test
    fun wifi() {
        assertEquals(Verdict.FAIL, wifiStep(wifi = false, vpn = false, phoneIp = null).verdict)
        assertEquals(Fix.WIFI_SETTINGS, wifiStep(wifi = false, vpn = false, phoneIp = null).fix)
        assertEquals(Verdict.FAIL, wifiStep(wifi = true, vpn = false, phoneIp = null).verdict)
        assertEquals(Verdict.WARN, wifiStep(wifi = true, vpn = true, phoneIp = "192.168.1.7").verdict)
        assertEquals(Verdict.OK, wifiStep(wifi = true, vpn = false, phoneIp = "192.168.1.7").verdict)
    }

    @Test
    fun stessaRete() {
        assertEquals(Fix.KODI_ADDRESS, kodiChosenStep("", "192.168.1.7", 24).fix)
        assertEquals(Verdict.OK, kodiChosenStep("192.168.1.50:8080", "192.168.1.7", 24).verdict)
        val other = kodiChosenStep("192.168.0.50:8080", "192.168.1.7", 24)
        assertEquals(Verdict.FAIL, other.verdict)
        assertTrue(other.detail.contains("192.168.0.50"))
        // Un nome al posto dell'IP: non si sa, si va avanti
        assertEquals(Verdict.OK, kodiChosenStep("firetv.local:8080", "192.168.1.7", 24).verdict)
    }

    @Test
    fun kodiTuttoBene() = FakeKodi().use { fake ->
        val steps = kodiSteps(Kodi(fake.host, ""), hasLogin = false)
        assertEquals(listOf(Verdict.OK, Verdict.OK, Verdict.OK), steps.map { it.verdict })
        assertEquals("Kodi 21.1", steps[2].detail)
    }

    @Test
    fun kodiVecchio() = FakeKodi().use { fake ->
        fake.major = 18
        val version = kodiSteps(Kodi(fake.host, ""), hasLogin = false).last()
        assertEquals(Verdict.WARN, version.verdict)
        assertTrue(version.advice.contains("19"))
    }

    @Test
    fun accesso() = FakeKodi(login = "kodi:segreta").use { fake ->
        val missing = kodiSteps(Kodi(fake.host, ""), hasLogin = false)
        assertEquals(listOf(Verdict.OK, Verdict.FAIL, Verdict.SKIP), missing.map { it.verdict })
        assertTrue(missing[1].detail.contains("non li ha"))
        val wrong = kodiSteps(Kodi(fake.host, "kodi:sbagliata"), hasLogin = true)
        assertEquals(Verdict.FAIL, wrong[1].verdict)
        assertTrue(wrong[1].detail.contains("non accetta"))
        assertEquals(Verdict.OK, kodiSteps(Kodi(fake.host, "kodi:segreta"), hasLogin = true)[1].verdict)
    }

    @Test
    fun nessunoRisponde() {
        // Una porta appena liberata: nessuno ascolta
        val port = ServerSocket(0).use { it.localPort }
        val steps = kodiSteps(Kodi("127.0.0.1:$port", ""), hasLogin = false)
        assertEquals(1, steps.size)
        assertEquals(Verdict.FAIL, steps[0].verdict)
        assertTrue(steps[0].advice.contains("controllo remoto via HTTP"))
        assertFalse(steps[0].advice.contains("riavvia", ignoreCase = true))
    }

    @Test
    fun portaSbagliata() = TinyHttp { TinyHttp.Response(404) }.use { other ->
        val steps = kodiSteps(Kodi("127.0.0.1:${other.port}", ""), hasLogin = false)
        assertEquals(Verdict.FAIL, steps.single().verdict)
        assertTrue(steps.single().detail.contains("non è Kodi"))
    }

    @Test
    fun kodiLeggeIFileDelTelefono() = FakeKodi().use { fake ->
        val relay = Relay()
        try {
            val step = relayStep(Kodi(fake.host, ""), relay, "127.0.0.1", wait = 3000)
            assertEquals(Verdict.OK, step.verdict)
            assertTrue(fake.notifications.single().startsWith("http://127.0.0.1:${relay.port()}/check-"))
        } finally {
            relay.close()
        }
    }

    @Test
    fun kodiNonArrivaAlTelefono() = FakeKodi().use { fake ->
        fake.fetchesImages = false
        val relay = Relay()
        try {
            val step = relayStep(Kodi(fake.host, ""), relay, "127.0.0.1", wait = 500)
            assertEquals(Verdict.WARN, step.verdict)
            assertTrue(step.advice.contains("rete ospiti"))
            assertEquals(Verdict.SKIP, relayStep(Kodi(fake.host, ""), relay, null).verdict)
        } finally {
            relay.close()
        }
    }

    @Test
    fun annuncio() {
        assertEquals(Verdict.OK, announceStep("192.168.1.50:8080", listOf("192.168.1.50:8080")).verdict)
        val moved = announceStep("192.168.1.50:8080", listOf("192.168.1.51:8080"))
        assertEquals(Verdict.WARN, moved.verdict)
        assertEquals(Fix.USE_FOUND_KODI, moved.fix)
        assertEquals("192.168.1.51:8080", moved.found)
        assertEquals(Fix.USE_FOUND_KODI, announceStep("", listOf("192.168.1.51:8080")).fix)
        assertEquals(Fix.KODI_ADDRESS, announceStep("192.168.1.50:8080", listOf("192.168.1.51:8080", "192.168.1.52:8080")).fix)
        val silent = announceStep("192.168.1.50:8080", emptyList())
        assertEquals(Verdict.WARN, silent.verdict)
        assertTrue(silent.advice.contains("Annuncia servizi"))
    }

    @Test
    fun adb() {
        assertEquals(Verdict.SKIP, adbStep(null, false).verdict)
        assertEquals(Verdict.OK, adbStep("192.168.1.50", true).verdict)
        assertEquals(Verdict.WARN, adbStep("192.168.1.50", false).verdict)
    }

    @Test
    fun riepilogoEInglese() {
        val ok = CheckStep("a", Verdict.OK, "")
        val warn = CheckStep("b", Verdict.WARN, "")
        val fail = CheckStep("c", Verdict.FAIL, "")
        assertTrue(checkSummary(listOf(ok, ok)).startsWith("Tutto a posto"))
        assertTrue(checkSummary(listOf(ok, warn)).startsWith("Kodi è pronto"))
        assertTrue(checkSummary(listOf(fail, warn)).startsWith("Un passo"))
        assertTrue(checkSummary(listOf(fail, fail)).startsWith("2 passi"))
        Lang.english = true
        assertEquals("All good: Kodi is ready for videos.", checkSummary(listOf(ok)))
        assertEquals("Phone on Wi-Fi", wifiStep(wifi = true, vpn = false, phoneIp = "192.168.1.7").title)
    }
}
