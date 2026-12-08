package com.cardialer.telephony.aosp

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallRoute
import com.cardialer.core.model.CallState
import com.cardialer.telephony.api.BackendId
import com.cardialer.telephony.api.CallBackend
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Ultima risorsa: apre il dialer di sistema col numero già composto. */
class SystemDialerBackend(private val context: Context) : CallBackend {
    override val id = BackendId.SYSTEM_DIALER
    override val route = CallRoute.BLUETOOTH_PHONE
    override val callState: StateFlow<CallState> = MutableStateFlow(CallState.Idle)
    override val callEnds: SharedFlow<CallEnd> = MutableSharedFlow()
    override val observesCalls = false

    override fun isAvailable() =
        Intent(Intent.ACTION_DIAL, Uri.parse("tel:1")).resolveActivity(context.packageManager) != null

    override suspend fun dial(number: String): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    override suspend fun answer() = Unit
    override suspend fun reject() = Unit
    override suspend fun hangup() = Unit
}
