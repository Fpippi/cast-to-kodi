package it.franc.casttokodi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefusalTest {

    private val request = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 17; Telefono Pro) Chrome/159",
        "Referer" to "https://v.player.example/embed/123?token=segreto",
        "Origin" to "https://v.player.example",
        "Accept" to "*/*",
        "sec-ch-ua" to "\"Chromium\";v=\"159\"",
        "Sec-Fetch-Mode" to "cors",
        "Cookie" to "a=1; b=2",
    )

    @Test
    fun intestazioniSenzaDatiPersonali() {
        val note = requestHeadersNote(request)
        assertTrue(note, "Accept: */*" in note)
        assertTrue(note, "Sec-Fetch-Mode: cors" in note)
        assertTrue(note, "Referer: https://v.player.example" in note)
        assertTrue(note, "Cookie: (2)" in note)
        // Il nome c'è, il valore no: il modello del telefono, i cookie e i token restano sul telefono
        assertTrue(note, "User-Agent" in note)
        assertFalse(note, "Telefono Pro" in note)
        assertFalse(note, "segreto" in note)
        assertFalse(note, "a=1" in note)
    }

    @Test
    fun rispostaConValoriInnocui() {
        val note = responseHeadersNote(mapOf(
            null to listOf("HTTP/1.1 403 Forbidden"),
            "Server" to listOf("cloudflare"),
            "cf-mitigated" to listOf("challenge"),
            "Set-Cookie" to listOf("__cf_bm=segreto"),
            "CF-RAY" to listOf("123-MXP"),
        ))
        assertEquals("cf-mitigated: challenge, CF-RAY, Server: cloudflare, Set-Cookie", note)
    }

    @Test
    fun paroleDelCorpoMaiIlTesto() {
        val body = "<title>Just a moment...</title> Cloudflare Ray ID · Your IP: 203.0.113.7".toByteArray()
        val detail = refusalDetail("cdn.example", 403, request, listOf("Origin", "Cookie"), emptyMap(), body)
        assertTrue(detail, "cdn.example → HTTP 403" in detail)
        assertTrue(detail, "cloudflare" in detail)
        assertTrue(detail, "just a moment" in detail)
        assertFalse(detail, "203.0.113.7" in detail)
        assertFalse(detail, "Telefono Pro" in detail)
    }

    @Test
    fun parolaInteraNonPezzo() {
        assertEquals(emptyList<String>(), refusalWords("description shipping"))
        assertEquals(listOf("token", "expired"), refusalWords("Token expired"))
    }
}

class BrowserFetchHeadersTest {
    @Test
    fun daUnAltroSito() {
        val headers = browserFetchHeaders("https://cdn.example.you:8443/x/master.m3u8", "https://v.player.co", listOf("Referer", "Origin"), "it-IT")
        assertEquals(
            listOf("Sec-Fetch-Site" to "cross-site", "Sec-Fetch-Mode" to "cors", "Sec-Fetch-Dest" to "empty", "Accept-Language" to "it-IT,it;q=0.9"),
            headers,
        )
    }

    @Test
    fun stessoSitoEStessaOrigine() {
        assertEquals("same-site", browserFetchHeaders("https://cdn.player.co/a.m3u8", "https://v.player.co", emptyList(), "en")[0].second)
        assertEquals("same-origin", browserFetchHeaders("https://v.player.co/a.m3u8", "https://v.player.co", emptyList(), "en")[0].second)
    }

    @Test
    fun nonRipeteQuelleCheCiSono() {
        val headers = browserFetchHeaders("https://cdn.x.you/a.m3u8", "https://v.player.co", listOf("sec-fetch-mode", "ACCEPT-LANGUAGE"), "it-IT")
        assertEquals(listOf("Sec-Fetch-Site", "Sec-Fetch-Dest"), headers.map { it.first })
    }

    @Test
    fun senzaPaginaNiente() {
        assertEquals(emptyList<Pair<String, String>>(), browserFetchHeaders("https://cdn.x.you/a.mp4", null, emptyList(), "it-IT"))
    }

    @Test
    fun pezzoTravestitoSiVedeNelDiario() {
        val ts = ByteArray(188 * 3) { if (it % 188 == 0) 0x47 else 0 }
        val disguised = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte()) + ts
        val note = segmentNote("Audio", "cdn.example", null, "image/png", disguised, null)
        assertTrue(note, "Audio · cdn.example" in note && "image/png · 568 byte" in note)
        assertTrue(note, "89 50 4e 47 47" in note && "dal byte 4" in note)
        assertTrue(segmentNote("Video", "cdn.example", null, null, ts, null).contains("dal byte 0"))
        val note2 = segmentNote("Video", "cdn.example", "AES-128", null, ByteArray(600) { 1 }, ts)
        assertTrue(note2, "nessun pacchetto TS" in note2 && "Decifrato: 47 00" in note2 && "AES-128" in note2)
    }

    @Test
    fun prove_delPezzoTolgonoUnaCosaAllaVolta() {
        val headers = listOf("Referer" to "https://p/", "User-Agent" to "UA", "Origin" to "https://p", "Sec-Fetch-Site" to "cross-site", "Cookie" to "a=b")
        val variants = segmentRequestVariants(headers).toMap()
        assertEquals(4, variants.size)
        assertTrue(variants.values.first().contains("Range" to "bytes=0-"))
        assertFalse(variants["cookie tolti"]!!.any { it.first == "Cookie" })
        assertEquals(listOf("Referer", "User-Agent", "Cookie"), variants["senza Origin e Sec-Fetch"]!!.map { it.first })
        assertEquals(listOf("User-Agent" to "UA"), variants["solo User-Agent"])
        val ts = ByteArray(188 * 3) { if (it % 188 == 0) 0x47 else 0 }
        assertEquals("cookie tolti: HTTP 200 · video/MP2T · MPEG-TS", probeNote("cookie tolti", 200, "video/MP2T", ts))
        assertEquals("x: HTTP 200 · text/html · non MPEG-TS, inizio 3c 68 74 6d 6c 3e", probeNote("x", 200, "text/html", "<html>".toByteArray()))
    }

    @Test
    fun richiesteDelPlayerSenzaToken() {
        assertEquals(
            "GET cdn.v3.example:8443/…/seg-N-vN-aN.ts",
            requestShape("GET", "https://cdn.v3.example:8443/jj2c5guq32dbnaolm76swi4m67ijg55qg2gzt55tvuhb62bmhagyyv5pdnra/seg-130-v1-a1.ts"),
        )
        assertEquals("POST player.example/api/ping?id&token", requestShape("POST", "https://player.example/api/ping?token=segreto&id=42"))
        val requests = PlayerRequests(start = 0, window = 100_000)
        requests.add("GET", "https://cdn.example/abcdefghijklmnopqrstuvwxyz0123/seg-1.ts", 1_000)
        requests.add("POST", "https://player.example/api/ping?token=x", 30_000)
        requests.add("POST", "https://player.example/api/ping?token=y", 90_000)
        requests.add("GET", "https://cdn.example/zyxwvutsrqponmlkjihgfedcba3210/seg-9.ts", 95_000)
        assertFalse(requests.add("GET", "https://cdn.example/x/seg-2.ts", 200_000))
        val report = requests.report()
        assertEquals("1s · GET cdn.example/…A/seg-N.ts\n30–90s · 2× " + tr("ogni 60s", "every 60s") + " · POST player.example/api/ping?token\n95s · GET cdn.example/…B/seg-N.ts", report)
        assertFalse(report, "segreto" in report || "abcdefghij" in report)
    }
}
