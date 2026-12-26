package it.franc.casttokodi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KodisTest {
    private val salotto = SavedKodi("a", "Salotto", "192.168.1.50:8080", "Kodi (FireTV)", manual = false, adbHost = "192.168.1.50")
    private val camera = SavedKodi("b", "", "192.168.1.60:8080", "Kodi (Box)", manual = true)

    private fun active(host: String, name: String = "", adb: String? = null) = SavedKodi("", "", host, name, false, adb)

    @Test
    fun jsonAndataERitorno() {
        val back = kodisFromJson(kodisToJson(listOf(salotto, camera)))
        assertEquals(2, back.size)
        assertEquals("Salotto", back[0].label)
        assertEquals("192.168.1.50", back[0].adbHost)
        assertNull(back[1].adbHost)
        assertEquals(true, back[1].manual)
        assertEquals(emptyList<SavedKodi>(), kodisFromJson(null))
        assertEquals(emptyList<SavedKodi>(), kodisFromJson("non json"))
    }

    @Test
    fun dispositivoSalvatoESeguito() {
        val tv = salotto.copy(device = "androidtv")
        assertEquals("androidtv", kodisFromJson(kodisToJson(listOf(tv)))[0].device)
        assertNull(kodisFromJson(kodisToJson(listOf(salotto)))[0].device)
        // L'attivo cambia dispositivo: la sua voce lo segue; senza valore resta quello di prima
        val (list, _) = syncActive(listOf(salotto), "a", SavedKodi("", "", salotto.host, device = "other"), "n")
        assertEquals("other", list[0].device)
        val (same, _) = syncActive(listOf(tv), "a", active(salotto.host), "n")
        assertEquals("androidtv", same[0].device)
    }

    @Test
    fun nomeDaMostrare() {
        assertEquals("Salotto", kodiTitle(salotto))
        assertEquals("Kodi (Box)", kodiTitle(camera))
        assertEquals("1.2.3.4:8080", kodiTitle(SavedKodi("c", "", "1.2.3.4:8080")))
    }

    @Test
    fun conUnSoloKodiSiAggiungeDaSolo() {
        // Primo avvio con questa versione: l'elenco è vuoto, il Kodi già scelto ci entra
        val (list, id) = syncActive(emptyList(), null, active("192.168.1.50:8080", "Kodi (FireTV)"), "nuovo")
        assertEquals(1, list.size)
        assertEquals("nuovo", id)
        assertEquals("Kodi (FireTV)", kodiTitle(list[0]))
    }

    @Test
    fun senzaKodiSceltoNonCambiaNiente() {
        val (list, id) = syncActive(listOf(salotto), "a", null, "nuovo")
        assertEquals(listOf(salotto), list)
        assertEquals("a", id)
        assertNull(syncActive(listOf(salotto), "sparito", null, "nuovo").second)
    }

    @Test
    fun lAttivoCheCambiaIndirizzoSiAggiornaETieneIlNome() {
        val (list, id) = syncActive(listOf(salotto, camera), "a", active("192.168.1.77:8080", "Kodi (FireTV)"), "nuovo")
        assertEquals("a", id)
        assertEquals(2, list.size)
        assertEquals("192.168.1.77:8080", list[0].host)
        assertEquals("Salotto", list[0].label)
        // L'ADB non ancora trovato al nuovo indirizzo: resta l'ultimo noto
        assertEquals("192.168.1.50", list[0].adbHost)
    }

    @Test
    fun unKodiNuovoGiaSalvatoSiRitrovaPerIndirizzo() {
        val (list, id) = syncActive(listOf(salotto, camera), null, active("192.168.1.60:8080", "Kodi (Box)"), "nuovo")
        assertEquals("b", id)
        assertEquals(2, list.size)
    }

    @Test
    fun unKodiNuovoSiAggiungeInFondo() {
        val (list, id) = syncActive(listOf(salotto), null, active("192.168.1.70:8080"), "nuovo")
        assertEquals("nuovo", id)
        assertEquals(listOf("a", "nuovo"), list.map { it.id })
    }

    @Test
    fun spostatoSullIndirizzoDiUnAltroNonFaDoppioni() {
        val (list, id) = syncActive(listOf(salotto, camera), "a", active("192.168.1.60:8080"), "nuovo")
        assertEquals("a", id)
        assertEquals(listOf("a"), list.map { it.id })
    }

    @Test
    fun aggiungiRinominaTogli() {
        val added = withKodiAdded(listOf(salotto), camera)
        assertEquals(2, added.size)
        assertEquals(added, withKodiAdded(added, SavedKodi("z", "", camera.host)))
        assertEquals("Camera", withKodiLabel(added, "b", "  Camera ").first { it.id == "b" }.label)
        assertEquals(listOf("a"), withoutKodi(added, "b").map { it.id })
    }

    @Test
    fun soloQuelliTrovatiNonSalvati() {
        assertEquals(listOf("192.168.1.90:8080"), notSaved(listOf(salotto, camera), listOf("192.168.1.50:8080", "192.168.1.90:8080")))
    }

    @Test
    fun nomeProposto() {
        assertEquals("Kodi (Pi)", suggestedKodiLabel(listOf(salotto), "Kodi (Pi)"))
        assertEquals("Kodi 2", suggestedKodiLabel(listOf(salotto), ""))
        assertEquals("Kodi 2", suggestedKodiLabel(listOf(salotto), "salotto"))
        assertEquals("Kodi 3", suggestedKodiLabel(listOf(salotto, SavedKodi("c", "Kodi 2", "1.1.1.1:80")), ""))
    }

    @Test
    fun unisciDalBackupAggiungeSoloIndirizziNuovi() {
        val merged = kodisFromJson(mergeKodis(kodisToJson(listOf(salotto)), kodisToJson(listOf(SavedKodi("x", "Altro", salotto.host), camera))))
        assertEquals(listOf("Salotto", "Kodi (Box)"), merged.map { kodiTitle(it) })
    }
}
