package com.cardialer.app.ui.scale

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.cardialer.core.model.AppSettings
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Dimensioni fisiche dello schermo (in pixel) e densità dichiarata dal sistema. */
data class DisplaySpec(val widthPx: Int, val heightPx: Int, val densityDpi: Int) {
    val shortSideDp: Float get() = min(widthPx, heightPx) * DisplayMetrics.DENSITY_DEFAULT.toFloat() / densityDpi
    val longSideDp: Float get() = max(widthPx, heightPx) * DisplayMetrics.DENSITY_DEFAULT.toFloat() / densityDpi
}

object UiScale {
    /**
     * Lato corto (in dp) per cui è disegnata l'interfaccia a scala 100%: corrisponde a un
     * 1024×600 a 160 dpi, la configurazione più diffusa e più piccola tra le autoradio 2DIN.
     */
    const val REFERENCE_SHORT_SIDE_DP = 600f

    /**
     * Scala automatica: porta il lato corto a circa [REFERENCE_SHORT_SIDE_DP] dp, così lo
     * stesso layout riempie in modo simile schermi diversi e compensa le autoradio che
     * dichiarano una densità sbagliata (es. 1024×600 a 240 dpi). Arrotondata al 5%.
     */
    fun auto(spec: DisplaySpec): Float {
        val raw = spec.shortSideDp / REFERENCE_SHORT_SIDE_DP
        val rounded = (raw * 20).roundToInt() / 20f
        return rounded.coerceIn(AppSettings.MIN_UI_SCALE, AppSettings.MAX_UI_SCALE)
    }
}

data class UiScaleInfo(val display: DisplaySpec, val autoScale: Float, val scale: Float, val fontScale: Float)

val LocalUiScaleInfo = staticCompositionLocalOf<UiScaleInfo> { error("UiScaleInfo non fornito") }

@Suppress("DEPRECATION")
private fun Context.realDisplaySpec(): DisplaySpec {
    val wm = getSystemService(WindowManager::class.java)
    val dpi = resources.displayMetrics.densityDpi
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = wm.maximumWindowMetrics.bounds
        DisplaySpec(bounds.width(), bounds.height(), dpi)
    } else {
        val metrics = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        DisplaySpec(metrics.widthPixels, metrics.heightPixels, dpi)
    }
}

/**
 * Applica la scala dell'interfaccia a tutto il contenuto, sostituendo la densità di Compose.
 * @param uiScale scala scelta dall'utente, `null` = automatica.
 */
@Composable
fun ScaledUi(uiScale: Float?, fontScale: Float, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val display = remember(configuration.orientation, configuration.densityDpi, configuration.screenWidthDp) {
        context.realDisplaySpec()
    }
    val autoScale = UiScale.auto(display)
    val scale = uiScale ?: autoScale
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * scale, base.fontScale * fontScale),
        LocalUiScaleInfo provides UiScaleInfo(display, autoScale, scale, fontScale),
        content = content,
    )
}
