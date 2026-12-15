package com.cardialer.core.model

import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import java.util.Locale

enum class NumberKind { MOBILE, LANDLINE, TOLL_FREE, PREMIUM, SHARED_COST, VOIP, OTHER }

/**
 * Da dove arriva un numero, ricavato senza internet dal prefisso: tipo di linea, località
 * (per i fissi, es. "Brescia") e paese se è estero.
 */
data class NumberOrigin(val kind: NumberKind, val place: String?, val country: String?)

object NumberOrigins {
    private val util by lazy { PhoneNumberUtil.getInstance() }
    private val geocoder by lazy { PhoneNumberOfflineGeocoder.getInstance() }

    /**
     * @param homeRegion paese dell'autoradio (ISO, es. "IT"): i numeri senza prefisso
     * internazionale sono di questo paese, e per gli esteri si indica il paese.
     */
    fun of(number: String, homeRegion: String = "IT", locale: Locale = Locale.getDefault()): NumberOrigin? {
        val text = PhoneNumbers.international(number.trim())
        if (text.count(Char::isDigit) < MIN_DIGITS || text.any(Char::isLetter)) return null
        val region = homeRegion.uppercase().ifEmpty { "IT" }
        val parsed = runCatching { util.parse(text, region) }.getOrNull() ?: return null
        if (!util.isValidNumber(parsed)) return null
        val numberRegion = util.getRegionCodeForNumber(parsed)
        val foreign = numberRegion != null && numberRegion != region
        val kind = when (util.getNumberType(parsed)) {
            PhoneNumberType.MOBILE -> NumberKind.MOBILE
            PhoneNumberType.FIXED_LINE -> NumberKind.LANDLINE
            // Dove fissi e cellulari non si distinguono (es. USA) conta come fisso con località.
            PhoneNumberType.FIXED_LINE_OR_MOBILE -> NumberKind.LANDLINE
            PhoneNumberType.TOLL_FREE -> NumberKind.TOLL_FREE
            PhoneNumberType.PREMIUM_RATE -> NumberKind.PREMIUM
            PhoneNumberType.SHARED_COST -> NumberKind.SHARED_COST
            PhoneNumberType.VOIP -> NumberKind.VOIP
            else -> NumberKind.OTHER
        }
        val country = if (foreign) Locale("", numberRegion!!).getDisplayCountry(locale).takeIf { it.isNotBlank() } else null
        val place = if (kind == NumberKind.LANDLINE) {
            geocoder.getDescriptionForNumber(parsed, locale).takeIf { it.isNotBlank() && it != country }
        } else null
        return NumberOrigin(kind, place, country)
    }

    /** Forma internazionale "+390301234567", o `null` se il numero non è valido. */
    fun e164(number: String, homeRegion: String = "IT"): String? {
        val text = PhoneNumbers.international(number.trim())
        val parsed = runCatching { util.parse(text, homeRegion.uppercase().ifEmpty { "IT" }) }.getOrNull() ?: return null
        return if (util.isValidNumber(parsed)) util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164) else null
    }

    private const val MIN_DIGITS = 6
}
