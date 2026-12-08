package com.cardialer.app.ui.common

import android.content.Context
import com.cardialer.core.data.CallController
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CallControllerEntryPoint {
    fun callController(): CallController
}

/** Avvia una chiamata sul canale scelto nelle impostazioni (Bluetooth, SIM o dialer di sistema). */
fun placeCall(context: Context, number: String) {
    if (number.isBlank()) return
    EntryPointAccessors.fromApplication(context.applicationContext, CallControllerEntryPoint::class.java)
        .callController()
        .dial(number)
}
