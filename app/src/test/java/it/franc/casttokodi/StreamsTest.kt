package it.franc.casttokodi

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

// Il giro intero senza Fire TV: il telefono legge il sito finto (FakeSite), sceglie la qualità, passa playlist e
// chiave, e il Kodi finto (FakeKodi) riproduce scaricando tutto come farebbe quello vero.
class StreamsTest {

    private val headers = listOf("Referer" to "https://animeunity.so/anime/1", "User-Agent" to "Telefono")

    private fun withRelay(test: (Streams) -> Unit) {
        val relay = Relay()
        try {
            test(Streams(relay) { "127.0.0.1" })
        } finally {
            relay.close()
        }
    }

    @Test
    fun giroCompletoDalTelefonoAKodi() = withRelay { streams ->
        FakeSite().use { site ->
            FakeKodi().use { kodi ->
                val file = streams.kodiFile("${site.base}/master.m3u8", headers, viaPhone = true)
                // La playlist la serve il telefono, gli header restano per i pezzi
                assertTrue(file, file.startsWith("http://127.0.0.1:"))
                assertTrue(file, file.endsWith("|Referer=https%3A%2F%2Fanimeunity.so%2Fanime%2F1&User-Agent=Telefono"))
                Kodi(kodi.host, "").playNow(JSONObject().put("file", file))

                // Kodi apre la playlist dal telefono: solo la qualità migliore, chiave sul telefono, pezzi sul sito
                val playlist = kodi.fetchPlaying()
                assertTrue(playlist, "${site.base}/1080p/0000.ts" in playlist)
                assertTrue(playlist, "480p" !in playlist)
                val key = Regex("URI=\"([^\"]+)\"").find(playlist)!!.groupValues[1]
                assertTrue(key, key.startsWith("http://127.0.0.1:"))
                assertArrayEquals(FakeSite.KEY, URL(key).readBytes())
                assertEquals("pezzo 0", FakeKodi.fetch("${site.base}/1080p/0000.ts|${file.substringAfter('|')}"))

                // Il telefono ha chiesto al sito una volta sola master, qualità e chiave, con il Referer della pagina
                assertEquals(1, site.hits("/master.m3u8"))
                assertEquals(1, site.hits("/1080p.m3u8"))
                assertEquals(1, site.hits("/storage/enc.key"))
                assertEquals(0, site.hits("/480p.m3u8"))
                assertEquals("https://animeunity.so/anime/1", site.referers["/master.m3u8"])
                assertEquals("https://animeunity.so/anime/1", site.referers["/1080p/0000.ts"])
            }
        }
    }

    // Sottotitoli: quelli della master e il .srt della pagina passano dal telefono, in una master con la qualità
    // migliore; Kodi li legge tutti all'avvio, i pezzi del video li prende dal sito
    @Test
    fun sottotitoliDalTelefono() = withRelay { streams ->
        FakeSite().use { site ->
            var sent: List<SubtitleTrack> = emptyList()
            val file = streams.kodiFile("${site.base}/master-subs.m3u8", headers, viaPhone = true,
                subtitles = listOf(SiteSubtitle("${site.base}/page/episodio_ita.srt", headers))) { sent = it }
            assertEquals("con sottotitoli in italiano e inglese", subtitlesNote(sent))
            val master = FakeKodi.fetch(file)
            val tracks = Regex("NAME=\"([^\"]+)\".*URI=\"([^\"]+)\"").findAll(master).map { it.groupValues[1] to it.groupValues[2] }.toList()
            assertEquals(listOf("Italiano", "English · Forced", "Italiano · dal sito"), tracks.map { it.first })
            assertTrue(master, "BANDWIDTH=4500000" in master)
            // La qualità migliore, dal telefono, con i pezzi sul sito
            val video = master.lines().last { it.isNotBlank() }
            assertTrue(video, video.startsWith("http://127.0.0.1:"))
            assertTrue(FakeKodi.fetch(video).contains("${site.base}/1080p/0000.ts"))
            // Ogni traccia: una playlist di un pezzo, lungo quanto il video, con il file intero sul telefono
            val ita = FakeKodi.fetch(tracks[0].second)
            assertTrue(ita, "#EXTINF:8.000," in ita)
            val vtt = FakeKodi.fetch(ita.lines().first { it.startsWith("http") })
            assertTrue(vtt, "Ciao" in vtt && "Arrivederci" in vtt)
            val srt = FakeKodi.fetch(FakeKodi.fetch(tracks[2].second).lines().first { it.startsWith("http") })
            assertTrue(srt, srt.startsWith("WEBVTT") && "00:00:01.000 --> 00:00:02.500" in srt)
            assertEquals(1, site.hits("/subs/ita/1.vtt"))
        }
    }

    // Audio a parte (vidxgo, 2.7.2): Kodi riceveva la master intera e la Fire TV superava i 30 s del demuxer.
    // Ora il telefono serve una master piccola: la qualità migliore e la traccia audio predefinita, chiavi comprese
    @Test
    fun audioAParteMasterRidottaDalTelefono() = withRelay { streams ->
        FakeSite().use { site ->
            var report = ""
            val file = streams.kodiFile("${site.base}/master-audio.m3u8", headers, viaPhone = true, onSegments = { report = it() })
            // Nel diario com'è fatto il primo pezzo di video e audio, senza indirizzi completi
            assertTrue(report, "Video · 127.0.0.1" in report && "Audio · 127.0.0.1" in report && "AES-128" in report)
            assertTrue(report, "token" !in report)
            assertTrue(report, "solo User-Agent: HTTP 200" in report && "Cookie per il CDN: no" in report)
            assertTrue(file, file.startsWith("http://127.0.0.1:"))
            val master = FakeKodi.fetch(file.substringBefore('|'))
            assertEquals(1, master.lines().count { it.startsWith("#EXT-X-STREAM-INF:") })
            assertEquals(1, master.lines().count { it.startsWith("#EXT-X-MEDIA:") })
            assertTrue(master, "BANDWIDTH=4500000" in master && "SUBTITLES" !in master && "English" !in master)
            val audio = Regex("URI=\"([^\"]+)\"").find(master)!!.groupValues[1]
            assertTrue(audio, audio.startsWith("http://127.0.0.1:"))
            assertTrue(FakeKodi.fetch(audio).contains("${site.base}/audio/ita/0000.ts"))
            val video = master.lines().last { it.isNotBlank() }
            assertTrue(video, video.startsWith("http://127.0.0.1:") && video != audio)
            val playlist = FakeKodi.fetch(video)
            assertTrue(playlist, "${site.base}/1080p/0000.ts" in playlist)
            val key = Regex("URI=\"([^\"]+)\"").find(playlist)!!.groupValues[1]
            assertArrayEquals(FakeSite.KEY, URL(key).readBytes())
            assertEquals(0, site.hits("/audio/eng.m3u8"))
            assertEquals(0, site.hits("/480p.m3u8"))
        }
    }

    // Diagnosi dei pezzi più tardi: il telefono richiede il pezzo che Kodi starebbe scaricando e lo dice nel diario
    @Test
    fun pezziPiuTardiNelDiario() = withRelay { streams ->
        FakeSite().use { site ->
            val lines = java.util.concurrent.LinkedBlockingQueue<String>()
            streams.probeLater("${site.base}/1080p.m3u8", headers, { lines.add(it) }, minutesList = listOf(0), minute = 1)
            val line = lines.poll(5, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue(line, line != null && "dopo 0 min" in line && "HTTP 200" in line && "come ffmpeg" in line)
        }
    }

    // In coda niente sottotitoli dal telefono: il link resta quello diretto
    @Test
    fun inCodaSenzaSottotitoli() = withRelay { streams ->
        FakeSite().use { site ->
            val file = streams.kodiFile("${site.base}/master-subs.m3u8", headers, viaPhone = false,
                subtitles = listOf(SiteSubtitle("${site.base}/page/episodio_ita.srt", headers)))
            assertEquals("${site.base}/1080p.m3u8?token=x", queueKey(file))
            assertEquals(0, site.hits("/subs/ita.m3u8"))
        }
    }

    // In coda il link va diretto alla qualità migliore: quando tocca a lui il telefono può essere spento
    @Test
    fun inCodaSenzaTelefono() = withRelay { streams ->
        FakeSite().use { site ->
            val file = streams.kodiFile("${site.base}/master.m3u8", headers, viaPhone = false)
            assertEquals("${site.base}/1080p.m3u8?token=x", queueKey(file))
            assertEquals(FakeSite.media("1080p"), FakeKodi.fetch(file))
            assertEquals(0, site.hits("/storage/enc.key"))
        }
    }

    // vidxgo: la master vale una volta sola. Quella scaricata per il WebView si riusa, senza un'altra richiesta.
    @Test
    fun playlistMonousoRiusata() = withRelay { streams ->
        FakeSite(oneShot = true).use { site ->
            val master = "${site.base}/master.m3u8"
            streams.capture(master, URL(master).readBytes(), master)
            val file = streams.kodiFile(master, headers, viaPhone = true)
            assertEquals(1, site.hits("/master.m3u8"))
            assertTrue(file, file.startsWith("http://127.0.0.1:"))
            assertTrue(FakeKodi.fetch(file).contains("${site.base}/1080p/0001.ts"))
        }
    }

    // Senza la copia la seconda richiesta prende 403: si manda il link com'era, e Kodi avrà lo stesso problema
    @Test
    fun playlistMonousoSenzaCopia() = withRelay { streams ->
        FakeSite(oneShot = true).use { site ->
            val master = "${site.base}/master.m3u8"
            URL(master).readBytes()
            var reason: String? = null
            assertEquals(master, queueKey(streams.kodiFile(master, headers, viaPhone = true, onUnreadable = { reason = it })))
            // Lo si dice, invece di mandarlo in silenzio
            assertEquals("HTTP 403", reason)
        }
    }

    // 2026-12-26: il sito rifiuta la playlist all'app e la dà solo al WebView. Il motivo detto è il primo rifiuto
    @Test
    fun playlistRifiutataAllAppSiDiceIlPerche() = withRelay { streams ->
        FakeSite(oneShot = true).use { site ->
            val master = "${site.base}/master.m3u8"
            URL(master).readBytes()
            streams.refused(master, "HTTP 401")
            var reason: String? = null
            streams.kodiFile(master, headers, viaPhone = true, onUnreadable = { reason = it })
            assertEquals("HTTP 401", reason)
        }
    }

    @Test
    fun playlistLettaNessunAvviso() = withRelay { streams ->
        FakeSite().use { site ->
            var reason: String? = null
            streams.kodiFile("${site.base}/master.m3u8", headers, viaPhone = true, onUnreadable = { reason = it })
            assertEquals(null, reason)
        }
    }

    @Test
    fun sitoRottoSiMandaIlLinkCosiCome() = withRelay { streams ->
        FakeSite(broken = true).use { site ->
            val master = "${site.base}/master.m3u8"
            assertEquals(master, queueKey(streams.kodiFile(master, headers, viaPhone = true)))
        }
    }

    // Senza Wi-Fi (nessun IP locale) Kodi riceve il link diretto alla qualità
    @Test
    fun senzaWifiLinkDiretto() {
        val relay = Relay()
        try {
            FakeSite().use { site ->
                val file = Streams(relay) { null }.kodiFile("${site.base}/master.m3u8", headers, viaPhone = true)
                assertEquals("${site.base}/1080p.m3u8?token=x", queueKey(file))
            }
        } finally {
            relay.close()
        }
    }

    @Test
    fun mp4NonSiTocca() = withRelay { streams ->
        FakeSite().use { site ->
            val file = streams.kodiFile("${site.base}/film.mp4?t=1", headers, viaPhone = true)
            assertEquals("${site.base}/film.mp4?t=1", queueKey(file))
            assertEquals(0, site.hits("/film.mp4"))
        }
    }

    // Anteprima: durata e un pezzo decifrato della qualità più leggera, senza toccare quella buona
    @Test
    fun anteprimaDallaQualitaLeggera() = withRelay { streams ->
        FakeSite().use { site ->
            val preview = streams.preview("${site.base}/master.m3u8", headers)
            assertEquals(8L, preview.seconds)
            assertEquals("anteprima 0", String(preview.sample!!))
            assertEquals(1, site.hits("/480p.m3u8"))
            assertEquals(0, site.hits("/1080p.m3u8"))
            assertEquals("https://animeunity.so/anime/1", site.referers["/480p/0000.ts"])
        }
    }

    // Dopo l'anteprima la master monouso non si richiede: l'invio usa la copia
    @Test
    fun anteprimaNonConsumaLaPlaylistMonouso() = withRelay { streams ->
        FakeSite(oneShot = true).use { site ->
            val master = "${site.base}/master.m3u8"
            streams.preview(master, headers)
            val file = streams.kodiFile(master, headers, viaPhone = true)
            assertEquals(1, site.hits("/master.m3u8"))
            assertTrue(FakeKodi.fetch(file).contains("${site.base}/1080p/0001.ts"))
        }
    }

    // Pezzi troppo grossi: niente immagine, la durata resta
    @Test
    fun anteprimaSenzaPezzoTroppoGrosso() = withRelay { streams ->
        FakeSite().use { site ->
            val preview = streams.preview("${site.base}/master.m3u8", headers, limit = 4)
            assertEquals(8L, preview.seconds)
            assertEquals(null, preview.sample)
        }
    }

    @Test
    fun linkVecchioAllInvio() {
        val streams = Streams(Relay()) { "127.0.0.1" }
        assertEquals(null, streams.capturedAge("https://cdn.example/a/master.m3u8"))
        streams.capture("https://cdn.example/a/master.m3u8", "#EXTM3U".toByteArray(), "https://cdn.example/a/master.m3u8", now = 1_000)
        assertEquals(60_000L, streams.capturedAge("https://cdn.example/a/master.m3u8", now = 61_000))
        assertFalse(staleLink(streams.capturedAge("https://cdn.example/a/master.m3u8", now = 61_000)))
        assertTrue(staleLink(streams.capturedAge("https://cdn.example/a/master.m3u8", now = 3 * 60_000L)))
        assertFalse(staleLink(null))
    }

    @Test
    fun ultimaPlaylistPresaDopo() {
        val streams = Streams(Relay()) { "127.0.0.1" }
        streams.capture("https://a.example/1.m3u8", "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nv.m3u8".toByteArray(), "https://a.example/1.m3u8", now = 100)
        streams.capture("https://b.example/2.m3u8", "#EXTM3U".toByteArray(), "https://b.example/2.m3u8", now = 300)
        val master = { _: String, body: ByteArray -> "STREAM-INF" in String(body) }
        assertEquals(null, streams.newestSince(150, master))
        assertEquals("https://a.example/1.m3u8", streams.newestSince(50, master))
        assertEquals("https://b.example/2.m3u8", streams.newestSince(150) { _, _ -> true })
    }
}
