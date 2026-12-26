package it.franc.casttokodi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class LiveLinkTest {
    // CDN finto come quello del player vidxgo: ogni master ha un token nuovo nel percorso, e i pezzi rispondono solo
    // con il token dell'ultima master (prima del 403 vero ci vogliono 3 minuti, qui basta il cambio)
    private class Cdn : AutoCloseable {
        @Volatile var token = 0
        val server = TinyHttp { request ->
            val path = request.path
            when {
                path == "/master.m3u8" -> {
                    token++
                    TinyHttp.Response(200, ("#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"ita\",DEFAULT=YES,URI=\"/t$token/index-a1.m3u8\"\n" +
                        "#EXT-X-STREAM-INF:BANDWIDTH=900,AUDIO=\"a\"\n/t$token/index-v1-a1.m3u8\n" +
                        "#EXT-X-STREAM-INF:BANDWIDTH=300,AUDIO=\"a\"\n/t$token/index-v2-a1.m3u8\n").toByteArray())
                }
                path.endsWith(".m3u8") -> {
                    val name = path.substringAfterLast('/').removePrefix("index-").removeSuffix(".m3u8")
                    TinyHttp.Response(200, ("#EXTM3U\n#EXT-X-TARGETDURATION:6\n" + (1..3).joinToString("") { "#EXTINF:6.0,\nseg-$it-$name.ts\n" } + "#EXT-X-ENDLIST\n").toByteArray())
                }
                path.startsWith("/t$token/") -> TinyHttp.Response(200, "pezzo ${path.substringAfterLast('/')}".toByteArray())
                else -> TinyHttp.Response(403, "<!DOCTYPE html>".toByteArray(), "text/html")
            }
        }
        val base = "http://127.0.0.1:${server.port}"
        override fun close() = server.close()
    }

    private fun fetch(url: String) = URL(url).readBytes().let { String(it) }
    private fun download(url: String) = URL(url).openConnection().let { it.getInputStream().use { s -> s.readBytes() } to it.url.toString() }

    @Test
    fun pezziDallUltimaPlaylist() = Cdn().use { cdn ->
        val relay = Relay()
        try {
            val base = "http://127.0.0.1:${relay.port()}"
            var now = 0L
            val link = LiveLink(relay, base, ::download) { now }
            val kodiUrl = link.start(download("${cdn.base}/master.m3u8").first, "${cdn.base}/master.m3u8")
            assertEquals("$base/l${link.id}.m3u8", kodiUrl)

            // Master ridotta: qualità migliore e audio, entrambi dal telefono; i pezzi puntano al Relay
            val master = fetch(kodiUrl!!)
            assertTrue(master, "$base/l${link.id}-v.m3u8" in master && "$base/l${link.id}-a.m3u8" in master)
            val video = fetch("$base/l${link.id}-v.m3u8")
            assertTrue(video, "$base/l${link.id}/v/0.ts" in video && "$base/l${link.id}/v/2.ts" in video && "#EXT-X-ENDLIST" in video)
            assertFalse(video, "t1" in video)

            // Il Relay rimanda al sito, Kodi segue il rimando
            assertEquals("pezzo seg-2-v1-a1.ts", fetch("$base/l${link.id}/v/1.ts"))
            val redirect = URL("$base/l${link.id}/a/0.ts").openConnection() as HttpURLConnection
            redirect.instanceFollowRedirects = false
            assertEquals(302, redirect.responseCode)
            assertEquals("${cdn.base}/t1/seg-1-a1.ts", redirect.getHeaderField("Location"))

            // Master nuova (token 2): il vecchio indirizzo è rifiutato, il Relay rimanda al nuovo
            now = 100_000
            assertTrue(link.refresh(download("${cdn.base}/master.m3u8").first, "${cdn.base}/master.m3u8"))
            assertEquals(1, link.refreshes)
            assertEquals(100_000L, link.lastRefresh)
            assertEquals("pezzo seg-3-v1-a1.ts", fetch("$base/l${link.id}/v/2.ts"))
            assertEquals(3, link.asked)

            // Una playlist diversa non sostituisce quella buona
            assertFalse(link.refresh("#EXTM3U\n#EXTINF:6.0,\nx.ts\n".toByteArray(), "${cdn.base}/master.m3u8"))
            assertNotNull(link.lastError)
            assertEquals("pezzo seg-1-v1-a1.ts", fetch("$base/l${link.id}/v/0.ts"))

            link.stop()
            assertEquals(404, (URL("$base/l${link.id}/v/0.ts").openConnection() as HttpURLConnection).responseCode)
        } finally {
            relay.close()
        }
    }

    @Test
    fun rinnovaDaSoloEFinisceSenzaRichieste() = Cdn().use { cdn ->
        val relay = Relay()
        try {
            val link = LiveLink(relay, "http://127.0.0.1:${relay.port()}", ::download)
            link.start(download("${cdn.base}/master.m3u8").first, "${cdn.base}/master.m3u8")
            var ended = false
            val worker = link.keepAlive(every = 50, retry = 20, idle = 400, fetchMaster = { download("${cdn.base}/master.m3u8") }, onEnd = { ended = true })
            worker.join(5_000)
            assertTrue(ended)
            assertFalse(link.running)
            assertTrue("${link.refreshes}", link.refreshes >= 2)
        } finally {
            relay.close()
        }
    }

    @Test
    fun soloSulPlayerChiede() {
        assertTrue(needsLiveLink("https://cdn.v3.media-1.d2b.you:8443/x/master.m3u8", "https://v.vidxgo.co/e/abc"))
        assertTrue(needsLiveLink("https://cdn.v3.media-1.d2b.you:8443/x/master.m3u8", null))
        assertFalse(needsLiveLink("https://vixcloud.co/playlist/1?token=x", "https://vixcloud.co/embed/1"))
    }

    @Test
    fun paginaDelPlayerDaRiaprire() {
        val frames = mapOf("https://v.vidxgo.co" to "https://v.vidxgo.co/e/abc123?lang=it")
        val page = "https://sito.example/watch/42"
        assertEquals("https://v.vidxgo.co/e/abc123?lang=it", playerPage("https://v.vidxgo.co/", frames, page))
        assertEquals("https://v.vidxgo.co/e/zzz", playerPage("https://v.vidxgo.co/e/zzz", frames, page))
        assertEquals(page, playerPage("https://altro.example/", frames, page))
    }

    @Test
    fun stradePerIlRinnovo() {
        assertEquals(LIVE_WAYS, liveWays(null))
        assertEquals(listOf("pagina", "iframe", "cornice", "ricarica"), liveWays("pagina"))
        assertEquals(LIVE_WAYS, liveWays("sconosciuta"))
    }

    @Test
    fun corniceConIlPlayer() {
        val html = framePage("https://v.vidxgo.co/e/1?a=1&b=\"x\"")
        assertTrue(html, "src=\"https://v.vidxgo.co/e/1?a=1&amp;b=&quot;x&quot;\"" in html)
        assertTrue("autoplay" in html)
    }

    @Test
    fun diarioSenzaToken() {
        assertEquals("v.vidxgo.co/e/1", withoutQuery("https://v.vidxgo.co/e/1?token=segreto#x"))
        assertEquals("-", withoutQuery(null))
        assertEquals(listOf("m3u8", "jwplayer", "window.top", "token"),
            embedWords("<script src=jwplayer.js></script><script>if (window.top) load('a.m3u8?token=1')</script>"))
    }
}
