package it.franc.casttokodi

// Perché un sito rifiuta una richiesta dell'app che dal WebView passa (#65, 2026-12-26: il CDN del player vidxgo dà 403
// alla playlist chiesta dall'app, e anche a Kodi, ma non al browser). Due casi:
// - intestazioni: al sito manca qualcosa che il browser manda; si sistema, e Kodi può mandarla anche lui;
// - protezione anti-bot (tipo Cloudflare) che guarda la connessione: lì passa solo un browser vero.
// refusalDetail scrive nel diario degli errori quanto basta per distinguerli, senza dati personali: il diario può
// finire in una issue pubblica. Delle intestazioni si tengono i nomi, e il valore solo se è innocuo (niente cookie,
// token, User-Agent con il modello del telefono, indirizzi IP); del corpo solo la lunghezza e le parole che tradiscono
// una protezione, mai il testo (le pagine d'errore di Cloudflare mostrano l'IP).

// Intestazioni della richiesta di cui si può scrivere il valore
private val SAFE_REQUEST = setOf(
    "accept", "accept-language", "sec-fetch-site", "sec-fetch-mode", "sec-fetch-dest", "sec-ch-ua", "sec-ch-ua-mobile",
    "sec-ch-ua-platform", "x-requested-with",
)

// Intestazioni della risposta di cui si può scrivere il valore
private val SAFE_RESPONSE = setOf(
    "server", "content-type", "cf-mitigated", "cf-cache-status", "x-cache", "access-control-allow-origin", "vary",
    "www-authenticate", "x-frame-options", "cache-control",
)

// Parole che nel corpo di un rifiuto dicono chi ha rifiutato e perché
private val REFUSAL_WORDS = listOf(
    "cloudflare", "captcha", "challenge", "just a moment", "access denied", "forbidden", "token", "expired",
    "signature", "invalid", "referer", "origin", "ip", "geo", "country", "bot",
)

// Origin e Referer: solo schema e dominio, senza percorso né parametri
private fun originOnly(value: String) = originOf(value) ?: "…"

fun requestHeadersNote(headers: Map<String, String>): String = headers.entries
    .sortedBy { it.key.lowercase() }
    .joinToString(", ") { (name, value) ->
        when (val key = name.lowercase()) {
            in SAFE_REQUEST -> "$name: $value"
            "origin", "referer" -> "$name: ${originOnly(value)}"
            else -> if (key == "cookie") "$name: (${value.split(';').count { it.isNotBlank() }})" else name
        }
    }

fun responseHeadersNote(headers: Map<String?, List<String>>): String = headers.entries
    .filter { it.key != null }
    .sortedBy { it.key!!.lowercase() }
    .joinToString(", ") { (name, values) ->
        if (name!!.lowercase() in SAFE_RESPONSE) "$name: ${values.joinToString(" ")}" else name
    }

// Le parole di REFUSAL_WORDS che compaiono nel corpo, come parole intere
fun refusalWords(body: String): List<String> {
    val text = body.lowercase()
    return REFUSAL_WORDS.filter { Regex("""(?<![a-z])${Regex.escape(it)}(?![a-z])""").containsMatchIn(text) }
}

// La voce del diario per una playlist rifiutata all'app. added: le intestazioni che l'app ha aggiunto a quelle del WebView
fun refusalDetail(
    host: String, code: Int, request: Map<String, String>, added: List<String>,
    response: Map<String?, List<String>>, body: ByteArray,
): String = listOf(
    "$host → HTTP $code",
    tr("Richiesta (come il WebView): ", "Request (as the WebView): ") + requestHeadersNote(request).ifEmpty { "—" },
    tr("Aggiunte dall'app: ", "Added by the app: ") + added.joinToString(", ").ifEmpty { "—" },
    tr("Risposta: ", "Response: ") + responseHeadersNote(response).ifEmpty { "—" },
    tr("Corpo: ${body.size} byte", "Body: ${body.size} bytes") +
        refusalWords(String(body.take(20_000).toByteArray(), Charsets.UTF_8)).takeIf { it.isNotEmpty() }
            ?.let { tr(", parole: ", ", words: ") + it.joinToString(", ") }.orEmpty(),
).joinToString("\n")

// Le intestazioni Sec-Fetch-* e Accept-Language che il browser aggiunge da solo a una richiesta fatta da una pagina
// (XHR/fetch di un player HLS) e che il WebView non passa all'app in shouldInterceptRequest. Il CDN del player vidxgo
// (2026-12-26, diario della 2.7.1: nginx "access denied" con Referer, Origin e User-Agent giusti) probabilmente le
// controlla. Si aggiungono solo quelle che mancano in present (nomi, maiuscole indifferenti), e solo per una richiesta
// partita da una pagina (pageOrigin non null). language: es. "it-IT".
fun browserFetchHeaders(url: String, pageOrigin: String?, present: Collection<String>, language: String): List<Pair<String, String>> {
    if (pageOrigin == null) return emptyList()
    val have = present.map { it.lowercase() }.toSet()
    val target = originOf(url)
    val site = when {
        target == pageOrigin -> "same-origin"
        domainOf(hostOf(target)) == domainOf(hostOf(pageOrigin)) -> "same-site"
        else -> "cross-site"
    }
    val short = language.substringBefore('-')
    val lang = if (short.isNotEmpty() && short != language) "$language,$short;q=0.9" else language
    return listOf(
        "Sec-Fetch-Site" to site,
        "Sec-Fetch-Mode" to "cors",
        "Sec-Fetch-Dest" to "empty",
        "Accept-Language" to lang,
    ).filter { (name, value) -> name.lowercase() !in have && value.isNotEmpty() }
}

private fun hostOf(origin: String?): String? = origin?.substringAfter("://")?.substringBefore(':')

// Primo pezzo di una playlist, letto dal telefono, per il diario: con la 2.7.3 ffmpeg di Kodi apriva i pezzi audio
// del player vidxgo senza errori HTTP ma non ne riconosceva il formato ("Error when loading first segment"). Qui si
// scrivono solo dimensione, tipo, primi byte e dove cominciano i pacchetti TS (0x47 ogni 188 byte): niente indirizzi
// completi né token, il diario può finire in una issue pubblica.
fun segmentNote(label: String, host: String, method: String?, contentType: String?, data: ByteArray, decrypted: ByteArray?): String {
    fun head(bytes: ByteArray) = bytes.take(16).joinToString(" ") { "%02x".format(it) }
    fun ts(bytes: ByteArray): String {
        if (bytes.size < 377) return tr("troppo corto per cercare pacchetti TS", "too short to look for TS packets")
        val start = tsStart(bytes)
        val aligned = bytes[start] == 0x47.toByte() && bytes[start + 188] == 0x47.toByte()
        return when {
            !aligned -> tr("nessun pacchetto TS", "no TS packets")
            start == 0 -> tr("pacchetti TS dal byte 0", "TS packets from byte 0")
            else -> tr("pacchetti TS dal byte $start (prima c'è altro)", "TS packets from byte $start (something before)")
        }
    }
    val lines = mutableListOf(
        "$label · $host",
        tr("Cifratura: ${method ?: "nessuna"}", "Encryption: ${method ?: "none"}"),
        tr("Tipo: ${contentType ?: "?"} · ${data.size} byte", "Type: ${contentType ?: "?"} · ${data.size} bytes"),
        tr("Inizio: ${head(data)}", "Start: ${head(data)}"),
        ts(data),
    )
    decrypted?.let { lines += tr("Decifrato: ${head(it)} · ${ts(it)}", "Decrypted: ${head(it)} · ${ts(it)}") }
    return lines.joinToString("\n")
}

// 2.7.5: il telefono riceve pezzi MPEG-TS normali, ma ffmpeg di Kodi apre 6 pezzi audio e non ne riconosce nessuno.
// Lo stesso comportamento si ottiene con un server che risponde 200 con una pagina invece del pezzo (provato con
// ffmpeg 6.1): con un 403 ffmpeg scriverebbe "Failed to open segment". Quindi il CDN dà a Kodi qualcos'altro. Qui lo
// stesso pezzo si chiede togliendo una cosa alla volta, per vedere quale manca a Kodi: i cookie (ffmpeg li manda solo al
// dominio a cui Kodi li lega, cioè il telefono), Origin e Sec-Fetch, tutto tranne lo User-Agent. Più le intestazioni che
// ffmpeg aggiunge da sé (Range, Icy-MetaData).
fun segmentRequestVariants(headers: List<Pair<String, String>>): List<Pair<String, List<Pair<String, String>>>> {
    fun without(vararg names: String) = headers.filterNot { (name, _) -> names.any { name.equals(it, true) } || (names.contains("Sec-Fetch") && name.startsWith("Sec-Fetch", true)) }
    return listOf(
        tr("come ffmpeg (Range, Icy-MetaData)", "like ffmpeg (Range, Icy-MetaData)") to headers + listOf("Range" to "bytes=0-", "Icy-MetaData" to "1"),
        tr("cookie tolti", "cookies removed") to without("Cookie"),
        tr("senza Origin e Sec-Fetch", "without Origin and Sec-Fetch") to without("Origin", "Sec-Fetch"),
        tr("solo User-Agent", "User-Agent only") to headers.filter { it.first.equals("User-Agent", true) },
    )
}

// Una riga per una delle prove di segmentRequestVariants: stato, tipo, se è MPEG-TS, e i primi byte se non lo è
fun probeNote(name: String, code: Int, contentType: String?, data: ByteArray): String {
    val ts = data.size >= 377 && data[tsStart(data)] == 0x47.toByte() && data[tsStart(data) + 188] == 0x47.toByte()
    val what = if (ts) "MPEG-TS" else tr("non MPEG-TS, inizio ", "not MPEG-TS, start ") + data.take(8).joinToString(" ") { "%02x".format(it) }
    return "$name: HTTP $code · ${contentType ?: "?"} · $what"
}

// Diagnosi (#65, 2026-12-26): il link dei pezzi del player vidxgo smette di valere dopo circa 3 minuti, per Kodi e per il
// telefono, ma il player nella pagina va avanti. Per capire se rinnova la playlist o manda un segnale che tiene vivo il
// link, si annotano per qualche minuto le richieste della pagina, nella forma di requestShape: host e percorso, con i
// pezzi lunghi (token) al posto di "…", i numeri come N e della query solo i nomi dei parametri. Niente valori.
// tokens: se c'è, ogni valore nascosto diverso prende una lettera (…A, …B), così si vede se il player cambia link
// senza scriverne il valore.
fun requestShape(method: String, url: String, tokens: MutableMap<String, Char>? = null): String {
    val uri = try { java.net.URI(url) } catch (e: Exception) { return "$method ?" }
    val path = (uri.rawPath ?: "").split('/').joinToString("/") { part ->
        if (part.length > 24 || (part.length > 12 && part.none { it in "-._" } && part.count { it.isDigit() } > 3))
            "…" + (tokens?.let { known -> known.getOrPut(part) { 'A' + known.size % 26 } } ?: "") else part.replace(Regex("\\d+"), "N")
    }
    val query = uri.rawQuery?.split('&')?.map { it.substringBefore('=') }?.filter { it.isNotEmpty() }?.sorted()?.distinct()
        ?.joinToString("&")?.let { "?$it" }.orEmpty()
    val port = if (uri.port == -1) "" else ":${uri.port}"
    return "$method ${uri.host ?: "?"}$port$path$query"
}

// Le richieste di un player per window millisecondi da start: per ogni forma quante volte, la prima e l'ultima (secondi
// dall'inizio) e, se si ripete, ogni quanto. In ordine di prima comparsa.
// Minuti dopo il primo video in cui il diario riceve le richieste del player viste fin lì
val PLAYER_REQUEST_STAGES = listOf(2, 4, 6)

class PlayerRequests(private val start: Long, val window: Long = 6 * 60_000L) {
    private class Seen(val first: Long) { var last = first; var count = 1 }
    private val seen = LinkedHashMap<String, Seen>()
    private val tokens = HashMap<String, Char>()

    // false quando la finestra è finita
    @Synchronized fun add(method: String, url: String, now: Long): Boolean {
        if (now - start > window) return false
        val shape = requestShape(method, url, tokens)
        seen[shape]?.let { it.count++; it.last = now } ?: run { if (seen.size < 80) seen[shape] = Seen(now) }
        return true
    }

    @Synchronized fun report(): String = seen.entries.joinToString("\n") { (shape, s) ->
        val first = (s.first - start) / 1000
        val last = (s.last - start) / 1000
        if (s.count == 1) "${first}s · $shape"
        else "${first}–${last}s · ${s.count}× " + tr("ogni ${(last - first) / (s.count - 1)}s", "every ${(last - first) / (s.count - 1)}s") + " · $shape"
    }
}
