package com.cardialer.telephony.aosp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/** Riconosce gli account di chiamata di Android: SIM dell'autoradio o telefono Bluetooth (HFP client). */
object PhoneAccounts {
    /** Pacchetto dello stack Bluetooth di AOSP, che registra l'account del telefono collegato. */
    private const val BLUETOOTH_PACKAGE = "com.android.bluetooth"

    fun isBluetooth(handle: PhoneAccountHandle?): Boolean =
        handle?.componentName?.packageName == BLUETOOTH_PACKAGE

    @SuppressLint("MissingPermission")
    private fun accounts(context: Context): List<Pair<PhoneAccountHandle, PhoneAccount?>> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val telecom = context.getSystemService(TelecomManager::class.java) ?: return emptyList()
        return runCatching { telecom.callCapablePhoneAccounts.map { it to telecom.getPhoneAccount(it) } }.getOrDefault(emptyList())
    }

    fun bluetooth(context: Context): PhoneAccountHandle? =
        accounts(context).firstOrNull { isBluetooth(it.first) }?.first

    fun sim(context: Context): PhoneAccountHandle? =
        accounts(context).firstOrNull { (handle, account) ->
            !isBluetooth(handle) && account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true
        }?.first

    fun describe(context: Context): List<String> = accounts(context).map { (handle, account) ->
        "${account?.label ?: "?"} · ${handle.componentName.packageName}" +
            if (account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true) " · SIM" else ""
    }
}
