package it.franc.casttokodi

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.CookieManager
import android.webkit.WebSettings
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

// Notifica "È uscito l'episodio N" (#175): una volta al giorno, solo col Wi-Fi, chiede ai siti se è uscito l'episodio
// dopo quello a cui si è in Continua a guardare (cosa chiedere e cosa dire in NewEpisodes.kt). Una richiesta HTTP per
// serie, con il browser e i cookie del WebView dell'app (Cloudflare già passato); niente WebView, quindi niente
// player: "Manda a Kodi" della notifica apre l'app, che lo manda come "Riprendi su Kodi".
const val ACTION_NEW_EPISODE = "it.franc.casttokodi.NEW_EPISODE"
const val EXTRA_NUMBER = "number"
const val EXTRA_PATH = "path"
const val EXTRA_SEND = "send"

class NewEpisodeJob : JobService() {

    companion object {
        private const val JOB = 175
        private const val CHANNEL = "episodi-nuovi" // non tradurre: id del canale

        fun generalOn(context: Context) = KodiAccess.prefs(context).getBoolean("newEpisodes", NEW_EPISODES_DEFAULT)

        // Acceso per qualcosa: in Impostazioni o almeno per una serie
        fun wanted(context: Context): Boolean {
            val general = generalOn(context)
            return KodiAccess.shows(KodiAccess.prefs(context)).any { newEpisodesOn(it, general) }
        }

        fun allowed(context: Context) =
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
                context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

        // Dall'Activity all'avvio e a ogni cambio di scelta: un controllo al giorno finché serve
        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (!wanted(context)) return scheduler.cancel(JOB)
            if (scheduler.getPendingJob(JOB) != null) return
            scheduler.schedule(JobInfo.Builder(JOB, ComponentName(context, NewEpisodeJob::class.java))
                .setPeriodic(NEW_EPISODES_EVERY, NEW_EPISODES_FLEX)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build())
        }

        fun cancelNotification(context: Context, key: String) {
            context.getSystemService(NotificationManager::class.java)?.cancel(key, JOB)
        }
    }

    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            try {
                check()
            } catch (e: Exception) {
                ErrorLog.record(tr("Controllo degli episodi nuovi non riuscito", "New episode check failed"), e.toString(), e)
            }
            jobFinished(params, false)
        }
        return true
    }

    // Fermato da Android (Wi-Fi perso): si riprova al prossimo giro
    override fun onStopJob(params: JobParameters): Boolean = false

    private fun check() {
        KodiAccess.useLanguage(this)
        val prefs = KodiAccess.prefs(this)
        val shows = KodiAccess.shows(prefs)
        val hosts = JSONObject(prefs.getString("siteHosts", "{}") ?: "{}").let { json -> json.keys().asSequence().associateWith { json.getString(it) } }
        val waits = waitsFromJson(prefs.getString("episodeWaits", null)).toMutableMap()
        val agent = runCatching { WebSettings.getDefaultUserAgent(this) }.getOrNull()
        val cookies = runCatching { CookieManager.getInstance() }.getOrNull()
        val kodi = !prefs.getString("host", "").isNullOrBlank()
        for (item in episodeChecks(shows, hosts, generalOn(this))) {
            val (status, body) = get(item.url, agent, cookies?.getCookie(item.url), item.source == EpisodeSource.VIXCLOUD_LIST)
            val answer = when (item.source) {
                EpisodeSource.VIXCLOUD_LIST -> vixCloudListAnswer(item, status, body)
                EpisodeSource.EPISODE_PAGE -> episodePageAnswer(item, status)
            }
            // #174: la pagina della serie risponde ma senza il player, il sito è cambiato
            answer.problem?.let { ErrorLog.record(tr("Episodi nuovi: ${item.title}, pagina senza elenco degli episodi", "New episodes: ${item.title}, page without the episode list"), "${item.url} ($it)") }
            val (wait, notify) = afterCheck(waits[item.key], item, answer)
            if (wait == null) waits.remove(item.key) else waits[item.key] = wait
            if (notify && answer.found != null && allowed(this)) notifyEpisode(item, answer.found, kodi)
        }
        prefs.edit().putString("episodeWaits", waitsToJson(waits, shows)).apply()
    }

    // Stato HTTP e, se serve, la pagina (al massimo 4 MB). 0 se il sito non risponde
    private fun get(url: String, agent: String?, cookie: String?, body: Boolean): Pair<Int, String?> = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10000
        conn.readTimeout = 20000
        agent?.let { conn.setRequestProperty("User-Agent", it) }
        cookie?.let { conn.setRequestProperty("Cookie", it) }
        conn.setRequestProperty("Accept", "text/html")
        val status = conn.responseCode
        val text = if (body && status == 200) conn.inputStream.use { input ->
            val bytes = input.readNBytes(4 * 1024 * 1024)
            String(bytes, Charsets.UTF_8)
        } else null
        conn.disconnect()
        status to text
    } catch (e: Exception) {
        0 to null
    }

    private fun notifyEpisode(item: EpisodeCheck, episode: Episode, kodi: Boolean) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Episodi nuovi", "New episodes"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = tr("Quando esce l'episodio dopo di una serie di Continua a guardare", "When the next episode of a Keep watching series comes out")
            })
        val number = episode.number ?: return
        fun open(send: Boolean): PendingIntent {
            val intent = Intent(this, MainActivity::class.java).setAction(ACTION_NEW_EPISODE)
                .putExtra(EXTRA_SHOW, item.key).putExtra(EXTRA_NUMBER, number).putExtra(EXTRA_PATH, episode.path).putExtra(EXTRA_SEND, send)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(this, item.key.hashCode() * 2 + if (send) 1 else 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notifications)
            .setContentTitle(newEpisodeTitle(number))
            .setContentText(item.title)
            .setContentIntent(open(send = false))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
        if (kodi) builder.addAction(Notification.Action.Builder(null, tr("Manda a Kodi", "Send to Kodi"), open(send = true)).build())
        builder.addAction(Notification.Action.Builder(null, tr("Apri", "Open"), open(send = false)).build())
        manager.notify(item.key, JOB, builder.build())
    }
}
