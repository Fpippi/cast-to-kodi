package it.franc.casttokodi

import it.franc.casttokodi.sites.animeSaturnNext
import it.franc.casttokodi.sites.animeUnitySeries
import it.franc.casttokodi.sites.isAnimeSaturnEpisode
import org.json.JSONArray
import org.json.JSONObject

// Notifica quando esce un episodio nuovo (#175): una volta al giorno, solo col Wi-Fi, per le serie di Continua a
// guardare l'app chiede al sito se è uscito l'episodio dopo quello a cui si è arrivati. Il controllo lo fa
// NewEpisodeJob (JobScheduler, senza WebView: una richiesta HTTP per serie); qui cosa controllare e cosa dire.
// Niente android.*: lo prova NewEpisodesTest.
//
// Si avvisa solo per un episodio che a un controllo precedente non c'era ancora: waiting[serie] = il numero
// dell'episodio dopo, cercato e non trovato. Quando poi c'è si avvisa una volta e lo si toglie. Così un episodio già
// uscito da tempo (si è indietro con la serie) non diventa mai una "novità".

// Acceso di default: la prima volta Android chiede il permesso delle notifiche
const val NEW_EPISODES_DEFAULT = true

// Un giorno; JobScheduler sceglie l'ora dentro le ultime 6 ore del giorno (flex)
const val NEW_EPISODES_EVERY = 24L * 3600 * 1000
const val NEW_EPISODES_FLEX = 6L * 3600 * 1000

// Dove l'app sa dire se l'episodio dopo è uscito senza aprire la pagina
enum class EpisodeSource {
    // Pagina della serie (/anime/<id-slug>): l'elenco degli episodi è nell'attributo episodes di <video-player>
    VIXCLOUD_LIST,
    // Pagina /<serie>-ep-<N+1>/: c'è (200) o no (404)
    EPISODE_PAGE,
}

fun episodeSource(host: String?, path: String?): EpisodeSource? = when {
    animeUnitySeries(host, path) != null -> EpisodeSource.VIXCLOUD_LIST
    isAnimeSaturnEpisode(host, path) -> EpisodeSource.EPISODE_PAGE
    else -> null
}

// La scelta della serie o, se non ne ha una, quella delle Impostazioni
fun newEpisodesOn(show: Show, general: Boolean): Boolean = show.newEpisodes ?: general

fun withNewEpisodes(shows: List<Show>, key: String, on: Boolean?): List<Show> = shows.map { if (it.key == key) it.copy(newEpisodes = on) else it }

// Una serie da controllare: url è la pagina da chiedere al sito, after il numero dell'episodio in corso.
// next: per EPISODE_PAGE l'episodio cercato (il suo indirizzo è url)
class EpisodeCheck(val key: String, val title: String, val after: Int, val url: String, val source: EpisodeSource, val next: Episode?)

// Le serie da controllare adesso. hosts: l'ultimo dominio visto di ogni sito (i siti cambiano dominio)
fun episodeChecks(shows: List<Show>, hosts: Map<String, String>, general: Boolean): List<EpisodeCheck> =
    shows.mapNotNull { show ->
        if (!newEpisodesOn(show, general) || show.finished) return@mapNotNull null
        val current = show.current
        val number = current.number ?: return@mapNotNull null
        if (current.season != null) return@mapNotNull null
        val host = hosts[show.site] ?: show.host
        when (episodeSource(host, current.path)) {
            EpisodeSource.VIXCLOUD_LIST -> animeUnitySeries(host, current.path.substringBefore('?'))?.let {
                EpisodeCheck(show.key, show.title, number, "https://$host$it", EpisodeSource.VIXCLOUD_LIST, null)
            }
            EpisodeSource.EPISODE_PAGE -> animeSaturnNext(current.path)?.takeIf { it.first == number + 1 }?.let { (next, path) ->
                EpisodeCheck(show.key, show.title, number, "https://$host$path", EpisodeSource.EPISODE_PAGE, Episode(null, next, path))
            }
            null -> null
        }
    }

// Cosa ha risposto il sito: found = l'episodio dopo, se è uscito; unknown = non si sa (sito che non risponde,
// Cloudflare, pagina cambiata): allora non si cambia niente e si riprova domani
class CheckAnswer(val found: Episode?, val unknown: Boolean = false, val problem: String? = null)

// AnimeUnity: lo stato HTTP e la pagina della serie. L'episodio dopo è quello con numero after + 1 nell'elenco
fun vixCloudListAnswer(check: EpisodeCheck, status: Int, html: String?): CheckAnswer {
    if (status != 200 || html == null) return CheckAnswer(null, unknown = true)
    val episodes = playerEpisodes(html) ?: return CheckAnswer(null, unknown = true, problem = "player")
    // Le serie lunghe hanno nella pagina solo una parte dell'elenco: se non arriva fino all'episodio in corso non si sa
    if (episodes.none { it.first >= check.after }) return CheckAnswer(null, unknown = true)
    val series = check.url.substringAfter("://").substringAfter('/').let { "/$it" }.trimEnd('/')
    val next = episodes.firstOrNull { it.first == check.after + 1 } ?: return CheckAnswer(null)
    return CheckAnswer(Episode(null, next.first, "$series/${next.second}"))
}

// AnimeSaturn: la pagina dell'episodio dopo c'è (200) o no (404)
fun episodePageAnswer(check: EpisodeCheck, status: Int): CheckAnswer = when (status) {
    200 -> CheckAnswer(check.next)
    404 -> CheckAnswer(null)
    else -> CheckAnswer(null, unknown = true)
}

// Dopo la risposta: cosa resta in attesa per la serie (null = niente) e se avvisare
fun afterCheck(waiting: Int?, check: EpisodeCheck, answer: CheckAnswer): Pair<Int?, Boolean> = when {
    answer.unknown -> waiting to false
    answer.found == null -> (check.after + 1) to false
    else -> null to (waiting == check.after + 1)
}

// Gli episodi dell'elemento <video-player episodes="[…]"> di una pagina (l'attributo è JSON con l'HTML escapato):
// numero e id, solo i numeri interi. null se la pagina non ha il player. Se <video-player> non c'è (2026-12-26, diario
// di Pippo) va bene un altro elemento con l'attributo episodes, come negli script della pagina (EPISODE_INFO_JS)
fun playerEpisodes(html: String): List<Pair<Int, String>>? {
    val tag = (Regex("<video-player\\b[^>]*>", RegexOption.IGNORE_CASE).find(html)
        ?: Regex("<[a-z][a-z0-9-]*\\b[^>]*\\sepisodes\\s*=[^>]*>", RegexOption.IGNORE_CASE).find(html))?.value ?: return null
    val value = Regex("\\sepisodes\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(tag)
        ?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } } ?: return null
    val array = runCatching { JSONArray(htmlUnescape(value)) }.getOrNull() ?: return null
    return List(array.length()) { array.optJSONObject(it) }.mapNotNull { e: JSONObject? ->
        val number = e?.opt("number")?.toString()?.trim()?.toIntOrNull() ?: return@mapNotNull null
        val id = e.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
        number to id
    }
}

fun htmlUnescape(text: String): String = Regex("&(#x[0-9a-fA-F]+|#\\d+|quot|amp|lt|gt|apos);").replace(text) { m ->
    when (val name = m.groupValues[1]) {
        "quot" -> "\""
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "apos" -> "'"
        else -> (if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull())
            ?.let { String(Character.toChars(it)) } ?: m.value
    }
}

// L'episodio atteso per serie (prefs["episodeWaits"])
fun waitsFromJson(text: String?): Map<String, Int> = runCatching {
    val json = JSONObject(text ?: "{}")
    json.keys().asSequence().associateWith { json.getInt(it) }
}.getOrDefault(emptyMap())

// Solo le serie che ci sono ancora
fun waitsToJson(waits: Map<String, Int>, shows: List<Show>): String =
    JSONObject(waits.filterKeys { key -> shows.any { it.key == key } }).toString()

// I testi della notifica: titolo e riga sotto
fun newEpisodeTitle(number: Int): String = tr("È uscito l'episodio $number", "Episode $number is out")

fun newEpisodesLabel(on: Boolean, allowed: Boolean): String = when {
    !on -> tr("Spento", "Off")
    !allowed -> tr("Acceso, ma Android blocca le notifiche: tocca per permetterle", "On, but Android blocks notifications: tap to allow them")
    else -> tr("Una volta al giorno col Wi-Fi, per le serie che l'app sa controllare", "Once a day on Wi-Fi, for the series the app can check")
}
