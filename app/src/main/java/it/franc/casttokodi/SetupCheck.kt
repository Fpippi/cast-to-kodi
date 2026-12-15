package it.franc.casttokodi

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Base64
import java.util.UUID

// Controllo dell'impianto (#179): con un tocco, dalle Impostazioni, si guardano uno dopo l'altro i passi che servono
// a mandare un video a Kodi (Wi-Fi, stessa rete, Kodi che risponde, accesso, versione, Kodi che legge i file del
// telefono, annuncio in rete, debug ADB) e per ogni passo che non va si dà un consiglio in parole semplici.
// Mai consigli che chiedano di riavviare la TV o il router. Niente android.*: lo prova SetupCheckTest contro FakeKodi;
// quello che serve di Android (Wi-Fi, VPN, ricerca mDNS, porta ADB) lo legge l'Activity e lo passa qui.

enum class Verdict { OK, WARN, FAIL, SKIP }

// Cosa può proporre la schermata accanto al consiglio
enum class Fix { WIFI_SETTINGS, KODI_ADDRESS, USE_FOUND_KODI }

class CheckStep(
    val title: String,
    val verdict: Verdict,
    val detail: String,
    val advice: String = "",
    val fix: Fix? = null,
    // Con USE_FOUND_KODI: l'"IP:porta" dove Kodi si è annunciato
    val found: String? = null,
)

// Versione minima di Kodi per tutto il telecomando: Player.Seek con {seconds}/{time} e Player.SetTempo
const val MIN_KODI_MAJOR = 19

// Quanto aspettare che Kodi chieda al telefono il file di prova
const val RELAY_CHECK_WAIT = 6000L

// PNG trasparente 1×1: il file di prova che Kodi chiede al telefono come immagine della notifica
private val CHECK_IMAGE: ByteArray = Base64.getDecoder()
    .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==")

// "192.168.1.50:8080" → "192.168.1.50"; null se l'host non è un IPv4 scritto in cifre (un nome, IPv6)
fun ipv4Of(host: String): String? {
    val ip = host.trim().substringBefore(':')
    val parts = ip.split('.')
    if (parts.size != 4 || parts.any { p -> p.isEmpty() || p.length > 3 || p.any { !it.isDigit() } || p.toInt() > 255 }) return null
    return ip
}

private fun ipBits(ip: String): Long = ip.split('.').fold(0L) { acc, part -> (acc shl 8) or part.toLong() }

// Stessa sottorete IPv4: i primi prefix bit uguali
fun sameSubnet(a: String, b: String, prefix: Int): Boolean {
    val bits = prefix.coerceIn(0, 32)
    if (bits == 0) return true
    val mask = (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
    return ipBits(a) and mask == ipBits(b) and mask
}

// Il telefono è su un Wi-Fi (o un cavo) con un IPv4; una VPN accesa spesso nasconde la rete di casa
fun wifiStep(wifi: Boolean, vpn: Boolean, phoneIp: String?): CheckStep {
    val title = tr("Telefono sul Wi-Fi", "Phone on Wi-Fi")
    return when {
        !wifi -> CheckStep(title, Verdict.FAIL, tr("Il telefono non è collegato a un Wi-Fi.", "The phone isn't connected to Wi-Fi."),
            tr("Collega il telefono allo stesso Wi-Fi della Fire TV: con i dati mobili Kodi non si raggiunge.", "Connect the phone to the same Wi-Fi as the Fire TV: Kodi can't be reached over mobile data."),
            Fix.WIFI_SETTINGS)
        phoneIp == null -> CheckStep(title, Verdict.FAIL, tr("Il Wi-Fi non ha dato un indirizzo IPv4 al telefono.", "The Wi-Fi didn't give the phone an IPv4 address."),
            tr("Scollega e ricollega il Wi-Fi del telefono.", "Turn the phone's Wi-Fi off and on again."), Fix.WIFI_SETTINGS)
        vpn -> CheckStep(title, Verdict.WARN, tr("Sul Wi-Fi, indirizzo $phoneIp, ma è accesa una VPN.", "On Wi-Fi, address $phoneIp, but a VPN is on."),
            tr("Una VPN può impedire al telefono di parlare con Kodi in casa. Se qui sotto qualcosa non va, spegnila e ricontrolla.", "A VPN can stop the phone from talking to Kodi at home. If something below fails, turn it off and check again."))
        else -> CheckStep(title, Verdict.OK, tr("Indirizzo del telefono: $phoneIp", "Phone address: $phoneIp"))
    }
}

// Kodi scelto e, se il suo indirizzo è in cifre, nella stessa sottorete del telefono
fun kodiChosenStep(host: String, phoneIp: String?, prefix: Int): CheckStep {
    val title = tr("Kodi nella stessa rete", "Kodi on the same network")
    if (host.isBlank()) {
        return CheckStep(title, Verdict.FAIL, tr("Kodi non è ancora scelto.", "Kodi isn't chosen yet."),
            tr("Scegli Kodi: in Automatico l'app lo cerca in rete, in Manuale scrivi l'indirizzo che Kodi mostra in Impostazioni → Info di sistema.", "Choose Kodi: in Automatic the app looks for it on the network, in Manual type the address Kodi shows in Settings → System information."),
            Fix.KODI_ADDRESS)
    }
    val kodiIp = ipv4Of(host)
    return when {
        kodiIp == null || phoneIp == null -> CheckStep(title, Verdict.OK, tr("Kodi scelto: $host", "Kodi chosen: $host"))
        sameSubnet(kodiIp, phoneIp, prefix) -> CheckStep(title, Verdict.OK, tr("Kodi a $host, telefono a $phoneIp", "Kodi at $host, phone at $phoneIp"))
        else -> CheckStep(title, Verdict.FAIL, tr("Kodi è a $kodiIp, il telefono a $phoneIp: sono reti diverse.", "Kodi is at $kodiIp, the phone at $phoneIp: different networks."),
            tr("Collega il telefono allo stesso Wi-Fi della Fire TV (non alla rete ospiti né a un ripetitore con un'altra rete). Se la Fire TV ha cambiato indirizzo, sceglila di nuovo in Automatico.", "Connect the phone to the same Wi-Fi as the Fire TV (not the guest network or an extender with its own network). If the Fire TV changed address, choose it again in Automatic."),
            Fix.KODI_ADDRESS)
    }
}

// Kodi risponde, accetta l'accesso e che versione è. Si ferma al primo passo che non va: i passi dopo non si possono provare
fun kodiSteps(kodi: Kodi, hasLogin: Boolean): List<CheckStep> {
    val answers = tr("Kodi risponde", "Kodi answers")
    val access = tr("Utente e password", "Username and password")
    val version = tr("Versione di Kodi", "Kodi version")
    try {
        kodi.call("JSONRPC.Ping")
    } catch (e: Unauthorized) {
        return listOf(
            CheckStep(answers, Verdict.OK, tr("Il controllo remoto di Kodi a ${kodi.host} è acceso.", "Kodi's remote control at ${kodi.host} is on.")),
            if (hasLogin) CheckStep(access, Verdict.FAIL, tr("Kodi non accetta utente e password salvati.", "Kodi doesn't accept the saved username and password."),
                tr("Scrivili di nuovo come sono in Kodi: Impostazioni → Servizi → Controllo.", "Type them again as they are in Kodi: Settings → Services → Control."), Fix.KODI_ADDRESS)
            else CheckStep(access, Verdict.FAIL, tr("Kodi chiede utente e password, e l'app non li ha.", "Kodi wants a username and password, and the app doesn't have them."),
                tr("Scrivili come sono in Kodi: Impostazioni → Servizi → Controllo.", "Type them as they are in Kodi: Settings → Services → Control."), Fix.KODI_ADDRESS),
            CheckStep(version, Verdict.SKIP, tr("Si vede dopo l'accesso.", "Shown after logging in.")),
        )
    } catch (e: KodiError) {
        // Risponde qualcosa che non è il JSON-RPC di Kodi: porta sbagliata (un altro servizio della TV) o Kodi strano
        return listOf(
            CheckStep(answers, Verdict.FAIL, tr("A ${kodi.host} risponde qualcosa, ma non è Kodi (${e.message}).", "Something answers at ${kodi.host}, but it isn't Kodi (${e.message})."),
                tr("Controlla la porta: è quella in Kodi → Impostazioni → Servizi → Controllo (di solito 8080).", "Check the port: it's the one in Kodi → Settings → Services → Control (usually 8080)."), Fix.KODI_ADDRESS),
        )
    } catch (e: IOException) {
        return listOf(
            CheckStep(answers, Verdict.FAIL, tr("Nessuna risposta da ${kodi.host}.", "No answer from ${kodi.host}."),
                tr("Accendi la TV e apri Kodi (dal telefono c'è il pulsante ⏻). In Kodi attiva Impostazioni → Servizi → Controllo → Consenti il controllo remoto via HTTP.", "Turn on the TV and open Kodi (the phone has the ⏻ button). In Kodi turn on Settings → Services → Control → Allow remote control via HTTP."),
                Fix.KODI_ADDRESS),
        )
    } catch (e: Exception) {
        // Una risposta che non è JSON: anche questo non è Kodi
        return listOf(
            CheckStep(answers, Verdict.FAIL, tr("A ${kodi.host} risponde qualcosa, ma non è Kodi.", "Something answers at ${kodi.host}, but it isn't Kodi."),
                tr("Controlla la porta: è quella in Kodi → Impostazioni → Servizi → Controllo (di solito 8080).", "Check the port: it's the one in Kodi → Settings → Services → Control (usually 8080)."), Fix.KODI_ADDRESS),
        )
    }
    val steps = mutableListOf(
        CheckStep(answers, Verdict.OK, tr("Il controllo remoto di Kodi a ${kodi.host} è acceso.", "Kodi's remote control at ${kodi.host} is on.")),
        CheckStep(access, Verdict.OK, if (hasLogin) tr("Kodi accetta quelli salvati.", "Kodi accepts the saved ones.") else tr("Kodi non li chiede.", "Kodi doesn't ask for them.")),
    )
    steps += try {
        val props = kodi.call("Application.GetProperties", JSONObject().put("properties", JSONArray().put("name").put("version"))) as? JSONObject
        val v = props?.optJSONObject("version")
        val major = v?.optInt("major", 0) ?: 0
        val text = "Kodi " + listOfNotNull(major.takeIf { it > 0 }?.let { "$it.${v?.optInt("minor", 0)}" }, v?.optString("tag")?.takeIf { it.isNotBlank() && it != "stable" }).joinToString(" ")
        when {
            major == 0 -> CheckStep(version, Verdict.WARN, tr("Kodi non dice la sua versione.", "Kodi doesn't say its version."))
            major < MIN_KODI_MAJOR -> CheckStep(version, Verdict.WARN, text,
                tr("Il video parte, ma alcuni tasti del telecomando (vai al minuto, velocità, salta sigla) vogliono Kodi $MIN_KODI_MAJOR o più recente: aggiorna Kodi da kodi.tv.", "Videos play, but some remote buttons (go to a minute, speed, skip intro) need Kodi $MIN_KODI_MAJOR or newer: update Kodi from kodi.tv."))
            else -> CheckStep(version, Verdict.OK, text)
        }
    } catch (e: Exception) {
        CheckStep(version, Verdict.WARN, tr("Kodi non dice la sua versione.", "Kodi doesn't say its version."))
    }
    return steps
}

// All'avvio di un video il telefono passa a Kodi playlist e chiave (Relay): qui si mette nel Relay un'immagine di prova,
// la si manda a Kodi come icona di una notifica e si guarda se Kodi la chiede. Che Kodi scarichi l'icona di una
// notifica è un'ipotesi non provata sulla Fire TV vera: per questo se non la chiede è un avviso, non un errore.
fun relayStep(kodi: Kodi, relay: Relay, phoneIp: String?, wait: Long = RELAY_CHECK_WAIT): CheckStep {
    val title = tr("Kodi legge i file del telefono", "Kodi reads files from the phone")
    if (phoneIp == null) return CheckStep(title, Verdict.SKIP, tr("Serve il Wi-Fi del telefono.", "Needs the phone's Wi-Fi."))
    val path = "check-${UUID.randomUUID()}.png"
    relay.put(path, CHECK_IMAGE, "image/png")
    try {
        kodi.call("GUI.ShowNotification", JSONObject()
            .put("title", "Couch Cast")
            .put("message", tr("Controllo dell'impianto", "Setup check"))
            .put("image", "http://$phoneIp:${relay.port()}/$path")
            .put("displaytime", 4000))
    } catch (e: Exception) {
        return CheckStep(title, Verdict.SKIP, tr("Kodi non ha accettato la notifica di prova.", "Kodi didn't accept the test notification."))
    }
    val end = System.currentTimeMillis() + wait
    while (System.currentTimeMillis() < end) {
        if (relay.wasAsked(path)) {
            return CheckStep(title, Verdict.OK, tr("Kodi ha preso il file di prova dal telefono ($phoneIp). Sulla TV è comparsa la notifica \"Controllo dell'impianto\".", "Kodi fetched the test file from the phone ($phoneIp). The \"Setup check\" notification appeared on the TV."))
        }
        Thread.sleep(200)
    }
    return CheckStep(title, Verdict.WARN, tr("Kodi non ha chiesto il file di prova al telefono.", "Kodi didn't ask the phone for the test file."),
        tr("Se Manda a Kodi non fa partire i video, la Fire TV forse non può collegarsi al telefono: succede con la rete ospiti, con l'opzione del Wi-Fi che isola i dispositivi o con una VPN o un firewall sul telefono. + Coda non passa dal telefono e può funzionare lo stesso.", "If Send to Kodi doesn't start videos, the Fire TV may not be able to connect to the phone: this happens on a guest network, with the Wi-Fi option that isolates devices, or with a VPN or firewall on the phone. + Queue doesn't go through the phone and may work anyway."))
}

// Kodi si annuncia in rete (mDNS): serve per ritrovarlo da solo quando la Fire TV cambia indirizzo.
// found: gli "IP:porta" trovati in qualche secondo di ricerca
fun announceStep(host: String, found: List<String>): CheckStep {
    val title = tr("Kodi si annuncia in rete", "Kodi announces itself")
    return when {
        host.isNotBlank() && host in found -> CheckStep(title, Verdict.OK, tr("Se la Fire TV cambia indirizzo, l'app ritrova Kodi da sola.", "If the Fire TV changes address, the app finds Kodi again by itself."))
        found.isNotEmpty() && host.isBlank() -> CheckStep(title, Verdict.OK, tr("Trovato in rete: ${found.joinToString()}", "Found on the network: ${found.joinToString()}"),
            tr("Sceglilo per usarlo.", "Choose it to use it."), Fix.USE_FOUND_KODI, found.first())
        found.size == 1 && ipv4Of(found[0]) == ipv4Of(host) -> CheckStep(title, Verdict.WARN, tr("Kodi si annuncia a ${found[0]}, l'app usa $host.", "Kodi announces itself at ${found[0]}, the app uses $host."),
            tr("La porta salvata è diversa da quella che Kodi annuncia: usa quella annunciata.", "The saved port is different from the one Kodi announces: use the announced one."), Fix.USE_FOUND_KODI, found[0])
        found.size == 1 -> CheckStep(title, Verdict.WARN, tr("Kodi si annuncia a ${found[0]}, l'app usa $host.", "Kodi announces itself at ${found[0]}, the app uses $host."),
            tr("La Fire TV forse ha cambiato indirizzo: usa quello annunciato.", "The Fire TV may have changed address: use the announced one."), Fix.USE_FOUND_KODI, found[0])
        found.isNotEmpty() -> CheckStep(title, Verdict.WARN, tr("In rete ci sono altri Kodi (${found.joinToString()}), non quello a $host.", "There are other Kodis on the network (${found.joinToString()}), not the one at $host."),
            tr("Se la Fire TV ha cambiato indirizzo, scegli quello giusto in Automatico.", "If the Fire TV changed address, choose the right one in Automatic."), Fix.KODI_ADDRESS)
        else -> CheckStep(title, Verdict.WARN, tr("Kodi non si annuncia in rete.", "Kodi doesn't announce itself."),
            tr("Non è obbligatorio, ma senza l'app non lo ritrova se la Fire TV cambia indirizzo. In Kodi attiva Impostazioni → Servizi → Generale → Annuncia servizi ad altri sistemi.", "It's optional, but without it the app can't find Kodi again if the Fire TV changes address. In Kodi turn on Settings → Services → General → Announce services to other systems."))
    }
}

// Debug ADB della Fire TV (porta 5555 aperta): serve solo per ⏻, il log di Kodi e il timer che spegne la TV.
// Si guarda solo se la porta è aperta, senza collegarsi, così la TV non chiede niente.
fun adbStep(ip: String?, open: Boolean): CheckStep {
    val title = tr("Debug ADB della Fire TV", "Fire TV ADB debugging")
    return when {
        ip == null -> CheckStep(title, Verdict.SKIP, tr("Serve l'indirizzo della Fire TV.", "Needs the Fire TV's address."))
        open -> CheckStep(title, Verdict.OK, tr("La Fire TV a $ip accetta il debug: ⏻, log di Kodi e timer funzionano.", "The Fire TV at $ip accepts debugging: ⏻, Kodi log and timer work."))
        else -> CheckStep(title, Verdict.WARN, tr("La Fire TV a $ip non risponde sulla porta 5555.", "The Fire TV at $ip doesn't answer on port 5555."),
            tr("Serve solo per accendere la TV dal telefono, leggere il log di Kodi e il timer. Sulla Fire TV: La mia Fire TV → Opzioni sviluppatore → Debug ADB.", "Only needed to turn on the TV from the phone, read the Kodi log and the timer. On the Fire TV: My Fire TV → Developer options → ADB debugging."))
    }
}

// Riga di riepilogo in cima ai risultati
fun checkSummary(steps: List<CheckStep>): String {
    val fails = steps.count { it.verdict == Verdict.FAIL }
    val warns = steps.count { it.verdict == Verdict.WARN }
    return when {
        fails == 1 -> tr("Un passo non va: guarda il consiglio qui sotto.", "One step fails: see the advice below.")
        fails > 1 -> tr("$fails passi non vanno: parti dal primo.", "$fails steps fail: start from the first one.")
        warns > 0 -> tr("Kodi è pronto. Qualche avviso qui sotto, niente di bloccante.", "Kodi is ready. Some warnings below, nothing blocking.")
        else -> tr("Tutto a posto: Kodi è pronto a ricevere i video.", "All good: Kodi is ready for videos.")
    }
}
