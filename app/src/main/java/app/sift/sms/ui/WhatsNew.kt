package app.sift.sms.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat

/**
 * One-time "What's new" after an update (never on a fresh install). Update [NOTES] with each release that has
 * something users should know; leave it unchanged for small fixes and the dialog simply won't show again.
 */
object WhatsNew {
    /** Version code these notes were written for. Bump together with [NOTES]. */
    const val NOTES_FOR = 61

    val NOTES = listOf(
        "New app icons and themes in every main colour, plus Onyx (always dark), Black & White and Wireframe",
        "Possible scam messages now go to Spam, with Not spam and Delete in one tap",
        "Appointment and on-call reminders from your SMS",
        "Export a chat as PDF, move chats between tabs, Select all",
        "Countdown for fresh OTPs and for Undo",
        "\"Is my data safe?\" in Settings → About",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("sift_state", Context.MODE_PRIVATE)

    fun shouldShow(c: Context): Boolean {
        val info = runCatching { c.packageManager.getPackageInfo(c.packageName, 0) }.getOrNull() ?: return false
        val code = PackageInfoCompat.getLongVersionCode(info)
        val seen = prefs(c).getLong("whats_new_seen", -1L)
        if (seen >= NOTES_FOR || code < NOTES_FOR) return false
        // Fresh install: nothing is "new" to this user, so remember it and stay quiet.
        if (info.firstInstallTime == info.lastUpdateTime) { markSeen(c); return false }
        return true
    }

    fun markSeen(c: Context) = prefs(c).edit().putLong("whats_new_seen", NOTES_FOR.toLong()).apply()
}

@Composable
fun WhatsNewDialog() {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf(WhatsNew.shouldShow(ctx)) }
    if (!show) return
    val close = { WhatsNew.markSeen(ctx); show = false }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("What's new in Sift $version") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WhatsNew.NOTES.forEach { line ->
                    Row {
                        Text("•  ", color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                        Text(line, fontSize = 15.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("OK") } },
    )
}
