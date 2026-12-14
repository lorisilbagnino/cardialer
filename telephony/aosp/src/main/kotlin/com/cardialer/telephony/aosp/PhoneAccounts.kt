package com.cardialer.telephony.aosp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat

/** Una SIM: [key] stabile per salvarla nelle impostazioni, [label] da mostrare. */
data class SimLine(val key: String, val label: String, val handle: PhoneAccountHandle)

/** SIM scelta per le chiamate in uscita (`null` = come Android). */
object SimSelection {
    private const val PREFS = "telephony"
    private const val KEY = "sim_account"

    fun get(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    fun set(context: Context, key: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, key).apply()
    }
}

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

    /** SIM dell'autoradio (una o due), nell'ordine di Android. */
    fun sims(context: Context): List<SimLine> =
        accounts(context)
            .filter { (handle, account) -> !isBluetooth(handle) && account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true }
            .mapIndexed { i, (handle, account) -> SimLine(key(handle), simLabel(i, account?.label), handle) }

    /**
     * SIM per le chiamate: quella scelta nelle impostazioni, l'unica presente, oppure `null`
     * (Android usa la sua predefinita o chiede quale usare).
     */
    fun sim(context: Context): PhoneAccountHandle? {
        val sims = sims(context)
        val chosen = SimSelection.get(context)
        return sims.firstOrNull { it.key == chosen }?.handle ?: sims.singleOrNull()?.handle
    }

    fun key(handle: PhoneAccountHandle): String = handle.componentName.flattenToShortString() + "|" + handle.id

    fun simLabel(index: Int, carrier: CharSequence?): String =
        "SIM ${index + 1}" + (carrier?.toString()?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")

    /** Etichetta di un account qualsiasi (per la scelta della linea durante la chiamata). */
    @SuppressLint("MissingPermission")
    fun label(context: Context, handle: PhoneAccountHandle): String {
        val sims = sims(context)
        sims.firstOrNull { it.key == key(handle) }?.let { return it.label }
        val telecom = context.getSystemService(TelecomManager::class.java)
        return runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }.getOrNull() ?: handle.id
    }

    fun describe(context: Context): List<String> = accounts(context).map { (handle, account) ->
        "${account?.label ?: "?"} · ${handle.componentName.packageName}" +
            if (account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true) " · SIM" else ""
    }
}
