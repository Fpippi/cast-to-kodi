package it.franc.casttokodi

import org.json.JSONArray
import org.json.JSONObject

// Più Kodi in casa (#182): l'elenco dei Kodi salvati in prefs["kodis"] e quello attivo in prefs["kodiActive"] (il suo id).
// Il Kodi attivo resta dove era prima, in prefs["host"], ["name"], ["manual"] e ["adbHost"]: così invio, coda,
// telecomando, mini-player, tendina, widget, riquadro e timer non cambiano e parlano sempre con quello attivo. L'elenco
// ne tiene una copia, aggiornata da syncActive prima di ogni lettura, perché l'indirizzo dell'attivo può cambiare da solo
// (Kodi ritrovato in rete a un altro IP). Le credenziali restano in prefs["logins"], per indirizzo: cambiando Kodi si
// riusano quelle già salvate. Niente android.*: lo prova KodisTest.

class SavedKodi(
    val id: String,
    // Nome scelto ("Salotto"); vuoto = il nome con cui Kodi si annuncia in rete, o l'indirizzo
    val label: String,
    val host: String,
    // Nome mDNS di Kodi, come prefs["name"]
    val name: String = "",
    val manual: Boolean = false,
    // Ultimo IP a cui ha risposto l'ADB della sua Fire TV, come prefs["adbHost"]
    val adbHost: String? = null,
    // Su cosa gira (DeviceKind.id), come prefs["device"]; null = scelto prima che si potesse scegliere, cioè Fire TV
    val device: String? = null,
) {
    fun copy(label: String = this.label, host: String = this.host, name: String = this.name, manual: Boolean = this.manual, adbHost: String? = this.adbHost, device: String? = this.device) =
        SavedKodi(id, label, host, name, manual, adbHost, device)
}

// Il nome da mostrare: quello scelto, se no quello con cui si annuncia, se no l'indirizzo
fun kodiTitle(kodi: SavedKodi): String = kodi.label.ifBlank { kodi.name.ifBlank { kodi.host } }

fun kodisFromJson(text: String?): List<SavedKodi> {
    val array = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
    return (0 until array.length()).mapNotNull { i ->
        val o = array.optJSONObject(i) ?: return@mapNotNull null
        val host = o.optString("host")
        if (host.isBlank()) return@mapNotNull null
        SavedKodi(
            id = o.optString("id").ifBlank { host },
            label = o.optString("label"),
            host = host,
            name = o.optString("name"),
            manual = o.optBoolean("manual"),
            adbHost = if (o.isNull("adbHost")) null else o.optString("adbHost").ifBlank { null },
            device = if (o.isNull("device")) null else o.optString("device").ifBlank { null },
        )
    }
}

fun kodisToJson(list: List<SavedKodi>): String = JSONArray().apply {
    list.forEach { k ->
        put(JSONObject().put("id", k.id).put("label", k.label).put("host", k.host).put("name", k.name).put("manual", k.manual)
            .apply { k.adbHost?.let { put("adbHost", it) }; k.device?.let { put("device", it) } })
    }
}.toString()

// L'elenco con dentro il Kodi attivo com'è adesso in prefs, e l'id dell'attivo. Si aggiorna la voce con l'id attivo; se
// non c'è (primo avvio con questa versione, o Kodi appena aggiunto) quella con lo stesso indirizzo; se no se ne aggiunge
// una con newId. Senza un Kodi scelto l'elenco resta com'è.
fun syncActive(list: List<SavedKodi>, activeId: String?, active: SavedKodi?, newId: String): Pair<List<SavedKodi>, String?> {
    if (active == null || active.host.isBlank()) return list to activeId?.takeIf { id -> list.any { it.id == id } }
    val index = list.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: list.indexOfFirst { it.host == active.host }
    if (index < 0) return list + SavedKodi(newId, active.label, active.host, active.name, active.manual, active.adbHost, active.device) to newId
    val old = list[index]
    val updated = old.copy(host = active.host, name = active.name, manual = active.manual, adbHost = active.adbHost ?: old.adbHost, device = active.device ?: old.device)
    // Se l'attivo si è spostato sull'indirizzo di un altro Kodi salvato, quello è un doppione: resta uno solo
    val rest = list.filterIndexed { i, k -> i == index || k.host != active.host }
    return rest.map { if (it.id == old.id) updated else it } to old.id
}

// Kodi trovati in rete che non sono ancora nell'elenco (per aggiungerli con un tocco)
fun notSaved(list: List<SavedKodi>, found: List<String>): List<String> = found.filter { host -> list.none { it.host == host } }

fun withKodiAdded(list: List<SavedKodi>, kodi: SavedKodi): List<SavedKodi> =
    if (list.any { it.host == kodi.host || it.id == kodi.id }) list else list + kodi

fun withKodiLabel(list: List<SavedKodi>, id: String, label: String): List<SavedKodi> =
    list.map { if (it.id == id) it.copy(label = label.trim()) else it }

fun withoutKodi(list: List<SavedKodi>, id: String): List<SavedKodi> = list.filter { it.id != id }

// Nome proposto per un Kodi nuovo: quello con cui si annuncia, se no "Kodi 2", "Kodi 3"… che non c'è ancora
fun suggestedKodiLabel(list: List<SavedKodi>, name: String): String {
    if (name.isNotBlank() && list.none { kodiTitle(it).equals(name, ignoreCase = true) }) return name
    val used = list.map { kodiTitle(it).lowercase() }.toSet()
    return generateSequence(2) { it + 1 }.map { "Kodi $it" }.first { it.lowercase() !in used }
}

// Backup con "Unisci": si aggiungono i Kodi del file con un indirizzo che questo telefono non ha già
fun mergeKodis(local: String?, theirs: String): String {
    val mine = kodisFromJson(local)
    return kodisToJson(kodisFromJson(theirs).fold(mine) { acc, k -> withKodiAdded(acc, k) })
}
