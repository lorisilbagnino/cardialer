package com.cardialer.telephony.fyt

import com.cardialer.core.model.CallDirection
import com.cardialer.core.model.CallEnd
import com.cardialer.core.model.CallLogEntry
import com.cardialer.core.model.PhoneNumbers
import com.cardialer.core.model.DataSource
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

/** Conversioni del registro chiamate FYT (logica pura, provata dai test). */
object FytCallLog {
    /** Stessa chiamata vista dal telefono e registrata dall'app: orari entro questo margine. */
    const val SAME_CALL_WINDOW_MS = 2 * 60_000L

    /**
     * Tipo della voce [FytProtocol.U_CALL_LOG_ENTRY]. DA VERIFICARE sull'autoradio: si assume
     * 1/4 effettuata, 2/5 ricevuta, 3/6 persa.
     */
    fun direction(type: Int): CallDirection = when (type) {
        1, 4 -> CallDirection.OUTGOING
        3, 6 -> CallDirection.MISSED
        else -> CallDirection.INCOMING
    }

    /** Voce dal registro del telefono: [type] e strings [nome, numero, data]. */
    fun phoneEntry(type: Int?, strings: List<String>, index: Int): CallLogEntry? {
        val name = strings.getOrNull(0)?.trim().orEmpty()
        val number = strings.getOrNull(1)?.trim().orEmpty()
        if (number.isEmpty() && name.isEmpty()) return null
        val time = strings.getOrNull(2)?.trim().orEmpty()
        return CallLogEntry(
            id = "fyt-phone:$index:$number:$time",
            number = number,
            name = name.takeIf { it.isNotEmpty() && it != number },
            direction = direction(type ?: 0),
            timestampMillis = parseTime(time),
            durationSeconds = 0,
            source = DataSource.BLUETOOTH_PHONE,
        )
    }

    fun parseTime(text: String): Long {
        if (text.isEmpty()) return 0
        for (pattern in listOf("yyyy/MM/dd HH:mm:ss", "yyyyMMddHHmmss", "yyyyMMdd'T'HHmmss")) {
            val parsed = runCatching { SimpleDateFormat(pattern, Locale.ROOT).apply { isLenient = false }.parse(text) }.getOrNull()
            if (parsed != null) return parsed.time
        }
        return 0
    }

    /** Chiamata conclusa con l'app: effettuata, ricevuta o persa. */
    fun ownEntry(end: CallEnd, endedAtMillis: Long): CallLogEntry {
        val started = end.startedAtMillis.takeIf { it > 0 } ?: endedAtMillis
        val connected = end.connectedAtMillis
        return CallLogEntry(
            id = "fyt-own:$started",
            number = end.number,
            name = null,
            direction = when {
                end.wasOutgoing -> CallDirection.OUTGOING
                connected != null -> CallDirection.INCOMING
                else -> CallDirection.MISSED
            },
            timestampMillis = started,
            durationSeconds = connected?.let { (endedAtMillis - it).coerceAtLeast(0) / 1000 } ?: 0,
            source = DataSource.BLUETOOTH_PHONE,
        )
    }

    /** Registro del telefono più le chiamate dell'app che il telefono non ha (ancora) inviato. */
    fun merge(phone: List<CallLogEntry>, own: List<CallLogEntry>): List<CallLogEntry> {
        val extra = own.filter { o ->
            phone.none { p ->
                p.direction == o.direction &&
                    abs(p.timestampMillis - o.timestampMillis) <= SAME_CALL_WINDOW_MS &&
                    (o.number.isEmpty() || PhoneNumbers.sameNumber(p.number, o.number))
            }
        }
        return (phone + extra).sortedByDescending { it.timestampMillis }
    }

    fun serialize(entries: List<CallLogEntry>): String = entries.joinToString("\n") { e ->
        listOf(e.id, e.number, e.name.orEmpty(), e.direction.name, e.timestampMillis, e.durationSeconds)
            .joinToString("\t") { it.toString().replace('\t', ' ').replace('\n', ' ') }
    }

    fun deserialize(text: String): List<CallLogEntry> = text.lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        if (f.size != 6) return@mapNotNull null
        CallLogEntry(
            id = f[0],
            number = f[1],
            name = f[2].ifEmpty { null },
            direction = runCatching { CallDirection.valueOf(f[3]) }.getOrNull() ?: return@mapNotNull null,
            timestampMillis = f[4].toLongOrNull() ?: return@mapNotNull null,
            durationSeconds = f[5].toLongOrNull() ?: 0,
            source = DataSource.BLUETOOTH_PHONE,
        )
    }.toList()
}
