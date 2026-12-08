package com.cardialer.app.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cardialer.core.data.ApplicationScope
import com.cardialer.core.data.CallController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Pulsanti della notifica di chiamata. */
@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {
    @Inject lateinit var controller: CallController
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_ANSWER -> {
                        controller.answer()
                        context.startActivity(Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    ACTION_REJECT -> controller.reject()
                    ACTION_HANGUP -> controller.hangup()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_ANSWER = "com.cardialer.call.ANSWER"
        const val ACTION_REJECT = "com.cardialer.call.REJECT"
        const val ACTION_HANGUP = "com.cardialer.call.HANGUP"
    }
}
