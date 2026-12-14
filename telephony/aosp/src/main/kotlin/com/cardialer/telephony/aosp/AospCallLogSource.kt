package com.cardialer.telephony.aosp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import androidx.core.content.ContextCompat
import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.DataSource
import com.cardialer.telephony.api.CallLogSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registro chiamate di Android. Contiene le chiamate fatte con la SIM e, sulle autoradio con
 * stack Bluetooth AOSP, quelle del telefono (scaricate via PBAP o registrate durante l'HFP).
 */
@Singleton
class AospCallLogSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : CallLogSource {
    private val refreshTrigger = MutableStateFlow(0)

    @OptIn(FlowPreview::class)
    override val entries: Flow<List<CallLogEntry>> =
        merge(changes(), refreshTrigger.map { })
            .debounce(300)
            .conflate()
            .map { query() }
            .flowOn(Dispatchers.IO)

    override fun refresh() {
        refreshTrigger.value++
    }

    private fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    private fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        // Senza permesso Android rifiuta l'osservatore: si aspetta che l'utente lo conceda.
        while (!hasPermission() || runCatching { context.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer) }.isFailure) {
            delay(PERMISSION_POLL_MS)
        }
        trySend(Unit)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    private fun query(): List<CallLogEntry> {
        if (!hasPermission()) return emptyList()
        val projection = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE,
            CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
        )
        val cursor = runCatching {
            context.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC LIMIT $MAX_ENTRIES")
        }.getOrNull() ?: return emptyList()
        return cursor.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val component = c.getString(6).orEmpty()
                    val bluetooth = component.contains("bluetooth", ignoreCase = true)
                    add(
                        CallLogEntry(
                            id = c.getLong(0).toString(),
                            number = c.getString(1).orEmpty(),
                            name = c.getString(2)?.takeIf { it.isNotBlank() },
                            direction = when (c.getInt(3)) {
                                CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> CallDirection.INCOMING
                                CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                                CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallDirection.REJECTED
                                else -> CallDirection.MISSED
                            },
                            timestampMillis = c.getLong(4),
                            durationSeconds = c.getLong(5),
                            source = if (bluetooth) DataSource.BLUETOOTH_PHONE else DataSource.DEVICE,
                            viaSim = !bluetooth && isTelephony(component),
                        ),
                    )
                }
            }
        }
    }

    private companion object {
        /** Account della SIM: com.android.phone/…TelephonyConnectionService (o simili dei produttori). */
        fun isTelephony(component: String) =
            component.startsWith("com.android.phone/") || component.contains("TelephonyConnectionService", ignoreCase = true)

        const val PERMISSION_POLL_MS = 2_000L
        const val MAX_ENTRIES = 500
    }
}
