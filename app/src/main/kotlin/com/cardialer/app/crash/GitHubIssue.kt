package com.cardialer.app.crash

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.cardialer.app.BuildConfig
import com.cardialer.app.R

/**
 * Segnalazioni inviate dal browser dell'autoradio: si apre la pagina "nuova issue" del
 * repository con titolo e testo già compilati (serve essere entrati in GitHub nel browser).
 */
object GitHubIssue {
    /** GitHub e i browser accettano indirizzi lunghi qualche migliaio di caratteri. */
    private const val MAX_URI_LENGTH = 7500

    /** Repository delle release (lo stesso dell'aggiornamento in app). */
    fun repo(context: Context): String =
        context.getSharedPreferences("updates", Context.MODE_PRIVATE).getString("repo", null)
            ?.takeIf { it.isNotBlank() } ?: BuildConfig.UPDATE_REPO

    /** [content] riceve il numero massimo di caratteri e restituisce il testo da inviare. */
    fun uri(repo: String, title: String, content: (maxChars: Int) -> String): Uri {
        var size = 6000
        while (true) {
            val body = "```\n${content(size)}\n```\n\n_Inviato da CarDialer ${BuildConfig.VERSION_NAME}_"
            val uri = Uri.parse("https://github.com/$repo/issues/new").buildUpon()
                .appendQueryParameter("title", title)
                .appendQueryParameter("body", body)
                .build()
            if (uri.toString().length <= MAX_URI_LENGTH || size <= 500) return uri
            size -= 500
        }
    }

    fun open(context: Context, uri: Uri) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(context, R.string.crash_no_browser, Toast.LENGTH_LONG).show() }
    }

    /**
     * Registro diagnostico: intestazione col dispositivo, poi le righe più recenti che ci stanno.
     * Restituisce l'indirizzo e quante righe sono rimaste fuori.
     */
    fun logUri(context: Context, title: String, lines: List<String>, summary: String = ""): Pair<Uri, Int> {
        val header = "CarDialer ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" + CrashReporter.deviceInfo(context) +
            if (summary.isNotBlank()) "\n" + summary.trimEnd() else ""
        var omitted = 0
        val uri = uri(repo(context), title) { max ->
            var budget = max - header.length - 2
            val kept = lines.asReversed().takeWhile { line -> (budget - line.length - 1).also { budget = it } >= 0 }.asReversed()
            omitted = lines.size - kept.size
            header + "\n\n" + kept.joinToString("\n")
        }
        return uri to omitted
    }
}
