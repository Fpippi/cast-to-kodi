package it.franc.casttokodi

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import java.text.DateFormat
import java.util.Date

// #65: tiene vivo il telefono (CPU e Wi-Fi anche a schermo spento) finché LiveLink rinnova il link di un film su Kodi,
// con una notifica che dice come va: quante volte il link è stato rinnovato, quando, e quanti pezzi ha chiesto Kodi.
// Il rinnovo vero (WebView invisibile che riapre il player) lo fa l'Activity: qui solo notifica e lock.
class LinkKeeper : Service() {
    companion object {
        private const val CHANNEL = "live-link"
        private const val NOTIFICATION = 3
        private const val ACTION_STOP = "it.franc.casttokodi.STOP_LIVE_LINK"
        @Volatile var current: LiveLink? = null
            private set
        @Volatile private var title: String = ""

        fun start(context: Context, link: LiveLink, name: String) {
            current?.stop()
            current = link
            title = name
            runCatching { context.startForegroundService(Intent(context, LinkKeeper::class.java)) }
        }

        // A ogni rinnovo (o errore): rinfresca la notifica
        fun update(context: Context) {
            runCatching { context.startForegroundService(Intent(context, LinkKeeper::class.java)) }
        }

        fun end(context: Context, link: LiveLink) {
            if (current != link) return
            current = null
            context.stopService(Intent(context, LinkKeeper::class.java))
        }
    }

    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("WakelockTimeout")
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Film su Kodi dal telefono", "Movie on Kodi from the phone"), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "couchcast:live-link")?.apply { acquire() }
        @Suppress("DEPRECATION")
        wifi = getSystemService(WifiManager::class.java)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "couchcast:live-link")?.apply { acquire() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val link = current
        if (intent?.action == ACTION_STOP || link == null || !link.running) {
            link?.takeIf { intent?.action == ACTION_STOP }?.stop()
            current = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION, notification(link), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun notification(link: LiveLink): Notification {
        val time = DateFormat.getTimeInstance(DateFormat.SHORT)
        val text = liveLinkStatus(link.refreshes, time.format(Date(link.lastRefresh)), link.asked, link.lastError)
        val stop = PendingIntent.getService(this, 0, Intent(this, LinkKeeper::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(title.ifBlank { tr("Film su Kodi", "Movie on Kodi") })
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, tr("Ferma", "Stop"), stop).build())
            .build()
    }
}

// Il testo della notifica di LinkKeeper
fun liveLinkStatus(refreshes: Int, lastAt: String, asked: Int, error: String?): String = buildString {
    append(tr("Il telefono tiene vivo il link: lascialo acceso e sul Wi-Fi, lo schermo può spegnersi.",
        "The phone keeps the link alive: leave it on and on Wi-Fi, the screen can turn off."))
    append("\n")
    append(if (refreshes == 0) tr("Link non ancora rinnovato", "Link not renewed yet")
        else tr("Link rinnovato $refreshes volte, l'ultima alle $lastAt", "Link renewed $refreshes times, last at $lastAt"))
    append(tr(" · Kodi ha chiesto $asked pezzi", " · Kodi asked for $asked segments"))
    if (error != null) append("\n").append(tr("Ultimo rinnovo non riuscito: $error", "Last renewal failed: $error"))
}

// Lo stesso in breve, accanto al nome di Kodi nel player della tendina (KodiPlayer)
fun liveLinkShort(refreshes: Int, asked: Int): String =
    tr("link rinnovato $refreshes volte, $asked pezzi", "link renewed $refreshes times, $asked segments")
