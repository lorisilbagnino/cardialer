package com.cardialer.telephony.fyt

import android.content.Context
import com.cardialer.core.model.Contact
import com.cardialer.core.model.ContactText
import com.cardialer.core.model.DataSource
import com.cardialer.core.model.PhoneNumber
import com.cardialer.core.model.PhoneNumberType
import com.cardialer.telephony.api.ContactSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rubrica del telefono scaricata dal modulo Bluetooth FYT (SPERIMENTALE: formato dedotto dai
 * log). Le voci arrivano una alla volta durante il download e vengono salvate in un file, così
 * restano disponibili anche prima che il telefono si ricolleghi.
 */
@Singleton
class FytContactSource @Inject constructor(
    @ApplicationContext context: Context,
    private val toolkit: FytToolkit,
) : ContactSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cacheFile = File(context.filesDir, "fyt_phonebook.tsv")
    private val _contacts = MutableStateFlow(load())
    override val contacts: Flow<List<Contact>> = _contacts.asStateFlow()

    private val pending = mutableListOf<Pair<String, String>>()
    private var downloading = false

    init {
        scope.launch {
            toolkit.updates.collect { u ->
                if (u.module != FytProtocol.MODULE_BT) return@collect
                when (u.code) {
                    FytProtocol.U_PHONEBOOK_STATUS -> onStatus(u.int() ?: 0)
                    FytProtocol.U_PHONEBOOK_ENTRY -> onEntry(u.strings?.filterNotNull().orEmpty())
                }
            }
        }
    }

    override fun isAvailable() = toolkit.isPresent

    override fun refresh() {
        if (toolkit.isPresent) toolkit.cmd(FytProtocol.C_DOWNLOAD_PHONEBOOK)
    }

    private fun onStatus(status: Int) {
        if (status == FytProtocol.PHONEBOOK_DOWNLOADING) {
            downloading = true
            pending.clear()
        } else if (downloading) {
            downloading = false
            if (pending.isNotEmpty()) {
                save(pending)
                _contacts.value = build(pending)
            }
        }
    }

    private fun onEntry(strings: List<String>) {
        // La stringa composta soprattutto da cifre è il numero, l'altra il nome.
        val number = strings.firstOrNull { s -> s.count(Char::isDigit) >= 3 && s.count(Char::isLetter) == 0 } ?: return
        val name = strings.firstOrNull { it != number && it.isNotBlank() } ?: number
        pending += name to number
    }

    private fun build(entries: List<Pair<String, String>>): List<Contact> =
        entries.groupBy { ContactText.key(it.first) }.values.map { group ->
            Contact(
                id = "fyt:" + group.first().first,
                displayName = group.first().first,
                numbers = group.map { PhoneNumber(it.second, PhoneNumberType.OTHER) },
                source = DataSource.BLUETOOTH_PHONE,
            )
        }

    private fun save(entries: List<Pair<String, String>>) {
        runCatching { cacheFile.writeText(entries.joinToString("\n") { "${it.first.replace('\t', ' ')}\t${it.second}" }) }
    }

    private fun load(): List<Contact> = runCatching {
        if (!cacheFile.exists()) return@runCatching emptyList()
        build(cacheFile.readLines().mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } })
    }.getOrDefault(emptyList())
}
