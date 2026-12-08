package com.cardialer.app

import android.app.Application
import com.cardialer.app.call.CallNotifier
import com.cardialer.telephony.fyt.FytToolkit
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CarDialerApp : Application() {
    @Inject lateinit var callNotifier: CallNotifier
    @Inject lateinit var fytToolkit: FytToolkit

    override fun onCreate() {
        super.onCreate()
        callNotifier.start()
        // Sulle autoradio FYT (ATOTO…) ci si collega subito al modulo Bluetooth.
        fytToolkit.connect()
    }
}
