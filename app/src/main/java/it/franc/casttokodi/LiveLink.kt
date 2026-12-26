package it.franc.casttokodi

import java.net.URI
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

// #65 (player vidxgo, 2026-12-26): gli indirizzi dei pezzi del video valgono ~3 minuti dal momento in cui il player
// riceve la playlist, poi il CDN risponde 403 e Kodi si ferma. Ricaricando la pagina si ha una playlist nuova, con gli
// stessi pezzi sotto un altro indirizzo. Qui il telefono dà a Kodi una playlist i cui pezzi puntano al Relay
// (l<id>/v/<n>.ts) e il Relay rimanda (302) all'indirizzo del pezzo n nella playlist più recente; ogni `every` ms
// fetchMaster ne prende una nuova. Kodi scarica i pezzi dal sito come prima: dal telefono passano solo i rimandi, ma il
// telefono deve restare acceso e sul Wi-Fi per tutto il film. Niente android.*: lo prova LiveLinkTest.
class LiveLink(
    private val relay: Relay,
    private val base: String,
    private val download: (String) -> Pair<ByteArray, String>,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val id = ids.incrementAndGet()
    val started = clock()
    @Volatile private var tracks: Map<String, List<String>> = emptyMap()
    @Volatile var refreshes = 0
        private set
    @Volatile var lastRefresh = started
        private set
    @Volatile var lastError: String? = null
        private set
    @Volatile var asked = 0
        private set
    @Volatile var lastAsked = 0L
        private set
    @Volatile private var stopped = false

    // L'indirizzo da dare a Kodi (senza header), null se la master non si capisce o le playlist non si leggono
    fun start(master: ByteArray, masterUrl: String): String? {
        val found = read(String(master), masterUrl) ?: return null
        tracks = found.mapValues { (_, media) -> segmentUrls(media.first, media.second) }
        relay.redirect("l$id") { path -> resolve(path) }
        val playlists = found.mapValues { (track, media) ->
            val path = "l$id-$track.m3u8"
            relay.put(path, livePlaylist(media.first, media.second) { n -> "$base/l$id/$track/$n.ts" }.toByteArray(), HLS)
            "$base/$path"
        }
        val variant = audioVariant(String(master), masterUrl)
        if (variant == null) return playlists["v"]
        relay.put("l$id.m3u8", variant.master(playlists.getValue("v"), playlists.getValue("a")).toByteArray(), HLS)
        return "$base/l$id.m3u8"
    }

    // Una playlist nuova: stessa qualità e stessa traccia audio, scelte come all'avvio. false (e lastError) se non va
    fun refresh(master: ByteArray, masterUrl: String): Boolean {
        val found = try { read(String(master), masterUrl) } catch (e: Exception) { null }
        val fresh = found?.mapValues { (_, media) -> segmentUrls(media.first, media.second) }
        val problem = when {
            fresh == null -> tr("la playlist nuova non si legge", "the new playlist can't be read")
            fresh.keys != tracks.keys || fresh.any { (track, urls) -> urls.size != tracks[track]?.size } ->
                tr("la playlist nuova ha altri pezzi", "the new playlist has other segments")
            else -> null
        }
        if (problem != null) { lastError = problem; return false }
        tracks = fresh!!
        refreshes++
        lastRefresh = clock()
        lastError = null
        return true
    }

    // "v/12.ts" → l'indirizzo del pezzo 12 nella playlist più recente
    fun resolve(path: String): String? {
        val track = path.substringBefore('/')
        val n = path.substringAfter('/').substringBefore('.').toIntOrNull() ?: return null
        val url = tracks[track]?.getOrNull(n) ?: return null
        asked++
        lastAsked = clock()
        return url
    }

    // Rinnova ogni `every` ms finché stop() o finché Kodi non chiede pezzi da `idle` ms; dopo un errore riprova
    // dopo `retry`. fetchMaster dà la master nuova (corpo e indirizzo), onUpdate a ogni giro (per la notifica).
    // Il primo giro dopo `first` ms, così l'esito si vede subito dopo l'invio
    fun keepAlive(
        every: Long, retry: Long, idle: Long, fetchMaster: () -> Pair<ByteArray, String>,
        onUpdate: () -> Unit = {}, onEnd: () -> Unit = {}, first: Long = every,
    ) = thread(isDaemon = true, name = "live-link") {
        var wait = first
        while (!stopped) {
            try { Thread.sleep(wait) } catch (e: InterruptedException) { break }
            if (stopped) break
            if (clock() - maxOf(lastAsked, started) > idle) break
            wait = try {
                val (body, url) = fetchMaster()
                if (refresh(body, url)) every else retry
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                retry
            }
            onUpdate()
        }
        stop()
        onEnd()
    }

    fun stop() {
        stopped = true
        relay.stopRedirect("l$id")
    }

    val running get() = !stopped

    // Le playlist dei pezzi della master: "v" (la qualità migliore) e, se l'audio è a parte, "a". Corpo e indirizzo finale
    private fun read(master: String, masterUrl: String): Map<String, Pair<String, String>>? {
        val media = { url: String -> download(url).let { (body, finalUrl) -> String(body) to finalUrl } }
        val variant = audioVariant(master, masterUrl)
        val found = when {
            variant != null -> mapOf("v" to media(variant.video), "a" to media(variant.audio))
            "#EXTINF" in master -> mapOf("v" to (master to masterUrl))
            else -> mapOf("v" to media(bestVariant(master, masterUrl) ?: return null))
        }
        return found.takeIf { it.values.all { (text, _) -> "#EXTINF" in text } }
    }

    companion object {
        private val ids = AtomicLong(System.currentTimeMillis())
        private const val HLS = "application/vnd.apple.mpegurl"
    }
}

// Ogni quanto il telefono prende una playlist nuova (il link ne dura ~3), dopo un errore, e dopo quanto si smette se
// Kodi non chiede più pezzi (film finito, fermato o in pausa da molto)
const val LIVE_LINK_EVERY = 90_000L
const val LIVE_LINK_RETRY = 20_000L
const val LIVE_LINK_IDLE = 10 * 60_000L
const val LIVE_LINK_FIRST = 5_000L

// La pagina del player da riaprire per una playlist nuova. Il Referer della playlist di solito è solo l'origine del
// player (https://v.vidxgo.co/: il browser per le richieste verso un altro dominio non manda il percorso), e lì non c'è
// nessun player (prova.7: "play: none"): si usa allora l'ultimo iframe aperto da quell'origine (frames: origine →
// indirizzo), se no la pagina del sito che lo conteneva.
fun playerPage(referer: String, frames: Map<String, String>, page: String): String {
    val uri = try { URI(referer) } catch (e: Exception) { return page }
    if (!uri.path.isNullOrEmpty() && uri.path != "/") return referer
    return originOf(referer)?.let { frames[it] } ?: page
}

// Gli indirizzi assoluti dei pezzi di una playlist, in ordine
fun segmentUrls(media: String, mediaUrl: String): List<String> {
    val base = URI(mediaUrl)
    return media.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.map { base.resolve(it).toString() }
}

// La playlist con al posto di ogni pezzo segment(n); chiavi e init restano indirizzi assoluti del sito
fun livePlaylist(media: String, mediaUrl: String, segment: (Int) -> String): String {
    val base = URI(mediaUrl)
    val uri = Regex("URI=\"([^\"]+)\"")
    var n = 0
    return media.lines().joinToString("\n") { raw ->
        val line = raw.trim()
        when {
            line.startsWith("#EXT-X-KEY:") || line.startsWith("#EXT-X-MAP:") -> uri.replace(line) { "URI=\"${base.resolve(it.groupValues[1])}\"" }
            line.isEmpty() || line.startsWith("#") -> line
            else -> segment(n++)
        }
    }
}

// Su quali video il telefono rinnova il link per tutto il film: per ora il player vidxgo (scelta di Pippo, 2026-12-26:
// ok al telefono acceso in standby solo dove serve). referer = pagina che ha chiesto la playlist.
fun needsLiveLink(videoUrl: String, referer: String?): Boolean =
    listOfNotNull(referer, videoUrl).any { url -> (try { URI(url).host } catch (e: Exception) { null }).orEmpty().let { "vidxgo" in it || it.endsWith("d2b.you") } }

// Nel WebView invisibile che riapre il player per un link nuovo: avvia il video (muto) o preme il tasto play, perché
// alcuni player chiedono la playlist solo allora. Dice cosa ha fatto: "video", "button" o "none".
const val PLAYER_START_JS = """(function () {
  var done = 'none';
  var button = document.querySelector('.jw-icon-display, .jw-display-icon-container, .vjs-big-play-button, .plyr__control--overlaid, [aria-label="Play"], .play-button, #play, button.play');
  if (button) { button.click(); done = 'button'; }
  var video = document.querySelector('video');
  if (video && video.paused) {
    video.muted = true;
    var started = video.play && video.play();
    if (started && started.catch) started.catch(function () {});
    done = 'video';
  }
  return done;
})()"""

// Le strade per avere una playlist nuova, nell'ordine in cui si provano (prova.8: l'iframe del player aperto da solo
// in un WebView staccato dalla finestra non costruiva il player, "play: none"):
// "iframe" = la pagina del player come pagina principale, Referer la pagina del sito;
// "cornice" = una pagina finta con l'origine del sito che contiene il player in un iframe, come sul sito;
// "pagina" = la pagina intera del film;
// "ricarica" = ricarica il WebView dell'app, se è ancora sulla pagina del film.
// Le prime tre in un WebView attaccato alla finestra (dietro al resto) e con una misura vera.
val LIVE_WAYS = listOf("iframe", "cornice", "pagina", "ricarica")

// La strada che ha funzionato l'ultima volta per prima, poi le altre
fun liveWays(last: String?): List<String> = listOfNotNull(last?.takeIf { it in LIVE_WAYS }) + LIVE_WAYS.filter { it != last }

// La pagina "cornice": il player in un iframe a tutta pagina, da caricare con l'indirizzo del sito come base
fun framePage(embed: String): String {
    val src = embed.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;")
    return "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width\"></head>" +
        "<body style=\"margin:0;background:#000\"><iframe src=\"$src\" style=\"border:0;width:100vw;height:100vh\" " +
        "allow=\"autoplay; fullscreen; encrypted-media\" allowfullscreen></iframe></body></html>"
}

// Indirizzo senza query né frammento, per il diario (i token stanno lì)
fun withoutQuery(url: String?): String = try {
    url?.let { URI(it) }?.let { "${it.host.orEmpty()}${it.path.orEmpty()}" }.orEmpty().ifEmpty { "-" }
} catch (e: Exception) { "-" }

// Parole utili trovate nell'HTML della pagina del player scaricata dal telefono, senza copiarne il testo: dicono se il
// link della playlist è già nella pagina o se la pagina controlla di stare dentro un iframe
fun embedWords(html: String): List<String> {
    val text = html.lowercase()
    return listOf("m3u8", "master", "playlist", "jwplayer", "video.js", "hls", "window.top", "self !== top", "parent",
        "ancestororigins", "document.referrer", "captcha", "cloudflare", "challenge", "token", "expires")
        .filter { it in text }
}

// Nel WebView che cerca la playlist nuova: com'è la pagina, per il diario (solo conteggi e titolo)
const val LIVE_PROBE_JS = """(function () {
  return JSON.stringify({
    state: document.readyState,
    title: (document.title || '').slice(0, 60),
    iframes: document.querySelectorAll('iframe').length,
    videos: document.querySelectorAll('video').length,
    scripts: document.scripts.length,
    text: document.body ? document.body.innerText.length : 0,
    top: window.top === window
  });
})()"""
