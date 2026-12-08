package com.cardialer.app.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager

data class DeviceInfo(
    val model: String,
    val android: String,
    val hasTelephony: Boolean,
    val simState: String?,
    val hasBluetooth: Boolean,
)

fun readDeviceInfo(context: Context): DeviceInfo {
    val pm = context.packageManager
    val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val simState = if (hasTelephony) {
        when (context.getSystemService(TelephonyManager::class.java)?.simState) {
            TelephonyManager.SIM_STATE_READY -> "SIM ready"
            TelephonyManager.SIM_STATE_ABSENT -> "no SIM"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN"
            null -> null
            else -> "SIM not ready"
        }
    } else null
    return DeviceInfo(
        model = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.HARDWARE})",
        android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        hasTelephony = hasTelephony,
        simState = simState,
        hasBluetooth = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH),
    )
}
