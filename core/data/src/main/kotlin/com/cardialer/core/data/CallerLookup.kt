package com.cardialer.core.data

import android.content.Context
import com.cardialer.core.model.AppSettings
import com.cardialer.core.model.NumberOrigins
import com.cardialer.core.model.PhoneNumbers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Attività trovata su internet con quel numero di telefono. */
data class OnlineMatch(val name: String, val address: String?)

/**
 * Ricerca su internet di chi c'è dietro un numero non in rubrica, con Google Places e la
 * chiave dell'utente. Trova le attività (negozi, uffici, aziende), non i privati. Disattivata
 * finché l'utente non la accende; i risultati, anche quelli vuoti, restano in cache.
 */
@Singleton
class CallerLookup @Inject constructor(
    @ApplicationContext context: Context,
    settingsRepository: SettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("caller_lookup", Context.MODE_PRIVATE)
    private val settings = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    val isEnabled: Boolean get() = settings.value.onlineLookup && settings.value.placesApiKey.isNotBlank()

    /** Risultato già noto, senza andare in rete. */
    fun cached(number: String): OnlineMatch? = cacheEntry(number)?.first

    /** Cerca il numero (in cache o in rete); `null` se non trovato, disattivata o senza rete. */
    suspend fun lookup(number: String): OnlineMatch? {
        val key = PhoneNumbers.matchKey(number)
        if (key.length < MIN_DIGITS || !isEnabled) return null
        cacheEntry(number)?.let { return it.first }
        val query = NumberOrigins.e164(number, Locale.getDefault().country.ifEmpty { "IT" }) ?: return null
        val result = withContext(Dispatchers.IO) { runCatching { search(query, settings.value.placesApiKey) } }
        // Errori di rete o di chiave non finiscono in cache: si riproverà alla prossima chiamata.
        val match = result.getOrElse { return null }?.let { parse(it, number) }
        prefs.edit().putString(key, serialize(match, System.currentTimeMillis())).apply()
        return match
    }

    fun clearCache() = prefs.edit().clear().apply()

    private fun cacheEntry(number: String): Pair<OnlineMatch?, Long>? {
        val raw = prefs.getString(PhoneNumbers.matchKey(number), null) ?: return null
        val (match, time) = deserialize(raw) ?: return null
        val ttl = if (match != null) FOUND_TTL_MS else NOT_FOUND_TTL_MS
        return (match to time).takeIf { System.currentTimeMillis() - time < ttl }
    }

    private fun search(query: String, apiKey: String): String? {
        val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("X-Goog-Api-Key", apiKey)
            conn.setRequestProperty("X-Goog-FieldMask", FIELDS)
            val body = JSONObject().put("textQuery", query).put("languageCode", Locale.getDefault().language).toString()
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val ENDPOINT = "https://places.googleapis.com/v1/places:searchText"
        private const val FIELDS = "places.displayName,places.formattedAddress,places.internationalPhoneNumber,places.nationalPhoneNumber"
        private const val TIMEOUT_MS = 5_000
        private const val MIN_DIGITS = 6
        private const val FOUND_TTL_MS = 90L * 24 * 3600 * 1000
        private const val NOT_FOUND_TTL_MS = 7L * 24 * 3600 * 1000

        /**
         * Primo risultato il cui telefono è proprio [number]: la ricerca per testo può restituire
         * attività con numeri simili, che non vanno mostrate come chiamante.
         */
        fun parse(json: String, number: String): OnlineMatch? {
            val places = JSONObject(json).optJSONArray("places") ?: return null
            for (i in 0 until places.length()) {
                val p = places.getJSONObject(i)
                val phones = listOf(p.optString("internationalPhoneNumber"), p.optString("nationalPhoneNumber")).filter { it.isNotBlank() }
                if (phones.none { PhoneNumbers.sameNumber(it, number) }) continue
                val name = p.optJSONObject("displayName")?.optString("text").orEmpty()
                if (name.isBlank()) continue
                return OnlineMatch(name, p.optString("formattedAddress").takeIf { it.isNotBlank() })
            }
            return null
        }

        fun serialize(match: OnlineMatch?, time: Long): String =
            listOf(time.toString(), match?.name.orEmpty(), match?.address.orEmpty()).joinToString("\t") { it.replace('\t', ' ') }

        fun deserialize(raw: String): Pair<OnlineMatch?, Long>? {
            val f = raw.split('\t')
            if (f.size != 3) return null
            val time = f[0].toLongOrNull() ?: return null
            return (if (f[1].isEmpty()) null else OnlineMatch(f[1], f[2].ifEmpty { null })) to time
        }
    }
}
