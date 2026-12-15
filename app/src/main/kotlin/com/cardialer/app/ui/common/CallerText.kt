package com.cardialer.app.ui.common

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import android.text.format.DateUtils
import com.cardialer.app.R
import com.cardialer.core.data.OnlineMatch
import com.cardialer.core.model.NumberHistory
import com.cardialer.core.model.NumberKind
import com.cardialer.core.model.NumberOrigin
import com.cardialer.core.model.NumberOrigins
import java.util.Date
import java.util.Locale

/** Cosa si sa di un numero non in rubrica: provenienza, chiamate precedenti, risultato online. */
data class CallerDetails(val origin: NumberOrigin?, val history: NumberHistory?, val online: OnlineMatch?)

/** Paese dell'autoradio per interpretare i numeri senza prefisso internazionale. */
fun homeRegion(): String = Locale.getDefault().country.ifEmpty { "IT" }

fun originOf(number: String): NumberOrigin? = NumberOrigins.of(number, homeRegion(), Locale.getDefault())

/** "Fisso · Brescia", "Cellulare · Germania", "Numero verde"… */
fun originText(res: Resources, origin: NumberOrigin): String {
    val kind = res.getString(
        when (origin.kind) {
            NumberKind.MOBILE -> R.string.origin_mobile
            NumberKind.LANDLINE -> R.string.origin_landline
            NumberKind.TOLL_FREE -> R.string.origin_toll_free
            NumberKind.PREMIUM -> R.string.origin_premium
            NumberKind.SHARED_COST -> R.string.origin_shared_cost
            NumberKind.VOIP -> R.string.origin_voip
            NumberKind.OTHER -> R.string.origin_other
        },
    )
    return listOfNotNull(kind, origin.place, origin.country).joinToString(" · ")
}

/** Per l'annuncio vocale: "un fisso di Brescia", "un cellulare dall'estero (Germania)"… */
fun spokenOrigin(res: Resources, origin: NumberOrigin): String {
    val base = when (origin.kind) {
        NumberKind.MOBILE -> res.getString(R.string.spoken_mobile)
        NumberKind.LANDLINE -> origin.place?.let { res.getString(R.string.spoken_landline_in, it) } ?: res.getString(R.string.spoken_landline)
        NumberKind.TOLL_FREE -> res.getString(R.string.spoken_toll_free)
        else -> res.getString(R.string.spoken_other)
    }
    return origin.country?.let { res.getString(R.string.spoken_abroad, base, it) } ?: base
}

/** "Prima chiamata con questo numero" o "3 chiamate precedenti · l'ultima ieri alle 18:30". */
fun historyText(context: Context, history: NumberHistory): String {
    val res = context.resources
    val last = history.last ?: return res.getString(R.string.history_first)
    val time = DateFormat.getTimeFormat(context).format(Date(last.timestampMillis))
    val day = when {
        DateUtils.isToday(last.timestampMillis) -> res.getString(R.string.history_today, time)
        DateUtils.isToday(last.timestampMillis + DateUtils.DAY_IN_MILLIS) -> res.getString(R.string.history_yesterday, time)
        else -> res.getString(R.string.history_on, DateFormat.getMediumDateFormat(context).format(Date(last.timestampMillis)))
    }
    return res.getQuantityString(R.plurals.history_calls, history.calls, history.calls, day)
}
