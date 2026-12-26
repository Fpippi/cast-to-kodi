package it.franc.casttokodi

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.ZoneId

// Diario degli errori (#173): cosa resta fuori (password, cookie, token), quanto è lungo e cosa si condivide
class ErrorLogTest {
    private val utc = ZoneId.of("UTC")

    @After
    fun italiano() {
        Lang.english = false
    }

    @Test
    fun nienteTokenCookieEPassword() {
        val video = "https://vixcloud.example/playlist/123?token=abc&expires=1700000000|Referer=https://sito.example/&User-Agent=Mozilla/5.0 (Linux)&Cookie=sessione=segreta"
        assertEquals("https://vixcloud.example/playlist/123?…|…", scrubLog(video))
        assertEquals("apro http://***@192.168.1.50:8080/jsonrpc", scrubLog("apro http://kodi:password@192.168.1.50:8080/jsonrpc"))
        assertEquals("Authorization: *** e altro", scrubLog("Authorization: Basic a29kaTpwYXNz e altro"))
        assertEquals("Cookie: ***", scrubLog("Cookie: a=1; b=2"))
        assertEquals("http://192.168.1.9:4000/a1.m3u8|…", scrubLog("http://192.168.1.9:4000/a1.m3u8|!Sec-Fetch-Site=cross-site&Cookie=a%3Db"))
        assertEquals("""{"username":"kodi","password":"***"}""", scrubLog("""{"username":"kodi","password":"1234"}"""))
        // Dominio e percorso restano: servono a capire quale sito e quale chiamata
        assertEquals("GET https://sito.example/anime/12-serie/ep-3 403", scrubLog("GET https://sito.example/anime/12-serie/ep-3 403"))
    }

    @Test
    fun voceConOraTitoloEStack() {
        val error = IOException("connessione rifiutata", IllegalStateException("causa"))
        val entry = logEntry(0, "Kodi non ha risposto", "192.168.1.50:8080", error, utc)
        assertTrue(entry.startsWith("1970-01-01 00:00:00 · Kodi non ha risposto\n192.168.1.50:8080\njava.io.IOException: connessione rifiutata\n"))
        assertTrue(entry.contains("Caused by: java.lang.IllegalStateException: causa"))
        assertTrue(entry.endsWith("\n\n"))
        // Le righe vuote separano le voci: dentro una non ce ne sono, così il conto torna
        val withBlank = logEntry(0, "Continua a guardare non ha salvato", "errore\n\nhttps://sito.example/ep-1?x=1", zone = utc)
        assertEquals("1970-01-01 00:00:00 · Continua a guardare non ha salvato\nerrore\nhttps://sito.example/ep-1?…\n\n", withBlank)
        assertEquals(2, logCount(entry + withBlank))
        assertEquals(0, logCount(""))
    }

    @Test
    fun stackCorto() {
        val deep = RuntimeException("profondo").apply { stackTrace = Array(100) { StackTraceElement("C", "m$it", "C.kt", it) } }
        val stack = stackText(RuntimeException("sopra", deep), lines = 5).lines()
        assertEquals("java.lang.RuntimeException: sopra", stack.first())
        assertTrue(stack.contains("Caused by: java.lang.RuntimeException: profondo"))
        assertTrue(stack.last().startsWith("\t… +9"))
        assertTrue(stack.size <= 2 * 7)
    }

    @Test
    fun tieneLeVociPiuRecenti() {
        var log = ""
        repeat(50) { log = appendLog(log, logEntry(it * 1000L, "errore $it", "x".repeat(100), zone = utc), max = 1000) }
        assertTrue(log.length <= 1000)
        assertTrue(log.contains("· errore 49\n"))
        assertFalse(log.contains("· errore 0\n"))
        // Si toglie sempre una voce intera
        assertTrue(log.startsWith("1970-01-01 "))
        assertEquals(logCount(log), log.split("\n\n").count { it.startsWith("1970-") })
    }

    @Test
    fun segnalazioneDaCondividere() {
        val log = logEntry(0, "Errore", "qualcosa", zone = utc)
        val report = problemReport("2.7.0", 34, log, "INFO: apro https://cdn.example/seg.ts?sig=xyz|Referer=a")
        assertTrue(report.startsWith("Couch Cast 2.7.0 · Android API 34\n"))
        assertTrue(report.contains("== Errori dell'app ==\n1970-01-01 00:00:00 · Errore\nqualcosa"))
        assertTrue(report.contains("== Log di Kodi ==\nINFO: apro https://cdn.example/seg.ts?…|…"))
        assertFalse(report.contains("sig=xyz"))
        Lang.english = true
        val empty = problemReport("2.7.0", 34, "", null, "the Fire TV doesn't answer")
        assertTrue(empty.contains("== App errors ==\nNo errors recorded."))
        assertTrue(empty.contains("== Kodi log ==\nNot read (the Fire TV doesn't answer)."))
    }

    @Test
    fun diarioSuDiscoEChiusuraImprovvisa() {
        val dir = Files.createTempDirectory("errori").toFile()
        ErrorLog.install(dir)
        ErrorLog.record("Prova", "dettaglio")
        assertTrue(File(dir, ERROR_LOG).readText().contains("· Prova\ndettaglio"))
        assertEquals(1, logCount(ErrorLog.read()))
        assertFalse(ErrorLog.takeCrash())
        // Una chiusura improvvisa su un altro thread finisce nel diario e lascia il segno per il prossimo avvio
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread { throw IllegalStateException("boom") }.apply { start(); join() }
        assertTrue(ErrorLog.read().contains("L'app si è chiusa da sola"))
        assertTrue(ErrorLog.read().contains("java.lang.IllegalStateException: boom"))
        assertTrue(ErrorLog.takeCrash())
        assertFalse(ErrorLog.takeCrash())
        ErrorLog.clear()
        assertEquals("", ErrorLog.read())
        Thread.setDefaultUncaughtExceptionHandler(previous)
    }
}
