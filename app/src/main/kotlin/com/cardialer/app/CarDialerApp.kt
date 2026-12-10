package com.cardialer.app

import android.app.Application
import android.content.Context
import com.cardialer.app.crash.CrashReporter
import com.cardialer.app.call.CallNotifier
import com.cardialer.app.call.CallOverlay
import com.cardialer.app.call.CallRinger
import com.cardialer.app.update.AppUpdater
import com.cardialer.app.call.CallAssistant
import com.cardialer.app.widget.WidgetUpdater
import com.cardialer.app.service.AlwaysOn
import com.cardialer.telephony.fyt.FytToolkit
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CarDialerApp : Application() {
    @Inject lateinit var callNotifier: CallNotifier
    @Inject lateinit var fytToolkit: FytToolkit
    @Inject lateinit var callOverlay: CallOverlay
    @Inject lateinit var callAssistant: CallAssistant
    @Inject lateinit var widgetUpdater: WidgetUpdater
    @Inject lateinit var alwaysOn: AlwaysOn
    @Inject lateinit var callRinger: CallRinger
    @Inject lateinit var updater: AppUpdater

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (!CrashReporter.isCrashProcess()) CrashReporter.install(base)
    }

    override fun onCreate() {
        // Il processo della schermata d'errore non avvia nulla (né Hilt): deve funzionare
        // anche quando è proprio l'avvio dell'app a fallire.
        if (CrashReporter.isCrashProcess()) return
        super.onCreate()
        // Solo debug: `run-as com.cardialer.app touch files/crash_on_start` simula un crash all'avvio.
        if (BuildConfig.DEBUG && java.io.File(filesDir, "crash_on_start").exists()) {
            error("Crash di prova all'avvio")
        }
        callNotifier.start()
        callOverlay.start()
        callAssistant.start()
        widgetUpdater.start()
        alwaysOn.start()
        callRinger.start()
        updater.startPeriodic()
        // Sulle autoradio FYT (ATOTO…) ci si collega subito al modulo Bluetooth.
        fytToolkit.connect()
    }
}
