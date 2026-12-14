package com.cardialer.app.ui.settings

import android.content.Context
import android.telecom.TelecomManager
import androidx.lifecycle.ViewModel
import com.cardialer.core.data.CallController
import com.cardialer.telephony.api.AudioControl
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.aosp.PhoneAccounts
import com.cardialer.telephony.fyt.FytProtocol
import com.cardialer.telephony.fyt.FytToolkit
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class ChannelStatus(val id: BackendId, val available: Boolean, val inUse: Boolean)

/** Stato del dispositivo per le impostazioni: canali di chiamata, telefono predefinito, FYT. */
@HiltViewModel
class DeviceStatusViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: CallController,
    val fyt: FytToolkit,
    private val fytSync: com.cardialer.telephony.fyt.FytPhoneSync,
    val audio: AudioControl,
) : ViewModel() {

    fun isDefaultDialer(): Boolean =
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == context.packageName

    fun channels(): List<ChannelStatus> {
        val available = controller.availableBackends().toSet()
        val inUse = controller.resolveBackend().id
        return listOf(BackendId.FYT, BackendId.TELECOM_BLUETOOTH, BackendId.TELECOM_SIM, BackendId.SYSTEM_DIALER)
            .map { ChannelStatus(it, it in available, it == inUse) }
    }

    fun phoneAccounts(): List<String> = PhoneAccounts.describe(context)

    fun downloadFytPhonebook() = fytSync.refresh()

    /** Riepilogo dell'ultimo download, in testa al registro inviato. */
    fun fytSyncReport(): String = fytSync.report()
}
