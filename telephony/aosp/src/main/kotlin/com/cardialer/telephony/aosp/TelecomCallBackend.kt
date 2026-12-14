package com.cardialer.telephony.aosp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn

/** Chiamate tramite Android (Telecom) su un account preciso: la SIM o il telefono Bluetooth. */
abstract class TelecomCallBackend(
    protected val context: Context,
    final override val route: CallRoute,
) : CallBackend {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val telecom = context.getSystemService(TelecomManager::class.java)

    override val callState: StateFlow<CallState> = TelecomCalls.states
        .map { list -> list.firstOrNull { it.route == route } ?: CallState.Idle }
        .stateIn(scope, SharingStarted.Eagerly, CallState.Idle)

    override val callEnds: SharedFlow<CallEnd> = TelecomCalls.ends
        .filter { it.first == route }
        .map { it.second }
        .shareIn(scope, SharingStarted.Eagerly)

    /** Lo stato si vede solo se l'app è il telefono predefinito (InCallService collegato). */
    override val observesCalls: Boolean get() = isDefaultDialer()

    fun isDefaultDialer(): Boolean = telecom?.defaultDialerPackage == context.packageName

    protected abstract fun account(): PhoneAccountHandle?

    @SuppressLint("MissingPermission")
    override suspend fun dial(number: String): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val extras = Bundle()
        account()?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return runCatching { telecom?.placeCall(Uri.fromParts("tel", number, null), extras) }.isSuccess
    }

    override suspend fun answer() {
        TelecomCalls.answer()
    }

    override suspend fun selectAccount(key: String) {
        TelecomCalls.selectAccount(key)
    }

    override suspend fun reject() {
        TelecomCalls.reject()
    }

    override suspend fun hangup() = TelecomCalls.hangup()
    override suspend fun setHold(onHold: Boolean) = TelecomCalls.setHold(onHold)
    override suspend fun sendDtmf(digit: Char) = TelecomCalls.sendDtmf(digit)
    override suspend fun setMuted(muted: Boolean) = TelecomCalls.setMuted(muted)
}

/** SIM inserita nell'autoradio. */
class SimCallBackend(context: Context) : TelecomCallBackend(context, CallRoute.SIM) {
    override val id = BackendId.TELECOM_SIM
    override fun account() = PhoneAccounts.sim(context)
    /**
     * Con due SIM lo stato "pronta" di TelephonyManager riguarda solo lo slot predefinito:
     * conta che Android abbia almeno una SIM in grado di chiamare.
     */
    override fun isAvailable(): Boolean {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return false
        if (PhoneAccounts.sims(context).isNotEmpty()) return true
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return false
        return tm.simState == TelephonyManager.SIM_STATE_READY
    }
}

/** Telefono collegato tramite lo stack Bluetooth di Android (HFP client, autoradio AOSP). */
class HfpCallBackend(context: Context) : TelecomCallBackend(context, CallRoute.BLUETOOTH_PHONE) {
    override val id = BackendId.TELECOM_BLUETOOTH
    override fun account() = PhoneAccounts.bluetooth(context)
    override fun isAvailable() = account() != null
}
