package com.cardialer.telephony.fyt

import android.content.Context
import com.cardialer.core.model.CallLogEntry
import com.cardialer.telephony.api.CallLogSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registro chiamate sulle autoradio FYT: quello del telefono, che il modulo Bluetooth scarica
 * dopo la rubrica, più le chiamate passate dall'app (così il registro è giusto anche prima del
 * download). Il registro di Android su queste unità non contiene le chiamate del telefono.
 */
@Singleton
class FytCallLogSource @Inject constructor(
    @ApplicationContext context: Context,
    private val toolkit: FytToolkit,
    calls: FytCallBackend,
) : CallLogSource {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val phoneFile = File(context.filesDir, "fyt_calllog_phone.tsv")
    private val ownFile = File(context.filesDir, "fyt_calllog_own.tsv")

    private val phone = MutableStateFlow(load(phoneFile))
    private val own = MutableStateFlow(load(ownFile))

    override val entries: Flow<List<CallLogEntry>> = combine(phone, own) { p, o -> FytCallLog.merge(p, o) }
    override val isBluetoothPhoneLog = true

    private val pending = mutableListOf<CallLogEntry>()
    private var downloading = false
    private var commitJob: Job? = null

    init {
        scope.launch {
            toolkit.updates.collect { u ->
                if (u.module != FytProtocol.MODULE_BT || toolkit.isReplay()) return@collect
                when (u.code) {
                    FytProtocol.U_PHONEBOOK_STATUS -> if (u.int() != FytProtocol.CALL_LOG_DOWNLOADING) commit()
                    FytProtocol.U_CALL_LOG_ENTRY -> onEntry(u.int(), u.strings?.filterNotNull().orEmpty())
                }
            }
        }
        scope.launch {
            calls.callEnds.collect { end ->
                val entry = FytCallLog.ownEntry(end, System.currentTimeMillis())
                own.value = (listOf(entry) + own.value).take(MAX_OWN)
                save(ownFile, own.value)
            }
        }
    }

    override fun isAvailable() = toolkit.isPresent

    /** Il modulo scarica il registro dopo la rubrica. */
    override fun refresh() {
        if (toolkit.isPresent) toolkit.cmd(FytProtocol.C_DOWNLOAD_PHONEBOOK)
    }

    private fun onEntry(type: Int?, strings: List<String>) {
        if (!downloading) {
            downloading = true
            pending.clear()
        }
        FytCallLog.phoneEntry(type, strings, pending.size)?.let { pending += it }
        commitJob?.cancel()
        commitJob = scope.launch {
            delay(IDLE_COMMIT_MS)
            commit()
        }
    }

    private fun commit() {
        if (!downloading) return
        downloading = false
        commitJob?.cancel()
        if (pending.isEmpty()) return
        val downloaded = pending.toList()
        phone.value = downloaded
        save(phoneFile, downloaded)
        // Le chiamate dell'app ormai presenti nel registro del telefono non servono più.
        val oldest = downloaded.minOf { it.timestampMillis }
        own.value = own.value.filter { it.timestampMillis >= oldest && FytCallLog.merge(downloaded, listOf(it)).size > downloaded.size }
        save(ownFile, own.value)
    }

    private fun save(file: File, entries: List<CallLogEntry>) {
        runCatching { file.writeText(FytCallLog.serialize(entries)) }
    }

    private fun load(file: File): List<CallLogEntry> =
        runCatching { if (file.exists()) FytCallLog.deserialize(file.readText()) else emptyList() }.getOrDefault(emptyList())

    private companion object {
        const val IDLE_COMMIT_MS = 4_000L
        const val MAX_OWN = 200
    }
}
