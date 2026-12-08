package com.cardialer.app.call

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import com.cardialer.app.voice.VoiceDialActivity
import com.cardialer.core.data.CallController
import com.cardialer.core.model.CallState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Tasti di chiamata (volante, tastiera, cuffie) quando una schermata dell'app è in primo piano.
 * @param inCallScreen nella schermata di chiamata anche il tasto cuffie risponde/riaggancia.
 */
object CallKeys {
    fun handle(keyCode: Int, context: Context, controller: CallController, scope: CoroutineScope, inCallScreen: Boolean): Boolean {
        val status = controller.current.value?.state?.status
        val ringing = status == CallState.Status.RINGING_INCOMING
        return when (keyCode) {
            KeyEvent.KEYCODE_CALL -> {
                when {
                    ringing -> scope.launch { controller.answer() }
                    status == null -> context.startActivity(Intent(context, VoiceDialActivity::class.java))
                }
                true
            }
            KeyEvent.KEYCODE_ENDCALL -> {
                if (status != null) scope.launch { if (ringing) controller.reject() else controller.hangup() }
                status != null
            }
            KeyEvent.KEYCODE_VOICE_ASSIST -> {
                if (status == null) context.startActivity(Intent(context, VoiceDialActivity::class.java))
                status == null
            }
            KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (!inCallScreen || status == null) return false
                scope.launch { if (ringing) controller.answer() else controller.hangup() }
                true
            }
            else -> false
        }
    }
}
