package it.franc.casttokodi

import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Diario degli errori (#173): gli avvisi di errore che l'app mostra e le chiusure improvvise finiscono in un file in
// filesDir, che ⋮ → Impostazioni → Segnala un problema condivide insieme al log di Kodi. Così quando qualcosa non va
// sul telefono vero si legge cosa è successo invece di doverlo descrivere. Niente android.*: lo prova ErrorLogTest.
// Il file non va nel backup (il backup porta solo prefs e serie/) e non contiene password, cookie né token dei video.
const val ERROR_LOG = "errori.log" // non tradurre: nome del file in filesDir
const val CRASH_MARK = "chiusura-improvvisa" // non tradurre: c'è finché l'app non ha proposto di segnalarla

// Il diario tiene le voci più recenti fino a questa dimensione (una voce con lo stack è ~2 KB)
const val ERROR_LOG_MAX = 48 * 1024

// Righe dello stack tenute per l'errore e per ognuna delle sue cause ("Caused by")
const val STACK_LINES = 12

private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

// Toglie quello che non deve uscire dal telefono: gli header passati a Kodi dopo "|" (Referer, cookie), i parametri
// degli indirizzi (token expires=, firme), utente e password negli indirizzi, Authorization, Cookie e password nel JSON.
// Restano dominio e percorso, che servono a capire quale sito o quale chiamata.
fun scrubLog(text: String): String = text
    .replace(Regex("""\|!?[A-Za-z][A-Za-z0-9-]*=[^\n]*"""), "|…")
    .replace(Regex("""(?i)(authorization\s*[:=]\s*)(?:(?:basic|bearer)\s+)?[^\s,"]+"""), "\$1***")
    .replace(Regex("""(?i)(cookie\s*[:=]\s*)[^\n"]*"""), "\$1***")
    .replace(Regex("""(?i)("password"\s*:\s*")[^"]*"""), "\$1***")
    .replace(Regex("""(https?://)[^/\s@"']+@"""), "\$1***@")
    .replace(Regex("""(https?://[^\s?#"'<>]*)\?[^\s"'<>|]*"""), "\$1?…")

// Lo stack di un errore, corto: per l'errore e per ogni causa la prima riga e al massimo `lines` righe sotto
fun stackText(error: Throwable, lines: Int = STACK_LINES): String {
    val out = StringWriter()
    error.printStackTrace(PrintWriter(out))
    val parts = mutableListOf<MutableList<String>>()
    out.toString().trimEnd().lines().forEach { line ->
        if (parts.isEmpty() || line.trimStart().startsWith("Caused by:")) parts += mutableListOf(line) else parts.last() += line
    }
    return parts.joinToString("\n") { part ->
        val more = part.size - 1 - lines
        (part.take(1 + lines) + if (more > 0) listOf("\t… +$more") else emptyList()).joinToString("\n")
    }
}

// Una voce del diario: ora, titolo, dettaglio ed eventuale stack, già ripulita; finisce con una riga vuota
fun logEntry(at: Long, title: String, detail: String, error: Throwable? = null, zone: ZoneId = ZoneId.systemDefault()): String {
    val time = TIME.format(Instant.ofEpochMilli(at).atZone(zone))
    val body = listOf(detail.trim(), error?.let(::stackText).orEmpty()).filter { it.isNotEmpty() }.joinToString("\n")
    val text = if (body.isEmpty()) "$time · ${title.trim()}" else "$time · ${title.trim()}\n$body"
    // Le righe vuote separano le voci: dentro una voce non ce ne sono
    return scrubLog(text).replace(Regex("""\n\s*\n"""), "\n").take(ERROR_LOG_MAX / 4) + "\n\n"
}

// Quante voci ci sono nel diario
fun logCount(log: String): Int = log.split("\n\n").count { it.isNotBlank() }

// Aggiunge una voce in fondo tenendo il diario sotto max: si tolgono le voci più vecchie, intere
fun appendLog(old: String, entry: String, max: Int = ERROR_LOG_MAX): String {
    val all = old + entry
    if (all.length <= max) return all
    val cut = all.indexOf("\n\n", all.length - max)
    return if (cut < 0) entry.takeLast(max) else all.substring(cut + 2)
}

// Il testo che "Segnala un problema" condivide: versione, Android, il diario e il log di Kodi (null = non letto, con il
// motivo in kodiProblem). Anche il log di Kodi passa da scrubLog: contiene gli indirizzi dei video con i token.
fun problemReport(version: String, android: Int, log: String, kodiLog: String?, kodiProblem: String? = null): String = buildString {
    append("Couch Cast $version · Android API $android\n\n")
    append("== ").append(tr("Errori dell'app", "App errors")).append(" ==\n")
    append(log.trim().ifEmpty { tr("Nessun errore registrato.", "No errors recorded.") }).append("\n\n")
    append("== ").append(tr("Log di Kodi", "Kodi log")).append(" ==\n")
    append(
        when {
            kodiLog != null -> scrubLog(kodiLog.trim()).ifEmpty { tr("Il log è vuoto.", "The log is empty.") }
            else -> tr("Non letto", "Not read") + (kodiProblem?.let { " ($it)" } ?: "") + "."
        }
    ).append("\n")
}

// Il diario su disco. install() una volta per processo (CouchCastApp): da lì anche le chiusure improvvise ci finiscono.
object ErrorLog {
    @Volatile
    private var dir: File? = null

    fun install(dir: File) {
        if (this.dir != null) return
        this.dir = dir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                record(tr("L'app si è chiusa da sola", "The app closed by itself"), "thread ${thread.name}", error)
                File(dir, CRASH_MARK).writeText(System.currentTimeMillis().toString())
            } catch (_: Throwable) {
                // Il diario non deve mai impedire ad Android di chiudere l'app
            }
            previous?.uncaughtException(thread, error)
        }
    }

    @Synchronized
    fun record(title: String, detail: String, error: Throwable? = null) {
        val file = File(dir ?: return, ERROR_LOG)
        try {
            val old = if (file.exists()) file.readText() else ""
            file.writeText(appendLog(old, logEntry(System.currentTimeMillis(), title, detail, error)))
        } catch (_: Exception) {
            // Disco pieno o file non scrivibile: l'avviso all'utente c'è comunque
        }
    }

    @Synchronized
    fun read(): String = dir?.let { File(it, ERROR_LOG) }?.takeIf { it.exists() }?.readText().orEmpty()

    @Synchronized
    fun clear() {
        dir?.let { File(it, ERROR_LOG).delete() }
    }

    // true una volta sola dopo una chiusura improvvisa: l'app propone di segnalarla al prossimo avvio
    fun takeCrash(): Boolean = dir?.let { File(it, CRASH_MARK) }?.let { it.exists() && it.delete() } ?: false
}
