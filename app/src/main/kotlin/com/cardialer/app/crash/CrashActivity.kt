package com.cardialer.app.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cardialer.app.MainActivity
import com.cardialer.app.R
import com.cardialer.app.ui.theme.CarDialerTheme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Mostra l'errore che ha chiuso l'app. Gira nel processo ":crash", dove l'app non avvia
 * nient'altro: funziona anche se CarDialer si chiude a ogni avvio.
 */
class CrashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val report = CrashReporter.pendingReport(this)
        if (report == null) {
            finish()
            return
        }
        val repo = GitHubIssue.repo(this)
        setContent {
            CarDialerTheme(darkTheme = true, accent = Color(0xFF66BB6A)) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CrashScreen(
                        report = report,
                        onGitHub = { GitHubIssue.open(this, CrashReporter.gitHubIssueUri(repo, report)) },
                        onShare = { share(report) },
                        onCopy = { copy(report) },
                        onRestart = { restart() },
                        onClose = {
                            CrashReporter.clear(this)
                            finishAndRemoveTask()
                        },
                    )
                }
            }
        }
    }

    private fun share(report: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, CrashReporter.title(report))
            .putExtra(Intent.EXTRA_TEXT, report)
        runCatching { startActivity(Intent.createChooser(send, null)) }
            .onFailure { Toast.makeText(this, R.string.crash_no_share, Toast.LENGTH_LONG).show() }
    }

    private fun copy(report: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("CarDialer", report))
        Toast.makeText(this, R.string.crash_copied, Toast.LENGTH_SHORT).show()
    }

    private fun restart() {
        CrashReporter.clear(this)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finishAndRemoveTask()
    }
}

@Composable
private fun CrashScreen(
    report: String,
    onGitHub: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    val qr = remember(report) { qrBitmap(CrashReporter.compact(report, QR_MAX_CHARS)) }
    Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.crash_title), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.crash_hint), fontSize = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onGitHub) { Text(stringResource(R.string.crash_send_github), fontSize = 18.sp) }
                OutlinedButton(onClick = onShare) { Text(stringResource(R.string.crash_share), fontSize = 18.sp) }
                OutlinedButton(onClick = onCopy) { Text(stringResource(R.string.crash_copy), fontSize = 18.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onRestart) { Text(stringResource(R.string.crash_restart), fontSize = 18.sp) }
                OutlinedButton(onClick = onClose) { Text(stringResource(R.string.crash_close), fontSize = 18.sp) }
            }
            Text(
                report,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            )
        }
        if (qr != null) {
            Column(Modifier.width(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    bitmap = qr.asImageBitmap(),
                    contentDescription = stringResource(R.string.crash_qr),
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(Color.White).padding(8.dp),
                )
                Text(stringResource(R.string.crash_qr), fontSize = 15.sp)
            }
        }
    }
}

/** QR poco fitto, leggibile dallo schermo dell'auto: intestazione e righe principali dell'errore. */
private const val QR_MAX_CHARS = 1100

private fun qrBitmap(text: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 1),
    )
    val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
        bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
    bitmap
}.getOrNull()
