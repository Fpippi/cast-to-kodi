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
