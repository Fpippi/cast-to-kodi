package it.franc.casttokodi

import org.json.JSONObject

// Avviso "il sito è cambiato" (#174). Gli script che l'app esegue nelle pagine (EPISODE_INFO_JS, NEXT_EPISODES_JS,
// SATURN_STREAM_JS, MASTER_PLAYLIST_JS) dipendono dalla struttura dei siti: quando uno non trova quello che cerca
// l'app lo dice chiaramente invece di un errore generico, e nel diario degli errori (#173) scrive cosa c'era nella
// pagina (PAGE_PROBE_JS), così la correzione si fa senza tentativi a vuoto. Niente android.*: lo prova SiteCheckTest.

// Eseguito nella pagina dopo che uno script non ha trovato quello che cercava: cosa c'è, senza leggere testi o dati
// dell'utente. Per gli indirizzi (iframe) solo dominio e percorso, mai la query con i token.
const val PAGE_PROBE_JS = """(function () {
  function count(s) { try { return document.querySelectorAll(s).length; } catch (e) { return -1; } }
  function keys(v) { try { var o = JSON.parse(v || 'null'); return o && typeof o == 'object' ? Object.keys(o).slice(0, 30) : []; } catch (e) { return ['?']; } }
  function size(v) { try { var o = JSON.parse(v || 'null'); return Array.isArray(o) ? o.length : -1; } catch (e) { return -1; } }
  // Gli elementi fatti dal sito (nome con il trattino, come <video-player>) con i nomi dei loro attributi, senza valori
  function custom(doc) {
    var seen = {};
    Array.prototype.forEach.call(doc.querySelectorAll('*'), function (e) {
      var name = e.tagName.toLowerCase();
      if (name.indexOf('-') < 0 || seen[name] || Object.keys(seen).length >= 15) return;
      seen[name] = name + '(' + Array.prototype.map.call(e.attributes, function (a) { return a.name; }).slice(0, 12).join(' ') + ')';
    });
    return Object.keys(seen).map(function (k) { return seen[k]; });
  }
  // La pagina riletta come fanno gli script (XHR con gli stessi cookie): il player può esserci lì e non in quella
  // aperta, dove il sito lo sostituisce con quello che disegna
  function fetched() {
    try {
      var x = new XMLHttpRequest();
      x.open('GET', location.href, false);
      x.send();
      var doc = new DOMParser().parseFromString(x.responseText || '', 'text/html');
      return { status: x.status, length: (x.responseText || '').length, custom: custom(doc), episodes: doc.querySelectorAll('[episodes]').length };
    } catch (e) { return { status: -1, length: 0, custom: [], episodes: 0 }; }
  }
  try {
    var p = document.querySelector('video-player');
    var t = document.title || '';
    var challenge = /just a moment|attention required|un momento|checking your browser/i.test(t) ||
      count('#challenge-form, #cf-challenge-running, .cf-browser-verification, script[src*="challenge-platform"]') > 0;
    var frames = Array.prototype.slice.call(document.querySelectorAll('iframe[src]'), 0, 5).map(function (f) {
      try { var u = new URL(f.getAttribute('src'), location.href); return u.host + u.pathname; } catch (e) { return '?'; }
    });
    return JSON.stringify({
      path: location.pathname,
      title: t.slice(0, 80),
      challenge: challenge,
      counts: {
        'video-player': count('video-player'),
        'iframe': count('iframe'),
        'video': count('video'),
        'a[href*="/watch?file="]': count('a[href*="/watch?file="]')
      },
      attributes: p ? Array.prototype.map.call(p.attributes, function (a) { return a.name; }) : [],
      anime: p ? keys(p.getAttribute('anime')) : [],
      episodes: p ? size(p.getAttribute('episodes')) : -1,
      frames: frames,
      master: typeof window.masterPlaylist,
      length: document.documentElement.outerHTML.length,
      custom: custom(document),
      fetched: /^\/anime\//.test(location.pathname) ? fetched() : null
    });
  } catch (e) {
    return JSON.stringify({ error: String(e) });
  }
})()"""

// Quello che PAGE_PROBE_JS ha visto nella pagina
data class PageProbe(
    val path: String,
    val title: String,
    val challenge: Boolean,
    val counts: Map<String, Int>,
    val attributes: List<String>,
    val anime: List<String>,
    val episodes: Int,
    val frames: List<String>,
    val master: String,
    val length: Int,
    // Elementi del sito (nome con il trattino) con i loro attributi, nella pagina aperta e in quella riletta
    val custom: List<String> = emptyList(),
    val fetched: FetchedPage? = null,
)

// La pagina riletta da PAGE_PROBE_JS: stato HTTP, lunghezza, elementi del sito, quanti hanno l'attributo episodes
data class FetchedPage(val status: Int, val length: Int, val custom: List<String>, val episodes: Int)

// Il risultato di PAGE_PROBE_JS così come lo dà evaluateJavascript (già tolto dalla stringa JSON). null se non si legge
fun parseProbe(json: String?): PageProbe? {
    if (json == null) return null
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
    if (o.has("error")) return null
    fun list(name: String, from: JSONObject = o) = from.optJSONArray(name)?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty()
    val fetched = o.optJSONObject("fetched")?.let { FetchedPage(it.optInt("status", -1), it.optInt("length"), list("custom", it), it.optInt("episodes")) }
    val counts = o.optJSONObject("counts")?.let { c -> c.keys().asSequence().associateWith { key -> c.optInt(key) } }.orEmpty()
    return PageProbe(
        o.optString("path"), o.optString("title"), o.optBoolean("challenge"), counts.toSortedMap(),
        list("attributes"), list("anime"), o.optInt("episodes", -1), list("frames"), o.optString("master"), o.optInt("length"),
        list("custom"), fetched,
    )
}

// Errori degli script che non dicono "il sito è cambiato": la pagina non si è caricata (http), l'episodio non c'è
// ancora (missing), la verifica di Cloudflare (challenge), il player che non ha chiesto il video in tempo (frame)
private val NOT_STRUCTURE = setOf("http", "missing", "challenge", "frame", "timeout")

// true se l'errore di uno script vuol dire che la pagina non ha più la struttura che l'app conosce. Una pagina di
// controllo (Cloudflare) non ha il player ma non è un sito cambiato: lì si aspetta o la si apre
fun isSiteChange(error: String?, probe: PageProbe?): Boolean =
    !error.isNullOrBlank() && error !in NOT_STRUCTURE && probe?.challenge != true

// Cosa manca nel risultato di EPISODE_INFO_JS: l'errore dello script, o il campo che il sito non dà più.
// null se c'è tutto quello che serve a Continua a guardare (il numero) e a Riprendi su Kodi (il player)
fun episodeInfoProblem(info: JSONObject?): String? = when {
    info == null -> "script"
    info.has("error") -> info.optString("error").ifBlank { "script" }
    info.optString("embed").isBlank() -> "embed"
    info.optString("number").isBlank() -> "episode"
    else -> null
}

// Il risultato di NEXT_EPISODES_JS: l'errore dello script, o "next" se manca l'elenco. Un elenco vuoto non è un
// problema (era l'ultimo episodio); il player mancante di un singolo episodio lo guarda chi li accoda, uno alla volta
fun nextEpisodesProblem(reply: JSONObject?): String? = when {
    reply == null -> "script"
    reply.has("error") -> reply.optString("error").ifBlank { "script" }
    reply.optJSONArray("next") == null -> "next"
    else -> null
}

// Cosa vuol dire ogni errore degli script, per il diario
fun siteErrorLabel(error: String): String = when (error) {
    "player" -> tr("nella pagina non c'è il player (<video-player>)", "the page has no player (<video-player>)")
    "episode" -> tr("l'episodio non è nell'elenco del player", "the episode isn't in the player's list")
    "embed" -> tr("il player non dice dove si trova il video (embed_url)", "the player doesn't say where the video is (embed_url)")
    "next" -> tr("risposta senza l'elenco degli episodi", "reply without the episode list")
    "watch" -> tr("nessun link al player né riquadro del player", "no link to the player and no player frame")
    "stream" -> tr("il player non contiene il link del video", "the player has no video link")
    "master" -> tr("il player non ha window.masterPlaylist", "the player has no window.masterPlaylist")
    "script" -> tr("lo script non ha dato una risposta leggibile", "the script gave no readable answer")
    "frame" -> tr("il player nel riquadro non ha chiesto il video in tempo", "the player in the frame didn't ask for the video in time")
    "http" -> tr("la pagina non si è caricata", "the page didn't load")
    "timeout" -> tr("nessuna risposta in tempo", "no answer in time")
    else -> error
}

// Le righe del diario con quello che la pagina conteneva
fun probeSummary(probe: PageProbe?): String {
    if (probe == null) return tr("Pagina non letta.", "Page not read.")
    return listOfNotNull(
        tr("Pagina: ", "Page: ") + probe.path + (if (probe.title.isNotBlank()) " · \"${probe.title}\"" else ""),
        tr("Elementi: ", "Elements: ") + probe.counts.entries.joinToString(", ") { "${it.key} ${it.value}" },
        probe.attributes.takeIf { it.isNotEmpty() }?.let { tr("Attributi del player: ", "Player attributes: ") + it.joinToString(", ") },
        probe.anime.takeIf { it.isNotEmpty() }?.let { tr("Campi di anime: ", "Fields of anime: ") + it.joinToString(", ") },
        probe.episodes.takeIf { it >= 0 }?.let { tr("Episodi nel player: $it", "Episodes in the player: $it") },
        probe.frames.takeIf { it.isNotEmpty() }?.let { tr("Riquadri: ", "Frames: ") + it.joinToString(", ") },
        "window.masterPlaylist: ${probe.master}",
        tr("Lunghezza della pagina: ${probe.length}", "Page length: ${probe.length}"),
        probe.custom.takeIf { it.isNotEmpty() }?.let { tr("Elementi del sito: ", "Site elements: ") + it.joinToString(", ") },
        probe.fetched?.let { f ->
            tr("Pagina riletta: HTTP ${f.status}, ${f.length} caratteri, ${f.episodes} con episodes", "Page read again: HTTP ${f.status}, ${f.length} characters, ${f.episodes} with episodes") +
                (if (f.custom.isNotEmpty()) tr(", elementi del sito: ", ", site elements: ") + f.custom.joinToString(", ") else "")
        },
    ).joinToString("\n")
}

// Titolo e testo dell'avviso, e la voce del diario. site è il dominio (es. "sito.example"), feature la funzione che
// non va più (es. "Riprendi su Kodi")
fun siteChangedTitle(site: String): String = tr("$site è cambiato", "$site has changed")

fun siteChangedMessage(feature: String): String = tr(
    "Il sito ha cambiato le sue pagine e l'app non trova più quello che le serve: $feature non funziona finché l'app non viene aggiornata.\n\nIntanto avvia il player e usa Manda a Kodi o + Coda. Con Segnala mandi il diario degli errori, che ha già quello che serve per sistemarlo.",
    "The site changed its pages and the app can't find what it needs any more: $feature won't work until the app is updated.\n\nMeanwhile start the player and use Send to Kodi or + Queue. Report sends the error log, which already has what's needed to fix it."
)

fun siteChangedDetail(feature: String, page: String, error: String, probe: PageProbe?): String = listOf(
    tr("Funzione: ", "Feature: ") + feature,
    tr("Indirizzo: ", "Address: ") + page,
    tr("Errore: ", "Error: ") + "$error (${siteErrorLabel(error)})",
    probeSummary(probe),
).joinToString("\n")
