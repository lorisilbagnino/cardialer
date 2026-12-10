package com.cardialer.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.cardialer.app.R
import com.cardialer.app.MainActivity
import com.cardialer.app.ui.common.initialsOf
import com.cardialer.app.ui.common.withAppLocale
import com.cardialer.app.voice.VoiceDialActivity
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import com.cardialer.core.data.Favorite
import com.cardialer.core.data.FavoritesRepository
import com.cardialer.core.data.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun favorites(): FavoritesRepository
    fun callController(): CallController
    fun settings(): SettingsRepository
}

private fun entry(context: Context) = EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)

private val AVATAR_COLORS = listOf(
    0xFF5C6BC0, 0xFF26A69A, 0xFFEF6C00, 0xFF8E24AA, 0xFF43A047,
    0xFF1E88E5, 0xFFD81B60, 0xFF6D4C41, 0xFF00838F, 0xFF7CB342,
).map { Color(it) }

/** Widget per la schermata principale: preferiti (un tocco chiama) e chiamata vocale. */
class FavoritesWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val e = entry(context)
        val favorites = withTimeoutOrNull(5_000) { e.favorites().favorites.first() }.orEmpty()
        val accent = Color(withTimeoutOrNull(2_000) { e.settings().settings.first() }?.accentColor ?: 0xFF66BB6A)
        val title = context.withAppLocale().getString(R.string.nav_favorites)
        val empty = context.withAppLocale().getString(R.string.widget_empty)
        provideContent { Content(favorites, accent, title, empty) }
    }

    @Composable
    private fun Content(favorites: List<Favorite>, accent: Color, title: String, empty: String) {
        val size = LocalSize.current
        val columns = (size.width.value / 92f).toInt().coerceIn(2, 8)
        val rows = ((size.height.value - 56f) / 96f).toInt().coerceIn(1, 4)
        val white = ColorProvider(Color.White)
        Column(
            // Forme disegnate: cornerRadius funziona solo da Android 12.
            GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_background)).padding(10.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = TextStyle(color = white, fontSize = 18.sp, fontWeight = FontWeight.Medium), modifier = GlanceModifier.defaultWeight())
                Box(GlanceModifier.size(44.dp).clickable(actionStartActivity<VoiceDialActivity>()), contentAlignment = Alignment.Center) {
                    Circle(accent, 44)
                    Image(ImageProvider(R.drawable.ic_mic), contentDescription = null, modifier = GlanceModifier.size(26.dp))
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            if (favorites.isEmpty()) {
                Text(empty, style = TextStyle(color = ColorProvider(Color(0xFFB0B6BD)), fontSize = 14.sp))
                return@Column
            }
            favorites.take(columns * rows).chunked(columns).forEach { row ->
                Row(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    row.forEach { fav -> Tile(fav, GlanceModifier.defaultWeight()) }
                    repeat(columns - row.size) { Spacer(GlanceModifier.defaultWeight()) }
                }
            }
        }
    }

    @Composable
    private fun Tile(fav: Favorite, modifier: GlanceModifier) {
        Column(
            modifier.clickable(actionRunCallback<CallFavoriteAction>(actionParametersOf(NUMBER to fav.numberToCall))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(GlanceModifier.size(52.dp), contentAlignment = Alignment.Center) {
                Circle(AVATAR_COLORS[abs(fav.key.hashCode()) % AVATAR_COLORS.size], 52)
                Text(initialsOf(fav.name) ?: "#", style = TextStyle(color = ColorProvider(Color.White), fontSize = 20.sp, fontWeight = FontWeight.Medium))
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                fav.name.substringBefore(' '),
                maxLines = 1,
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 13.sp, textAlign = TextAlign.Center),
                modifier = GlanceModifier.width(84.dp),
            )
        }
    }

    @Composable
    private fun Circle(color: Color, sizeDp: Int) {
        Image(
            ImageProvider(R.drawable.widget_circle),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(color)),
            modifier = GlanceModifier.size(sizeDp.dp),
        )
    }

    companion object {
        val NUMBER = ActionParameters.Key<String>("number")
    }
}

class CallFavoriteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[FavoritesWidget.NUMBER]?.let { entry(context).callController().dial(it) }
    }
}

class FavoritesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = FavoritesWidget()
}

/** Ridisegna il widget quando cambiano preferiti o colore d'accento. */
@Singleton
class WidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favorites: FavoritesRepository,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun start() {
        scope.launch {
            combine(favorites.favorites, settings.settings) { f, s -> f.map { it.key to it.numberToCall } to s.accentColor }
                .distinctUntilChanged()
                .debounce(1_000)
                .collect { runCatching { FavoritesWidget().updateAll(context) } }
        }
    }
}
