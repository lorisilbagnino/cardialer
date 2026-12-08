package com.cardialer.app.call

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.cardialer.telephony.aosp.TelecomCalls

/**
 * Collegato da Android quando l'app è il telefono predefinito: riceve le chiamate (SIM e, sulle
 * autoradio AOSP, Bluetooth) e le passa a [TelecomCalls]. Schermata e notifica sono gestite da
 * [CallNotifier], uguali per tutti i canali.
 */
class CarInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        TelecomCalls.onServiceBound(this)
    }

    override fun onDestroy() {
        TelecomCalls.onServiceUnbound()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) = TelecomCalls.onCallAdded(call)

    override fun onCallRemoved(call: Call) = TelecomCalls.onCallRemoved(call)

    @Deprecated("Deprecated in API 34")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) = TelecomCalls.onAudioStateChanged(audioState)
}
