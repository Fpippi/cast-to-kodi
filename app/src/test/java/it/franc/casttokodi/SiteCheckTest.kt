package it.franc.casttokodi

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Avviso "il sito è cambiato" (#174): quando un errore degli script vuol dire sito cambiato e cosa finisce nel diario
class SiteCheckTest {
    @After
    fun italiano() {
        Lang.english = false
    }

    private val probe = """{"path":"/anime/1234-serie/101","title":"Serie Episodio 1","challenge":false,
        "counts":{"video-player":0,"iframe":1,"video":0,"a[href*=\"/watch?file=\"]":0},
        "attributes":[],"anime":[],"episodes":-1,"frames":["player.example/embed/1"],"master":"undefined","length":5120}"""

    @Test
    fun letturaDellaPagina() {
        val read = parseProbe(probe)!!
        assertEquals("/anime/1234-serie/101", read.path)
        assertEquals(0, read.counts["video-player"])
        assertEquals(listOf("player.example/embed/1"), read.frames)
        assertEquals(-1, read.episodes)
        assertNull(parseProbe(null))
        assertNull(parseProbe("non json"))
        assertNull(parseProbe("""{"error":"TypeError"}"""))
    }

    @Test
    fun sitoCambiatoSoloSeLaStrutturaManca() {
        val page = parseProbe(probe)
        val cloudflare = parseProbe(probe.replace("\"challenge\":false", "\"challenge\":true"))
        assertTrue(isSiteChange("player", page))
        assertTrue(isSiteChange("master", null))
        assertTrue(isSiteChange("TypeError: x is null", page))
        // La pagina di controllo di Cloudflare non ha il player, ma il sito non è cambiato
        assertFalse(isSiteChange("player", cloudflare))
        // Rete, episodio non ancora uscito, player nel riquadro lento: non sono siti cambiati
        listOf("http", "missing", "frame", "timeout", "", null).forEach { assertFalse(it.toString(), isSiteChange(it, page)) }
    }

    @Test
    fun risultatiDegliScript() {
        assertEquals("script", episodeInfoProblem(null))
        assertEquals("player", episodeInfoProblem(JSONObject("""{"error":"player"}""")))
        assertEquals("embed", episodeInfoProblem(JSONObject("""{"title":"Serie","number":"1","embed":""}""")))
        assertEquals("episode", episodeInfoProblem(JSONObject("""{"title":"Serie","number":"","embed":"https://p.example/embed/1"}""")))
        assertNull(episodeInfoProblem(JSONObject("""{"title":"Serie","number":"1","embed":"https://p.example/embed/1"}""")))

        assertEquals("script", nextEpisodesProblem(null))
        assertEquals("episode", nextEpisodesProblem(JSONObject("""{"error":"episode"}""")))
        assertEquals("next", nextEpisodesProblem(JSONObject("{}")))
        // Elenco vuoto: era l'ultimo episodio, non un sito cambiato
        assertNull(nextEpisodesProblem(JSONObject("""{"next":[]}""")))
    }

    @Test
    fun vocePerIlDiarioSenzaToken() {
        val detail = siteChangedDetail("Riprendi su Kodi", "https://sito.example/anime/1234-serie/101?token=segreto", "player", parseProbe(probe))
        assertTrue(detail, detail.contains("Funzione: Riprendi su Kodi"))
        assertTrue(detail, detail.contains("player (nella pagina non c'è il player (<video-player>))"))
        assertTrue(detail, detail.contains("video-player 0"))
        assertTrue(detail, detail.contains("Riquadri: player.example/embed/1"))
        assertTrue(detail, detail.contains("window.masterPlaylist: undefined"))
        // Il diario passa tutto da scrubLog: il token dell'indirizzo non resta
        val entry = logEntry(0, siteChangedTitle("sito.example"), detail)
        assertTrue(entry, entry.contains("sito.example è cambiato"))
        assertFalse(entry, entry.contains("segreto"))
        assertEquals("Pagina non letta.", probeSummary(null))
    }

    @Test
    fun elementiDelSitoEPaginaRiletta() {
        val more = probe.replace("\"length\":5120}", "\"length\":5120,\"custom\":[\"anime-player(anime episodes)\"]," +
            "\"fetched\":{\"status\":200,\"length\":9000,\"custom\":[\"anime-player(anime episodes embed_url)\"],\"episodes\":1}}")
        val read = parseProbe(more)!!
        assertEquals(listOf("anime-player(anime episodes)"), read.custom)
        assertEquals(FetchedPage(200, 9000, listOf("anime-player(anime episodes embed_url)"), 1), read.fetched)
        val summary = probeSummary(read)
        assertTrue(summary, summary.contains("Elementi del sito: anime-player(anime episodes)"))
        assertTrue(summary, summary.contains("Pagina riletta: HTTP 200, 9000 caratteri, 1 con episodes, elementi del sito: anime-player(anime episodes embed_url)"))
        // Il risultato delle versioni di prima, senza i campi nuovi, si legge ancora
        assertNull(parseProbe(probe)!!.fetched)
    }

    @Test
    fun avvisoInInglese() {
        Lang.english = true
        assertEquals("site.example has changed", siteChangedTitle("site.example"))
        assertTrue(siteChangedMessage("Resume on Kodi").contains("Resume on Kodi won't work until the app is updated"))
        assertEquals("the player has no window.masterPlaylist", siteErrorLabel("master"))
    }
}
