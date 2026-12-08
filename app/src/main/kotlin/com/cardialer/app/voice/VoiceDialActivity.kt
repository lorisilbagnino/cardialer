package com.cardialer.app.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cardialer.app.R
import com.cardialer.app.ui.scale.ScaledUi
import com.cardialer.app.ui.theme.CarDialerTheme
import com.cardialer.app.ui.theme.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale

/**
 * Chiamata vocale: chiede chi chiamare, ascolta, trova il contatto e chiama dopo una breve
 * conferma. Si apre dal pulsante nella barra, dall'icona "Chiamata vocale" del launcher (da
 * assegnare a un tasto del volante) o con [EXTRA_TEXT] già riconosciuto.
 */
@AndroidEntryPoint
class VoiceDialActivity : AppCompatActivity() {
    private val viewModel: VoiceDialViewModel by viewModels()
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening(prompt = true) else viewModel.onError(unavailable = false)
    }

    /** Ripiego se il riconoscimento non è disponibile come servizio: finestra di sistema. */
    private val systemRecognizer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val texts = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (texts.isNullOrEmpty()) viewModel.onError(unavailable = false) else viewModel.onResults(texts)
    }

    private fun locale(): Locale = AppCompatDelegate.getApplicationLocales()[0] ?: Locale.getDefault()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = locale()
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val headlights by viewModel.headlightsOn.collectAsStateWithLifecycle()
            val ui by viewModel.ui.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            val dark = isDarkTheme(current.themeMode, headlights)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            LaunchedEffect(ui) {
                when (val u = ui) {
                    VoiceUi.Done -> finish()
                    is VoiceUi.Confirm -> if (u.secondsLeft == null || u.secondsLeft == 3) {
                        speak(getString(R.string.voice_tts_calling, u.contact?.displayName ?: u.number.number))
                    }
                    is VoiceUi.Choose -> speak(getString(R.string.voice_tts_choose))
                    is VoiceUi.NotFound -> speak(getString(R.string.voice_tts_not_found))
                    else -> Unit
                }
            }
            CarDialerTheme(darkTheme = dark, accent = Color(current.accentColor)) {
                ScaledUi(uiScale = current.uiScale, fontScale = current.fontScale) {
                    VoiceDialScreen(viewModel, onRetry = { startListening(prompt = false) })
                }
            }
        }

        if (savedInstanceState == null) {
            val text = intent.getStringExtra(EXTRA_TEXT)
            when {
                !text.isNullOrBlank() -> viewModel.onResults(listOf(text))
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                    startListening(prompt = true)
                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun speak(text: String, then: (() -> Unit)? = null) {
        val engine = tts
        if (viewModel.settings.value?.voiceDialSpeech == false || engine == null || !ttsReady) {
            then?.invoke()
            return
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                runOnUiThread { then?.invoke() }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                runOnUiThread { then?.invoke() }
            }
        })
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cardialer")
    }

    /** Ascolta dopo la domanda a voce (così il microfono non sente la sintesi vocale). */
    private fun startListening(prompt: Boolean) {
        viewModel.onListening()
        if (prompt) {
            // La sintesi vocale può impiegare un attimo a inizializzarsi.
            window.decorView.postDelayed({ speak(getString(R.string.voice_tts_prompt)) { listen() } }, if (ttsReady) 0 else 600)
        } else {
            listen()
        }
    }

    private fun recognizerIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale().toLanguageTag())
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_tts_prompt))

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            if (recognizerIntent().resolveActivity(packageManager) != null) {
                runCatching { systemRecognizer.launch(recognizerIntent()) }
            } else {
                viewModel.onError(unavailable = true)
            }
            return
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = viewModel.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) = viewModel.onError(unavailable = false)
            override fun onResults(results: Bundle?) {
                val texts = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (texts.isEmpty()) viewModel.onError(unavailable = false) else viewModel.onResults(texts)
            }
            override fun onPartialResults(partial: Bundle?) {
                partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(viewModel::onPartial)
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        r.startListening(recognizerIntent())
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        /** Testo già riconosciuto (es. da un'altra app o da un'automazione): salta l'ascolto. */
        const val EXTRA_TEXT = "com.cardialer.extra.VOICE_TEXT"
    }
}
