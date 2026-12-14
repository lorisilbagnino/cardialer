package com.cardialer.app.ui.theme

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.cardialer.core.model.SunPosition
import kotlinx.coroutines.delay
import java.util.TimeZone

/**
 * Posizione per calcolare alba e tramonto: l'ultima nota ad Android (GPS dell'autoradio), salvata
 * per quando non c'è; senza permesso o posizione si stima dal fuso orario.
 */
object SunLocation {
    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun get(context: Context): Pair<Double, Double> {
        val prefs = context.getSharedPreferences("sun", Context.MODE_PRIVATE)
        if (hasPermission(context)) {
            val lm = context.getSystemService(LocationManager::class.java)
            val best = runCatching {
                lm?.getProviders(false).orEmpty()
                    .mapNotNull { runCatching { lm?.getLastKnownLocation(it) }.getOrNull() }
                    .maxByOrNull { it.time }
            }.getOrNull()
            if (best != null) {
                prefs.edit().putFloat("lat", best.latitude.toFloat()).putFloat("lon", best.longitude.toFloat()).apply()
                return best.latitude to best.longitude
            }
        }
        if (prefs.contains("lat")) return prefs.getFloat("lat", 0f).toDouble() to prefs.getFloat("lon", 0f).toDouble()
        // Stima: longitudine dal fuso (15° per ora), latitudine media europea.
        val offsetHours = TimeZone.getDefault().rawOffset / 3_600_000.0
        return 45.0 to offsetHours * 15
    }
}

/** `true` tra il tramonto e l'alba; si ricalcola ogni minuto. */
@Composable
fun rememberSunNight(): Boolean {
    val context = LocalContext.current.applicationContext
    val night by produceState(initialValue = isNightNow(context)) {
        while (true) {
            value = isNightNow(context)
            delay(60_000)
        }
    }
    return night
}

fun isNightNow(context: Context): Boolean {
    val (lat, lon) = SunLocation.get(context)
    return SunPosition.isNight(lat, lon, System.currentTimeMillis())
}
