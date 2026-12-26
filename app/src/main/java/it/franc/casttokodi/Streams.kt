package it.franc.casttokodi

import kotlin.concurrent.thread
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

// Anteprima di un video HLS: durata e un pezzo già decifrato, da cui il telefono estrae un fotogramma
// error: perché il pezzo non c'è, quando manca
// subtitles: le lingue dei sottotitoli della master (null = lingua non detta), per il "CC" nella scelta del video
class Preview(val seconds: Long?, val sample: ByteArray?, val error: String? = null, val subtitles: List<String?> = emptyList())

// Il link da mandare a Kodi: una sola qualità della playlist HLS e, se serve, playlist e chiavi passate dal telefono.
// Niente android.*: lo prova StreamsTest con un sito finto e un Kodi finto. localIp: IPv4 del telefono sul Wi-Fi.
class Streams(private val relay: Relay, private val localIp: () -> String?) {
    // Playlist .m3u8 scaricate per il WebView: indirizzo → corpo e indirizzo finale (capturePlaylist)
    private val captured = LinkedHashMap<String, Pair<ByteArray, String>>()

    // Alcuni player (StreamingCommunity con vidxgo, 2026-10-21) danno playlist con un token che vale una volta sola:
    // la copia scaricata per il WebView si riusa all'invio, senza rifare la richiesta
    fun capture(url: String, body: ByteArray, finalUrl: String, now: Long = System.currentTimeMillis()) = synchronized(captured) {
        captured.remove(url)
        captured[url] = body to finalUrl
        capturedAt[url] = now
        while (captured.size > 30) captured.remove(captured.keys.first())
        capturedAt.keys.retainAll(captured.keys)
    }

    // Quando la copia è stata presa (ms), per capire all'invio se il link dei pezzi può essere già scaduto (#65:
    // vidxgo, ~3 minuti). null senza copia.
    private val capturedAt = HashMap<String, Long>()
    fun capturedAge(url: String, now: Long = System.currentTimeMillis()): Long? =
        synchronized(captured) { capturedAt[url] }?.let { now - it }

    // Playlist che il sito ha rifiutato all'app (capturePlaylist) e che il WebView ha poi scaricato da sé: indirizzo →
    // motivo. Senza copia il telefono non la rilegge per Kodi (StreamingCommunity con vidxgo, 2026-12-26: 403 all'app,
    // il player parte solo così), e lo si dice invece di mandare in silenzio un link che Kodi non aprirà
    private val refusedPlaylists = LinkedHashMap<String, String>()

    fun refused(url: String, reason: String) = synchronized(refusedPlaylists) {
        refusedPlaylists.remove(url)
        refusedPlaylists[url] = reason
        while (refusedPlaylists.size > 30) refusedPlaylists.remove(refusedPlaylists.keys.first())
    }

    // Kodi accetta gli header HTTP accodati all'URL: url|Header=valore&Header2=valore.
    // Da un thread di background: per le playlist HLS si legge la master e si manda una sola qualità (bestVariant).
    // viaPhone: playlist e chiave le passa il telefono (Relay), per i video che Kodi apre subito, e con loro i
    // sottotitoli della master e quelli caricati dalla pagina (subtitles); onSubtitles riceve le tracce passate a Kodi.
    // onUnreadable: il telefono non è riuscito a leggere la playlist (con il motivo); il link va a Kodi com'è.
    fun kodiFile(
        url: String, headers: List<Pair<String, String>>, viaPhone: Boolean,
        subtitles: List<SiteSubtitle> = emptyList(), onUnreadable: (String) -> Unit = {},
        onSegments: (() -> String) -> Unit = {}, onLater: ((String) -> Unit)? = null,
        onSubtitles: (List<SubtitleTrack>) -> Unit = {},
    ): String {
        val suffix = kodiHeaders(headers)
        if (url.substringBefore('?').lowercase().endsWith(".mp4")) return "$url|$suffix"
        val master = try {
            download(url, headers)
        } catch (e: Exception) {
            // Il primo rifiuto (quello al posto del WebView) dice di più: il secondo è solo la conseguenza
            onUnreadable(synchronized(refusedPlaylists) { refusedPlaylists[url] } ?: e.message ?: e.javaClass.simpleName)
            null
        }
        val text = master?.let { String(it.first) }
        val quality = text?.let { bestVariant(it, master.second) } ?: url
        if (!viaPhone) return "$quality|$suffix"
        // Audio a parte: master piccola dal telefono, con la qualità migliore e una traccia audio
        text?.let { audioVariant(it, master.second) }?.let { variant ->
            val parts = listOf("Video" to variant.video, "Audio" to variant.audio) // non tradurre
            onSegments { parts.joinToString("\n\n") { (label, playlist) -> segmentReport(label, playlist, headers) } }
            withAudio(variant, headers)?.let { onLater?.let { later -> probeLater(variant.video, headers, later) }; return "$it|$suffix" }
        }
        val stream = relayed(quality, headers)?.let { (playlist, seconds) ->
            val tracks = pickSubtitles(
                (text?.let { masterSubtitles(it, master.second) }.orEmpty().mapNotNull { renditionTrack(it, headers) }) +
                    subtitles.mapNotNull { siteTrack(it) }
            )
            if (tracks.isEmpty()) playlist else withSubtitles(playlist, seconds, bandwidthOf(text, master?.second, quality), tracks)?.also { onSubtitles(tracks) } ?: playlist
        } ?: quality
        if (stream != quality) onLater?.let { probeLater(quality, headers, it) }
        return "$stream|$suffix"
    }

    // La copia di una playlist presa per il WebView (corpo e indirizzo finale), null se non c'è
    fun copy(url: String): Pair<ByteArray, String>? = synchronized(captured) { captured[url] }

    // L'indirizzo dell'ultima playlist presa dopo `since` (ms) che soddisfa accept, null se nessuna. Per il rinnovo del
    // link dal WebView dell'app ricaricato (#65)
    fun newestSince(since: Long, accept: (String, ByteArray) -> Boolean): String? = synchronized(captured) {
        captured.keys.reversed().firstOrNull { url -> (capturedAt[url] ?: 0) > since && accept(url, captured.getValue(url).first) }
    }

    // Link che scade dopo pochi minuti (#65, LiveLink): playlist dal telefono con i pezzi che passano dal Relay, che
    // rimanda Kodi all'ultima playlist. Il LiveLink (da rinnovare con keepAlive) e il file da dare a Kodi; null se non va
    fun liveLink(url: String, headers: List<Pair<String, String>>): Pair<LiveLink, String>? = try {
        val ip = localIp()
        if (ip == null) null else {
            val master = download(url, headers)
            val link = LiveLink(relay, "http://$ip:${relay.port()}", { download(it, headers) })
            link.start(master.first, master.second)?.let { link to "$it|${kodiHeaders(headers)}" }
        }
    } catch (e: Exception) {
        null
    }

    // Nomi dei file sul Relay: diversi a ogni avvio dell'app (un vecchio elemento nella coda di Kodi non riceve il
    // video di un altro) e a ogni chiamata. Con l'ora sola, video e audio letti dalla copia nello stesso millisecondo
    // finivano sullo stesso v<id>.m3u8 (2.7.3) e Kodi riceveva l'audio al posto del video.
    private val ids = AtomicLong(System.currentTimeMillis())
    private fun nextId() = ids.incrementAndGet()

    // Video e audio passati dal telefono come in relayed, più la master ridotta. null se una delle due non si legge
    private fun withAudio(variant: AudioVariant, headers: List<Pair<String, String>>): String? = try {
        val video = relayed(variant.video, headers)?.first
        val audio = video?.let { relayed(variant.audio, headers)?.first }
        val ip = localIp()
        if (video == null || audio == null || ip == null) null else {
            val path = "a${nextId()}.m3u8"
            relay.put(path, variant.master(video, audio).toByteArray(), "application/vnd.apple.mpegurl")
            "http://$ip:${relay.port()}/$path"
        }
    } catch (e: Exception) {
        null
    }

    // Una traccia della master: la sua playlist e tutti i pezzi, uniti in un file. null se non si legge
    private fun renditionTrack(rendition: SubtitleRendition, headers: List<Pair<String, String>>): SubtitleTrack? = try {
        val (body, finalUrl) = download(rendition.url, headers)
        val parts = subtitleParts(String(body), finalUrl).takeIf { it.size in 1..MAX_SUBTITLE_PARTS }
        parts?.let { list ->
            val name = if (rendition.forced) listOf(rendition.name.ifBlank { languageName(rendition.language).orEmpty() }, "Forced").filter { it.isNotBlank() }.joinToString(" · ") else rendition.name
            SubtitleTrack(rendition.language, name, mergeVtt(list.map { String(fetch(it, headers, 2_000_000), Charsets.UTF_8) }), fromSite = false)
        }
    } catch (e: Exception) {
        null
    }

    private fun siteTrack(subtitle: SiteSubtitle): SubtitleTrack? = try {
        SubtitleTrack(subtitle.language, "", toVtt(String(fetch(subtitle.url, subtitle.headers, 2_000_000), Charsets.UTF_8)), fromSite = true)
    } catch (e: Exception) {
        null
    }

    // La master con la qualità passata dal telefono e i sottotitoli, servita anche lei dal telefono
    private fun withSubtitles(playlist: String, seconds: Double, bandwidth: Long, tracks: List<SubtitleTrack>): String? = try {
        val ip = localIp() ?: throw IOException(tr("niente Wi-Fi", "no Wi-Fi"))
        val base = "http://$ip:${relay.port()}"
        val id = nextId()
        val entries = tracks.mapIndexed { i, track ->
            relay.put("s$id-$i.vtt", track.vtt.toByteArray(), "text/vtt; charset=utf-8")
            relay.put("s$id-$i.m3u8", subtitlePlaylist("$base/s$id-$i.vtt", seconds).toByteArray(), "application/vnd.apple.mpegurl")
            Triple(track.language, subtitleName(track.language, track.name, track.fromSite, i + 1), "$base/s$id-$i.m3u8")
        }
        relay.put("m$id.m3u8", subtitleMaster(playlist, bandwidth, entries).toByteArray(), "application/vnd.apple.mpegurl")
        "$base/m$id.m3u8"
    } catch (e: Exception) {
        null
    }

    // Durata e un pezzo della qualità più leggera, per riconoscere il video giusto nell'elenco. Da un thread di
    // background. Le playlist lette restano in copia: l'invio non rifà la richiesta (token monouso di vidxgo).
    fun preview(url: String, headers: List<Pair<String, String>>, limit: Int = 8_000_000, fraction: Double? = null): Preview {
        var (body, mediaUrl) = playlist(url, headers)
        val subtitles = masterSubtitles(String(body), mediaUrl).map { it.language }
        lowestVariant(String(body), mediaUrl)?.let { variant -> playlist(variant, headers).let { body = it.first; mediaUrl = it.second } }
        val media = String(body)
        val seconds = playlistSeconds(media)
        var error: String? = null
        val sample = try {
            val segment = segmentAt(media, mediaUrl, previewPoint(seconds ?: 0.0, fraction))
            if (segment == null) error = tr("nessun pezzo leggibile nella playlist (protetto?)", "no readable segment in the playlist (protected?)")
            segment?.let { sample(it, headers, limit) }
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
            null
        }
        return Preview(seconds?.toLong(), sample, error, subtitles)
    }

    private fun playlist(url: String, headers: List<Pair<String, String>>) =
        download(url, headers).also { (body, finalUrl) -> capture(url, body, finalUrl) }

    private fun sample(segment: Segment, headers: List<Pair<String, String>>, limit: Int): ByteArray {
        var data = fetch(segment.url, headers, limit)
        if (segment.key != null && segment.iv != null) {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fetch(segment.key, headers, 64), "AES"), IvParameterSpec(segment.iv))
            data = cipher.doFinal(data)
        }
        return segment.init?.let { fetch(it, headers, limit) + data } ?: data
    }

    // Il primo pezzo di una playlist descritto con segmentNote, o l'errore che il telefono riceve chiedendolo
    private fun segmentReport(label: String, playlist: String, headers: List<Pair<String, String>>): String = try {
        val (body, finalUrl) = download(playlist, headers)
        val media = String(body)
        val method = Regex("#EXT-X-KEY:.*METHOD=([A-Z0-9-]+)").find(media)?.groupValues?.get(1)?.takeIf { it != "NONE" }
        val segment = segmentAt(media, finalUrl, 0.0)
        val first = segment?.url ?: media.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }?.let { java.net.URI(finalUrl).resolve(it).toString() }
            ?: throw IOException(tr("nessun pezzo nella playlist", "no segments in the playlist"))
        val conn = URL(first).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        val data = conn.inputStream.use { it.readNBytes(4_000_000) }
        val decrypted = if (segment?.key != null && segment.iv != null) try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(fetch(segment.key, headers, 64), "AES"), IvParameterSpec(segment.iv))
            cipher.doFinal(data)
        } catch (e: Exception) {
            null
        } else null
        val probes = segmentRequestVariants(headers).joinToString("\n") { (name, variant) -> probeLine(name, first, variant) }
        val cookie = if (headers.any { it.first.equals("Cookie", true) }) tr("Cookie per il CDN: sì", "Cookies for the CDN: yes") else tr("Cookie per il CDN: no", "Cookies for the CDN: no")
        segmentNote(label, URL(first).host, method, conn.contentType, data, decrypted) + "\n" + cookie + "\n" + probes
    } catch (e: Exception) {
        "$label: ${e.message ?: e.javaClass.simpleName}"
    }

    // Diagnosi: con alcuni player Kodi riceve pezzi buoni per circa 3 minuti dall'invio, poi qualcosa che non è video
    // (il film salta in avanti e si chiude, 2.7.7-prova). Il telefono chiede al minuto 1, 3, 5 e 8 il pezzo che Kodi
    // starebbe scaricando, con le intestazioni di Kodi: se anche lui riceve altro il link scade, se no conta come chiede Kodi.
    internal fun probeLater(
        playlist: String, headers: List<Pair<String, String>>, report: (String) -> Unit,
        minutesList: List<Int> = LATER_PROBE_MINUTES, minute: Long = 60_000L,
    ) {
        val start = System.currentTimeMillis()
        thread(isDaemon = true) {
            try {
                val (body, finalUrl) = download(playlist, headers)
                val media = String(body)
                for (minutes in minutesList) {
                    Thread.sleep(maxOf(0L, start + minutes * minute - System.currentTimeMillis()))
                    val at = minutes * 60.0 + 30
                    val url = segmentAt(media, finalUrl, at)?.url ?: continue
                    val name = tr("dopo $minutes min, pezzo al secondo ${at.toInt()}", "after $minutes min, segment at second ${at.toInt()}")
                    report(listOf(probeLine(name, url, headers), probeLine(name + " " + tr("come ffmpeg", "like ffmpeg"), url, headers + listOf("Range" to "bytes=0-", "Icy-MetaData" to "1"))).joinToString("\n"))
                }
            } catch (e: Exception) {
                report(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    // Lo stesso pezzo chiesto in un altro modo (vedi segmentRequestVariants): stato, tipo e se è MPEG-TS, primi 64 KB
    private fun probeLine(name: String, url: String, headers: List<Pair<String, String>>): String = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        headers.forEach { (header, value) -> conn.setRequestProperty(header, value) }
        val code = conn.responseCode
        val data = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readNBytes(65_536) } ?: ByteArray(0)
        conn.disconnect()
        probeNote(name, code, conn.contentType, data)
    } catch (e: Exception) {
        "$name: ${e.message ?: e.javaClass.simpleName}"
    }

    // Come download ma senza copie e con un limite: un pezzo troppo grosso non vale l'attesa
    private fun fetch(url: String, headers: List<Pair<String, String>>, limit: Int): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
        val body = conn.inputStream.use { it.readNBytes(limit + 1) }
        if (body.size > limit) throw IOException(tr("$url: più di $limit byte", "$url: more than $limit bytes"))
        return body
    }

    // Corpo e indirizzo finale (dopo i redirect), letti con gli stessi header che userà Kodi; le playlist già
    // scaricate per il WebView (capturePlaylist) si prendono dalla copia
    private fun download(url: String, headers: List<Pair<String, String>>): Pair<ByteArray, String> {
        synchronized(captured) { captured[url] }?.let { return it }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5000
        conn.readTimeout = 5000
        headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        val body = conn.inputStream.use { it.readBytes() }
        return body to conn.url.toString()
    }

    // La playlist della qualità scelta e le sue chiavi, scaricate dal telefono e servite a Kodi in rete locale:
    // la Fire TV ci mette 10-20 s per ognuna e Kodi rinuncia dopo 30. I pezzi Kodi li prende dal sito.
    // null (si manda il link diretto) se non si riesce: niente IP sul Wi-Fi, playlist non HLS, errori di rete.
    // Con l'indirizzo locale la durata della playlist, per quella dei sottotitoli.
    private fun relayed(url: String, headers: List<Pair<String, String>>): Pair<String, Double>? = try {
        val ip = localIp()
        if (ip == null) null else {
            val base = "http://$ip:${relay.port()}"
            // Diverso a ogni avvio dell'app: un vecchio elemento nella coda di Kodi non riceve il video di un altro
            val id = nextId()
            val keys = HashMap<String, String>()
            val (body, finalUrl) = download(url, headers)
            val media = String(body)
            relayPlaylist(media, finalUrl) { key ->
                keys.getOrPut(key) {
                    val path = "k$id-${keys.size}"
                    relay.put(path, download(key, headers).first, "application/octet-stream")
                    "$base/$path"
                }
            }?.let { playlist ->
                relay.put("v$id.m3u8", playlist.toByteArray(), "application/vnd.apple.mpegurl")
                "$base/v$id.m3u8" to (playlistSeconds(media) ?: 0.0)
            }
        }
    } catch (e: Exception) {
        null
    }
}
