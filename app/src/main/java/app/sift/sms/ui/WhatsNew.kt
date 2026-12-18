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
    const val NOTES_FOR = 63

    val NOTES = listOf(
        "Possible scams go to Spam; bank and government safety tips get a blue label",
        "Weather alerts from NDMA / KSDMA stand out, and old ones are marked",
        "OTP notifications clear themselves after 5 minutes (change it in Settings)",
        "Bank and biller names instead of sender codes (SBI Card, KFON…)",
        "Appointment and on-call reminders; one reminder per bill",
        "Themes in every main colour, new icons, Mute and Select all for several chats",
        "Export a chat as PDF, and \"Is my data safe?\" in Settings → About",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("sift_state", Context.MODE_PRIVATE)

    enum class Decision { SHOW, MARK_SEEN, NOTHING }

    /** Pure rule (unit-tested): show once per notes version, only after an update, never on a fresh install. */
    fun decide(seen: Long, installedCode: Long, notesFor: Int, freshInstall: Boolean): Decision = when {
        seen >= notesFor || installedCode < notesFor -> Decision.NOTHING
        freshInstall -> Decision.MARK_SEEN // nothing is "new" to a new user
        else -> Decision.SHOW
    }

    fun shouldShow(c: Context): Boolean {
        val info = runCatching { c.packageManager.getPackageInfo(c.packageName, 0) }.getOrNull() ?: return false
        val d = decide(
            prefs(c).getLong("whats_new_seen", -1L), PackageInfoCompat.getLongVersionCode(info), NOTES_FOR,
            freshInstall = info.firstInstallTime == info.lastUpdateTime,
        )
        if (d == Decision.MARK_SEEN) markSeen(c)
        return d == Decision.SHOW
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
