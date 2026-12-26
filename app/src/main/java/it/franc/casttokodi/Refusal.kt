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
