package com.cardialer.app.ui.common

import android.telephony.PhoneNumberUtils
import com.cardialer.core.model.PhoneNumbers
import java.util.Locale

/**
 * Numero come va mostrato: "+39 333 123 4567" anche se arriva come "00393331234567" o
 * "3331234567"; i numeri brevi (112, codici) restano come sono.
 * Solo per lo schermo: le chiamate partono con il numero originale.
 */
fun displayNumber(number: String): String {
    val intl = PhoneNumbers.international(number)
    if (intl.isEmpty() || intl.any { it.isLetter() }) return intl
    val country = Locale.getDefault().country.ifEmpty { "IT" }
    // I numeri nazionali prendono il prefisso del paese: tutti nello stesso formato.
    val e164 = runCatching { PhoneNumberUtils.formatNumberToE164(intl, country) }.getOrNull() ?: intl
    return runCatching { PhoneNumberUtils.formatNumber(e164, country) }.getOrNull() ?: intl
}
