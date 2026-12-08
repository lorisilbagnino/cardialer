package com.cardialer.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cardialer.app.update.AppUpdater
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/**
 * Solo debug: installa files/update.apk (cartella interna) con lo stesso codice
 * degli aggiornamenti, per provare installer e conferma senza GitHub.
 *   adb exec-in run-as com.cardialer.app sh -c "cat > files/update.apk" < app.apk
 *   adb shell am broadcast -n com.cardialer.app/.debug.InstallLocalReceiver
 */
@AndroidEntryPoint
class InstallLocalReceiver : BroadcastReceiver() {
    @Inject lateinit var updater: AppUpdater

    override fun onReceive(context: Context, intent: Intent) {
        val source = File(context.filesDir, "update.apk")
        if (!source.exists()) return
        val target = File(context.cacheDir, "updates").apply { mkdirs() }.resolve("update.apk")
        source.copyTo(target, overwrite = true)
        updater.installLocal(target)
    }
}
