package it.franc.casttokodi

// Su cosa gira Kodi (2026-12-26, richiesta di Pippo: chi usa l'app non ha per forza una Fire TV). Si sceglie al primo
// avvio, prima di cercare Kodi, e per ogni Kodi aggiunto; si cambia da ⋮ → Impostazioni. Il valore del Kodi attivo sta
// in prefs["device"], come host e adbHost, e una copia in SavedKodi.device. Cambia due cose: le spiegazioni (dove si
// legge l'IP, come si accende il debug ADB) e le funzioni che passano dall'ADB (⏻, log di Kodi, timer che spegne la
// TV, debug ADB nel controllo dell'impianto), che su un PC, un Raspberry o una Xbox non ci sono e quindi spariscono.
// Senza valore salvato (chi aveva già l'app prima di questa scelta) vale Fire TV: fin qui l'app era fatta per quella.
// Niente android.*: lo prova DeviceTest.

enum class DeviceKind(val id: String) {
    FIRE_TV("firetv"),
    // Android TV, Google TV, Nvidia Shield, box Android: ADB sulla 5555 c'è su molti, non su tutti
    ANDROID_TV("androidtv"),
    // PC, Mac, Raspberry Pi, LibreELEC, Xbox…: niente ADB
    OTHER("other"),
}

fun deviceKind(id: String?): DeviceKind = DeviceKind.entries.firstOrNull { it.id == id } ?: DeviceKind.FIRE_TV

// ⏻, log di Kodi e timer sulla TV passano dall'ADB in rete: solo Fire OS e Android TV
fun usesAdb(kind: DeviceKind): Boolean = kind != DeviceKind.OTHER

fun deviceLabel(kind: DeviceKind): String = when (kind) {
    DeviceKind.FIRE_TV -> "Fire TV"
    DeviceKind.ANDROID_TV -> tr("Android TV o Google TV", "Android TV or Google TV")
    DeviceKind.OTHER -> tr("Altro dispositivo", "Other device")
}

fun deviceDetail(kind: DeviceKind): String = when (kind) {
    DeviceKind.FIRE_TV -> tr("Fire TV Stick, Fire TV Cube, TV con Fire TV", "Fire TV Stick, Fire TV Cube, TVs with Fire TV")
    DeviceKind.ANDROID_TV -> tr("Nvidia Shield, Chromecast con Google TV, TV e box Android", "Nvidia Shield, Chromecast with Google TV, Android TVs and boxes")
    DeviceKind.OTHER -> tr("PC, Mac, Raspberry Pi, Xbox… L'app non accende la TV", "PC, Mac, Raspberry Pi, Xbox… The app can't turn on the TV")
}

// Sotto il campo IP:porta di Dov'è Kodi?
fun manualIpHelp(kind: DeviceKind): String = when (kind) {
    DeviceKind.FIRE_TV -> tr("L'IP è in Fire TV → Impostazioni → La mia Fire TV → Info → Rete. La porta è quella di Kodi, di solito 8080.",
        "The IP is in Fire TV → Settings → My Fire TV → About → Network. The port is Kodi's, usually 8080.")
    DeviceKind.ANDROID_TV -> tr("L'IP è nelle impostazioni di rete della TV (Impostazioni → Rete e Internet → la tua rete). La porta è quella di Kodi, di solito 8080.",
        "The IP is in the TV's network settings (Settings → Network & Internet → your network). The port is Kodi's, usually 8080.")
    DeviceKind.OTHER -> tr("L'IP è in Kodi → Impostazioni → Info di sistema → Rete. La porta è quella di Kodi, di solito 8080.",
        "The IP is in Kodi → Settings → System information → Network. The port is Kodi's, usually 8080.")
}

// Il primo punto dell'aiuto quando ⏻ non trova nessuno sulla porta 5555
fun adbSwitchHelp(kind: DeviceKind): String = when (kind) {
    DeviceKind.ANDROID_TV -> tr("sulla TV sia attivo il debug ADB in rete sulla porta 5555 (Impostazioni → Preferenze dispositivo → Opzioni sviluppatore; su alcuni modelli si chiama Debug di rete; il Debug wireless con codice non basta)",
        "network ADB debugging on port 5555 is on, on the TV (Settings → Device Preferences → Developer options; on some models it's called Network debugging; Wireless debugging with a code isn't enough)")
    else -> tr("sulla Fire TV sia attivo Impostazioni → La mia Fire TV → Opzioni sviluppatore → Debug ADB",
        "on the Fire TV, Settings → My Fire TV → Developer options → ADB debugging is on")
}

// Il dispositivo nei testi brevi ("Fire TV a 192.168.1.50", "Fire TV non trovata")
fun deviceShort(kind: DeviceKind): String = if (kind == DeviceKind.FIRE_TV) "Fire TV" else "TV"
