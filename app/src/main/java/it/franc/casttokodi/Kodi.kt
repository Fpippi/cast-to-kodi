package it.franc.casttokodi

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

// Come l'app parla con Kodi: invio, coda e playlist. Niente android.*: lo prova KodiTest contro un Kodi finto.

// Kodi riproduce la coda dalla sua playlist video
const val VIDEO_PLAYLIST = 1

// Durata ipotizzata di un episodio quando Kodi non la sa ancora, per stimare quando partirà un elemento in coda
const val DEFAULT_EPISODE = 24 * 60L

// Un episodio va accodato solo se il suo link vale ancora almeno 10 minuti dopo l'inizio previsto
const val EXPIRY_MARGIN = 10 * 60L

class KodiError(message: String) : Exception(message)

// Kodi ha risposto 401: mancano utente e password o sono sbagliati, si chiedono
class Unauthorized : Exception()

// La coda non può proseguire con questo video: si avvisa con il motivo e non si accoda
class Refused(message: String) : Exception(message)

// position: dove è finito il video nella playlist di Kodi; null se è partito fuori dalla coda
class Sent(val message: String, val position: Int?)

class KodiState(
    val playerId: Int?,
    val fromQueue: Boolean,
    val position: Int,
    val remaining: Long,
    val episode: Long,
    val queueLength: Int,
) {
    // Secondi prima che parta l'elemento in posizione index, stimando gli episodi lunghi come quello in corso
    fun secondsUntil(index: Int): Long =
        if (playerId == null || !fromQueue) 0 else remaining + (index - position - 1).coerceAtLeast(0) * episode

    // ⏭ del telecomando: c'è qualcosa dopo nella coda
    val hasNext: Boolean get() = playerId != null && fromQueue && position + 1 < queueLength
}

// Una traccia audio o di sottotitoli del video in corso, come la descrive Kodi (lingua di 3 lettere, nome)
class Track(val index: Int, val language: String, val name: String)

// Quello che mostra il telecomando: il video in corso (playerId null se Kodi è fermo), a che punto è, le tracce e il volume.
// time e total in secondi; currentAudio e currentSubtitle sono indici di audio e subtitles, -1 se non ce n'è
class NowPlaying(
    val playerId: Int?,
    val title: String,
    val file: String,
    val time: Long,
    val total: Long,
    val paused: Boolean,
    val audio: List<Track>,
    val currentAudio: Int,
    val subtitles: List<Track>,
    val currentSubtitle: Int,
    val subtitlesOn: Boolean,
    val volume: Int,
    val muted: Boolean,
)

// Client JSON-RPC di Kodi, da usare su un thread di background. I problemi di rete restano IOException
// (Kodi forse ha cambiato IP), le risposte di errore diventano KodiError con un messaggio da mostrare.
class Kodi(val host: String, val auth: String) {
    fun call(method: String, params: JSONObject = JSONObject()): Any? {
        val body = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
        val conn = URL("http://$host/jsonrpc").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 5000
        conn.readTimeout = 10000
        conn.setRequestProperty("Content-Type", "application/json")
        if (auth.isNotBlank()) {
            conn.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString(auth.toByteArray()))
        }
        conn.outputStream.use { it.write(body.toByteArray()) }
        when (conn.responseCode) {
            200 -> {}
            401 -> throw Unauthorized()
            else -> throw KodiError(tr("Kodi ha risposto HTTP ${conn.responseCode}.", "Kodi replied HTTP ${conn.responseCode}."))
        }
        val reply = JSONObject(conn.inputStream.bufferedReader().readText())
        reply.optJSONObject("error")?.let { throw KodiError("$method: ${it.optString("message")}") }
        return reply.opt("result")
    }

    private fun playlist() = JSONObject().put("playlistid", VIDEO_PLAYLIST)

    // Cosa sta riproducendo Kodi e se viene dalla coda (la playlist video)
    fun state(): KodiState {
        val players = call("Player.GetActivePlayers") as? JSONArray ?: JSONArray()
        val items = call("Playlist.GetItems", playlist()) as? JSONObject
        val queueLength = items?.optJSONObject("limits")?.optInt("total") ?: 0
        val player = (0 until players.length()).map { players.getJSONObject(it) }.firstOrNull { it.optString("type") == "video" }
            ?: return KodiState(null, false, -1, 0, DEFAULT_EPISODE, queueLength)
        val id = player.getInt("playerid")
        val properties = JSONArray(listOf("playlistid", "position", "time", "totaltime"))
        val p = call("Player.GetProperties", JSONObject().put("playerid", id).put("properties", properties)) as JSONObject
        val total = seconds(p.optJSONObject("totaltime"))
        val position = p.optInt("position", -1)
        return KodiState(
            playerId = id,
            fromQueue = p.optInt("playlistid", -1) == VIDEO_PLAYLIST && position >= 0,
            position = position,
            remaining = (total - seconds(p.optJSONObject("time"))).coerceAtLeast(0),
            episode = if (total > 0) total else DEFAULT_EPISODE,
            queueLength = queueLength,
        )
    }

    private fun seconds(time: JSONObject?): Long =
        if (time == null) 0 else time.optLong("hours") * 3600 + time.optLong("minutes") * 60 + time.optLong("seconds")

    // "Manda a Kodi": subito dopo il video in corso se viene dalla coda, altrimenti in fondo, e parte.
    // La coda non si cancella mai.
    fun playNow(item: JSONObject): Sent {
        val state = state()
        return try {
            if (state.fromQueue) {
                val position = state.position + 1
                call("Playlist.Insert", playlist().put("position", position).put("item", item))
                call("Player.GoTo", JSONObject().put("playerid", state.playerId).put("to", position))
                Sent(tr("Inviato a Kodi", "Sent to Kodi"), position)
            } else {
                // Kodi fermo o con un video non partito dall'app: in fondo alla coda, e si parte da lì
                val position = state.queueLength
                call("Playlist.Add", playlist().put("item", item))
                call("Player.Open", JSONObject().put("item", playlist().put("position", position)))
                Sent(tr("Inviato a Kodi", "Sent to Kodi"), position)
            }
        } catch (e: KodiError) {
            openWithoutQueue(item)
        }
    }

    // Con alcuni link la playlist di Kodi è più severa di Player.Open {file}: il video parte da solo, senza coda dietro
    private fun openWithoutQueue(item: JSONObject): Sent {
        call("Player.Open", JSONObject().put("item", item))
        return Sent(tr("Inviato a Kodi, ma senza coda: Kodi non riproduce questo video dalla playlist", "Sent to Kodi, but without the queue: Kodi won't play this video from the playlist"), null)
    }

    // "+ Coda": accoda solo se l'episodio partirà davvero, altrimenti Refused con il motivo, da mostrare.
    // item(viaPhone): il video da mandare (vedi Streams.kodiFile); problem(secondi all'inizio): link che scade prima
    fun enqueue(item: (viaPhone: Boolean) -> JSONObject, problem: (Long) -> String?): Sent {
        val state = state()
        if (state.playerId == null) return playNow(item(true))
        if (!state.fromQueue) {
            throw Refused(
                tr("Il video in corso su Kodi non è partito dall'app: quando finisce, Kodi non passa alla coda.\n\n", "The video playing on Kodi wasn't started from the app: when it ends, Kodi won't move on to the queue.\n\n") +
                    tr("Premi \"Manda a Kodi\" su questo episodio: parte subito e da lì puoi accodare gli altri.", "Tap \"Send to Kodi\" on this episode: it starts right away and you can queue the others from there.")
            )
        }
        val position = state.queueLength
        problem(state.secondsUntil(position))?.let { throw Refused(it) }
        try {
            call("Playlist.Add", playlist().put("item", item(false)))
        } catch (e: KodiError) {
            throw Refused(tr("Kodi non accetta questo video in coda (${e.message}).", "Kodi won't take this video in the queue (${e.message})."))
        }
        return Sent(tr("Aggiunto alla coda (la vedi in ⋮ → Coda di Kodi)", "Added to the queue (see it in ⋮ → Kodi queue)"), position)
    }

    // Episodio successivo messo in coda da solo, in posizione position. Il motivo se non si può, altrimenti null
    fun insertAt(position: Int, item: () -> JSONObject, problem: (Long) -> String?): String? {
        problem(state().secondsUntil(position))?.let { return it }
        call("Playlist.Insert", playlist().put("position", position).put("item", item()))
        return null
    }

    // La coda come la mostra l'app: stato di Kodi e video in playlist (file, title, label)
    fun queue(): Pair<KodiState, List<JSONObject>> {
        val state = state()
        val reply = call("Playlist.GetItems", playlist().put("properties", JSONArray(listOf("title", "file")))) as? JSONObject
        val items = reply?.optJSONArray("items") ?: JSONArray()
        return state to List(items.length()) { items.getJSONObject(it) }
    }

    // Un video partito fuori dalla coda (dal telecomando, da un'altra app o senza coda) non è nella playlist:
    // lo si legge a parte, così la schermata dice comunque cosa sta andando. null se non ce n'è
    fun playingOutside(state: KodiState): JSONObject? {
        if (state.playerId == null || state.fromQueue) return null
        val properties = JSONArray(listOf("title", "file"))
        return (call("Player.GetItem", JSONObject().put("playerid", state.playerId).put("properties", properties)) as? JSONObject)
            ?.optJSONObject("item")
    }

    // Se la coda sta andando si salta lì, altrimenti si fa partire la coda da quel video
    fun playFrom(state: KodiState, index: Int) {
        if (state.fromQueue) call("Player.GoTo", JSONObject().put("playerid", state.playerId).put("to", index))
        else call("Player.Open", JSONObject().put("item", playlist().put("position", index)))
    }

    fun remove(index: Int) {
        call("Playlist.Remove", playlist().put("position", index))
    }

    // Toglie tutto tranne il video in corso (current, -1 se nessuno): niente Playlist.Clear, che lo staccherebbe dalla coda
    fun clearQueue(current: Int) {
        val total = (call("Playlist.GetItems", playlist()) as? JSONObject)?.optJSONObject("limits")?.optInt("total") ?: 0
        // Dal fondo, così le posizioni ancora da togliere non si spostano
        // Kodi rifiuta (Invalid params) anche il video della sua posizione corrente quando è fermo, per esempio dopo un
        // video che non è partito (diario di Pippo, 2026-12-26): quello resta e si tolgono gli altri.
        for (i in total - 1 downTo 0) if (i != current) try { remove(i) } catch (e: KodiError) { }
    }

    // Telecomando: il video in corso in una volta sola (il telecomando lo rilegge ogni secondo) e i comandi.
    // I comandi sul video vogliono il playerId di NowPlaying; con Kodi fermo non si chiamano.
    fun nowPlaying(): NowPlaying {
        val app = call("Application.GetProperties", JSONObject().put("properties", JSONArray(listOf("volume", "muted")))) as? JSONObject
        val volume = app?.optInt("volume", 100) ?: 100
        val muted = app?.optBoolean("muted") ?: false
        val players = call("Player.GetActivePlayers") as? JSONArray ?: JSONArray()
        val player = (0 until players.length()).map { players.getJSONObject(it) }.firstOrNull { it.optString("type") == "video" }
            ?: return NowPlaying(null, "", "", 0, 0, false, emptyList(), -1, emptyList(), -1, false, volume, muted)
        val id = player.getInt("playerid")
        val properties = JSONArray(
            listOf("time", "totaltime", "speed", "audiostreams", "currentaudiostream", "subtitles", "currentsubtitle", "subtitleenabled")
        )
        val p = call("Player.GetProperties", JSONObject().put("playerid", id).put("properties", properties)) as JSONObject
        val item = (call("Player.GetItem", JSONObject().put("playerid", id).put("properties", JSONArray(listOf("title", "file")))) as? JSONObject)
            ?.optJSONObject("item") ?: JSONObject()
        val audio = tracks(p.optJSONArray("audiostreams"))
        val subtitles = tracks(p.optJSONArray("subtitles"))
        return NowPlaying(
            playerId = id,
            title = item.optString("title").ifBlank { item.optString("label") },
            file = item.optString("file"),
            time = seconds(p.optJSONObject("time")),
            total = seconds(p.optJSONObject("totaltime")),
            paused = p.optInt("speed", 1) == 0,
            audio = audio,
            currentAudio = audio.indexOfFirst { it.index == p.optJSONObject("currentaudiostream")?.optInt("index", -1) },
            subtitles = subtitles,
            currentSubtitle = subtitles.indexOfFirst { it.index == p.optJSONObject("currentsubtitle")?.optInt("index", -1) },
            subtitlesOn = p.optBoolean("subtitleenabled"),
            volume = volume,
            muted = muted,
        )
    }

    private fun tracks(array: JSONArray?): List<Track> = List(array?.length() ?: 0) {
        val t = array!!.getJSONObject(it)
        Track(t.optInt("index", it), t.optString("language"), t.optString("name"))
    }

    private fun player(id: Int) = JSONObject().put("playerid", id)

    fun playPause(id: Int) {
        call("Player.PlayPause", player(id))
    }

    fun stop(id: Int) {
        call("Player.Stop", player(id))
    }

    // Al secondo esatto (barra di avanzamento, "Vai al minuto")
    fun seekTo(id: Int, seconds: Long) {
        val s = seconds.coerceAtLeast(0)
        val time = JSONObject().put("hours", s / 3600).put("minutes", s / 60 % 60).put("seconds", s % 60).put("milliseconds", 0)
        call("Player.Seek", player(id).put("value", JSONObject().put("time", time)))
    }

    // Salto relativo, indietro se negativo: sempre di quanto dice il pulsante, non dei passi di Kodi (su/giù = 10 minuti)
    fun skip(id: Int, seconds: Int) {
        call("Player.Seek", player(id).put("value", JSONObject().put("seconds", seconds)))
    }

    // Video dopo o prima nella coda (la playlist video di Kodi)
    fun next(id: Int) {
        call("Player.GoTo", player(id).put("to", "next"))
    }

    fun previous(id: Int) {
        call("Player.GoTo", player(id).put("to", "previous"))
    }

    // 1.0 = normale. Kodi accetta solo da 0,8 a 1,5, e con alcuni video la rifiuta: lì arriva un KodiError
    fun setTempo(id: Int, tempo: Double) {
        call("Player.SetTempo", player(id).put("tempo", tempo))
    }

    fun volume(up: Boolean) {
        call("Application.SetVolume", JSONObject().put("volume", if (up) "increment" else "decrement"))
    }

    fun toggleMute() {
        call("Application.SetMute", JSONObject().put("mute", "toggle"))
    }

    fun setAudio(id: Int, track: Track) {
        call("Player.SetAudioStream", player(id).put("stream", track.index))
    }

    // track null: sottotitoli spenti
    fun setSubtitle(id: Int, track: Track?) {
        if (track == null) call("Player.SetSubtitle", player(id).put("subtitle", "off"))
        else call("Player.SetSubtitle", player(id).put("subtitle", track.index).put("enable", true))
    }

    // La ricerca dei sottotitoli di Kodi sulla TV: serve un add-on di sottotitoli (es. OpenSubtitles) installato in Kodi
    fun openSubtitleSearch() {
        call("GUI.ActivateWindow", JSONObject().put("window", "subtitlesearch"))
    }

    // Tasti del telecomando di Kodi: Up, Down, Left, Right, Select, Back, Home, ContextMenu, Info
    fun press(key: String) {
        call("Input.$key")
    }

    // "Riprendi su Kodi" (Continua a guardare): appena il video file è partito ed è lungo quanto basta, si va al
    // secondo dove ci si era fermati. Si aspetta fino a tries volte, wait ms tra una e l'altra: sulla Fire TV un video
    // HLS impiega anche 30 secondi ad aprirsi. Mai una seconda apertura, solo Player.Seek.
    // 2.2.5 (prova di Pippo: ripartiva da capo anche con la 2.2.4): Kodi accetta il salto anche mentre sta ancora
    // aprendo il video e poi parte da 0 lo stesso. Per questo si salta solo quando il tempo corre già, poi si controlla
    // che Kodi sia davvero arrivato e, se no, si risalta (dopo seekPause giri, perché il salto sulla Fire TV è lento).
    // null se è arrivato al punto, se no il motivo, così l'app può dirlo
    fun resumeAt(file: String, seconds: Long, tries: Int = 120, wait: Long = 1000, seekPause: Int = 8, seeks: Int = 4): String? {
        var done = 0
        var lastSeek = -seekPause
        var lastError: String? = null
        var seen = false
        for (i in 0 until tries) {
            // Mentre apre il video Kodi può rispondere con un errore o non rispondere: si riprova al giro dopo
            val playing = try {
                nowPlaying()
            } catch (e: KodiError) {
                lastError = e.message
                null
            } catch (e: IOException) {
                null
            }
            val id = playing?.playerId
            if (playing != null && id != null && queueKey(playing.file) == queueKey(file)) {
                seen = true
                when {
                    // Arrivato (un po' di margine: il salto va al pezzo di video più vicino)
                    done > 0 && playing.time >= seconds - 20 -> return null
                    // Ancora in apertura: durata non nota o tempo fermo a 0
                    playing.total <= seconds || playing.time < 1 -> Unit
                    i - lastSeek < seekPause -> Unit
                    done >= seeks -> return tr("Kodi non è andato al punto dopo $done salti (è a ${playing.time} s)", "Kodi didn't jump to the spot after $done tries (it's at ${playing.time} s)")
                    else -> try {
                        seekTo(id, seconds)
                        done++
                        lastSeek = i
                    } catch (e: KodiError) {
                        lastError = e.message
                    } catch (e: IOException) {
                        Unit
                    }
                }
            }
            Thread.sleep(wait)
        }
        val reason = when {
            done > 0 -> tr("Kodi non è andato al punto", "Kodi didn't jump to the spot")
            seen -> tr("il video su Kodi non è partito in tempo", "the video on Kodi didn't start in time")
            else -> tr("Kodi non ha mostrato il video in riproduzione", "Kodi never showed the video playing")
        }
        return reason + (lastError?.let { " ($it)" } ?: "")
    }

    // Il punto che Kodi ha salvato per un video già riprodotto (posizione e durata in secondi) e se l'ha visto tutto.
    // Serve quando l'app era chiusa mentre l'episodio andava. null se Kodi non lo conosce
    fun savedPoint(file: String): Triple<Long, Long, Boolean>? {
        val params = JSONObject().put("file", file).put("media", "video").put("properties", JSONArray(listOf("resume", "playcount")))
        val details = (call("Files.GetFileDetails", params) as? JSONObject)?.optJSONObject("filedetails") ?: return null
        val resume = details.optJSONObject("resume")
        return Triple(resume?.optDouble("position", 0.0)?.toLong() ?: 0, resume?.optDouble("total", 0.0)?.toLong() ?: 0, details.optInt("playcount") > 0)
    }

    // Testo nel campo che Kodi ha aperto (la ricerca, un nome): con done Kodi lo conferma come con OK
    fun sendText(text: String) {
        call("Input.SendText", JSONObject().put("text", text).put("done", true))
    }
}
