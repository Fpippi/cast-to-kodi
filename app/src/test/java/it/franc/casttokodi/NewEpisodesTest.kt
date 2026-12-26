package it.franc.casttokodi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Notifica quando esce un episodio nuovo (#175): quali serie si controllano, cosa si chiede al sito e quando si avvisa
class NewEpisodesTest {

    private fun unity(number: Int, watched: Boolean = true, count: Int? = null, newEpisodes: Boolean? = null) = Show(
        "animeunity:/anime/1234-jojo", "animeunity", "www.animeunity.so", "JoJo",
        listOf(Episode(null, number, "/anime/1234-jojo/${56780 + number}", "f$number", 1400, 1400, watched, 1000)),
        count = count, newEpisodes = newEpisodes,
    )

    private fun saturn(number: Int) = Show(
        "animesaturn:/anime/chainsaw-man-ita", "animesaturn", "animesaturn.ro", "Chainsaw Man (ITA)",
        listOf(Episode(null, number, "/chainsaw-man-ita-ep-$number/", "s$number", 1400, 1400, true, 1000)),
    )

    private fun other() = Show("serietv:breaking bad", "serietv", "serietv.example", "Breaking Bad",
        listOf(Episode(1, 5, "/watch/12?e=5", "b", 0, 0, true, 1000)))

    @Test
    fun soloLeSerieCheLAppSaControllare() {
        val checks = episodeChecks(listOf(unity(5), saturn(3), other()), mapOf("animeunity" to "www.animeunity.to"), general = true)
        assertEquals(2, checks.size)
        // AnimeUnity: la pagina della serie sull'ultimo dominio visto
        assertEquals("https://www.animeunity.to/anime/1234-jojo", checks[0].url)
        assertEquals(EpisodeSource.VIXCLOUD_LIST, checks[0].source)
        assertEquals(5, checks[0].after)
        // AnimeSaturn: la pagina dell'episodio dopo
        assertEquals("https://animesaturn.ro/chainsaw-man-ita-ep-4/", checks[1].url)
        assertEquals(4, checks[1].next?.number)
    }

    @Test
    fun spentoFinitaOSceltaDellaSerie() {
        assertTrue(episodeChecks(listOf(unity(5)), emptyMap(), general = false).isEmpty())
        assertEquals(1, episodeChecks(listOf(unity(5, newEpisodes = true)), emptyMap(), general = false).size)
        assertTrue(episodeChecks(listOf(unity(5, newEpisodes = false)), emptyMap(), general = true).isEmpty())
        // Visto l'ultimo: la serie è finita, niente da aspettare
        assertTrue(episodeChecks(listOf(unity(12, count = 12)), emptyMap(), general = true).isEmpty())
        assertFalse(newEpisodesOn(unity(5), false))
        val shows = withNewEpisodes(listOf(unity(5)), "animeunity:/anime/1234-jojo", true)
        assertEquals(true, shows[0].newEpisodes)
        // Resta dopo un invio e nel salvataggio
        val again = withSent(shows, episodeFromPage("www.animeunity.so", "/anime/1234-jojo/56786", null, "JoJo Episodio 6")!!, "www.animeunity.so", "f6", 2000, playing = true)
        assertEquals(true, showsFromJson(showsToJson(again))[0].newEpisodes)
    }

    private val page = """<html><body><video-player anime="{&quot;title&quot;:&quot;JoJo&quot;}" episodes="[{&quot;id&quot;:56785,&quot;number&quot;:&quot;5&quot;},{&quot;id&quot;:56786,&quot;number&quot;:&quot;6&quot;},{&quot;id&quot;:56787,&quot;number&quot;:&quot;6.5&quot;}]" embed_url="x"></video-player></body></html>"""

    @Test
    fun elencoDegliEpisodiDalPlayer() {
        assertEquals(listOf(5 to "56785", 6 to "56786"), playerEpisodes(page))
        assertNull(playerEpisodes("<html>Just a moment...</html>"))
        // Player con un altro nome ma gli stessi attributi
        assertEquals(listOf(5 to "56785", 6 to "56786"), playerEpisodes(page.replace("video-player", "anime-player")))
        assertEquals("<a & 'b'>", htmlUnescape("&lt;a &amp; &#39;b&#x27;&gt;"))
    }

    @Test
    fun rispostaDiAnimeUnity() {
        val check = episodeChecks(listOf(unity(5)), emptyMap(), general = true).single()
        val found = vixCloudListAnswer(check, 200, page)
        assertEquals(6, found.found?.number)
        assertEquals("/anime/1234-jojo/56786", found.found?.path)
        val five = episodeChecks(listOf(unity(6)), emptyMap(), general = true).single()
        assertNull(vixCloudListAnswer(five, 200, page).found)
        assertFalse(vixCloudListAnswer(five, 200, page).unknown)
        // Cloudflare, sito giù o pagina senza player: non si sa
        assertTrue(vixCloudListAnswer(check, 403, null).unknown)
        assertEquals("player", vixCloudListAnswer(check, 200, "<html></html>").problem)
        // Elenco che si ferma prima dell'episodio in corso (serie lunghe): non si sa
        assertTrue(vixCloudListAnswer(episodeChecks(listOf(unity(130)), emptyMap(), general = true).single(), 200, page).unknown)
    }

    @Test
    fun rispostaDiAnimeSaturn() {
        val check = episodeChecks(listOf(saturn(3)), emptyMap(), general = true).single()
        assertEquals("/chainsaw-man-ita-ep-4/", episodePageAnswer(check, 200).found?.path)
        assertNull(episodePageAnswer(check, 404).found)
        assertTrue(episodePageAnswer(check, 503).unknown)
        assertTrue(episodePageAnswer(check, 0).unknown)
    }

    @Test
    fun avvisaSoloPerUnEpisodioCheIeriNonCera() {
        val check = episodeChecks(listOf(saturn(3)), emptyMap(), general = true).single()
        // Primo controllo: il 4 c'è già (si è indietro o è uscito prima): niente avviso
        assertEquals(null to false, afterCheck(null, check, episodePageAnswer(check, 200)))
        // Il 4 non c'è: lo si aspetta
        assertEquals(4 to false, afterCheck(null, check, episodePageAnswer(check, 404)))
        // Il giorno dopo c'è: avviso, una volta sola
        assertEquals(null to true, afterCheck(4, check, episodePageAnswer(check, 200)))
        // Il sito non risponde: si aspetta ancora
        assertEquals(4 to false, afterCheck(4, check, episodePageAnswer(check, 0)))
        // Si aspettava un altro episodio (nel frattempo si è andati avanti con la serie): niente avviso
        assertEquals(null to false, afterCheck(3, check, episodePageAnswer(check, 200)))
    }

    @Test
    fun attesaSalvataSoloPerLeSerieCheCiSono() {
        val waits = waitsFromJson(waitsToJson(mapOf("animesaturn:/anime/chainsaw-man-ita" to 4, "vecchia" to 2), listOf(saturn(3))))
        assertEquals(mapOf("animesaturn:/anime/chainsaw-man-ita" to 4), waits)
        assertTrue(waitsFromJson("rotto").isEmpty())
        assertNotNull(newEpisodeTitle(4))
    }
}
