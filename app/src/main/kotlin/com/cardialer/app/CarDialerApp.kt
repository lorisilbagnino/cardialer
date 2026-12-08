package com.cardialer.app

import android.app.Application
import com.cardialer.app.call.CallNotifier
import com.cardialer.app.call.CallOverlay
import com.cardialer.app.call.CallAssistant
import com.cardialer.app.widget.WidgetUpdater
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

    override fun onCreate() {
        super.onCreate()
        callNotifier.start()
        callOverlay.start()
        callAssistant.start()
        widgetUpdater.start()
        // Sulle autoradio FYT (ATOTO…) ci si collega subito al modulo Bluetooth.
        fytToolkit.connect()
    }
}
