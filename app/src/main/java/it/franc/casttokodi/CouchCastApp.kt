package it.franc.casttokodi

import android.app.Application

// Parte prima di Activity, servizio, widget e riquadro: il diario degli errori (ErrorLog) vede anche le chiusure
// improvvise che succedono fuori dall'Activity
class CouchCastApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLog.install(filesDir)
    }
}
