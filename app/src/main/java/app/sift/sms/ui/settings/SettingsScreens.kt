@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sift.sms.ui.settings

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings as SysSettings
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddToDrive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import app.sift.sms.data.DriveBackup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.data.Conversation
import app.sift.sms.data.DEFAULT_QUICK_REPLIES
import app.sift.sms.sift
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.AppIcon
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.Security
import app.sift.sms.ui.theme.THEME_LABELS
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------------------------- building blocks

@Composable
private fun SectionHeader(text: String) {
    Text(
        text, Modifier.padding(start = 72.dp, top = 22.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
    )
}

/** Flat settings row: icon, title, optional subtitle, and a value, switch or nothing on the right. */
@Composable
private fun FlatRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    value: String? = null,
    checked: Boolean? = null,
    onClick: () -> Unit = {},
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 17.sp)
                subtitle?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            value?.let {
                Spacer(Modifier.width(12.dp))
                Text(it, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            checked?.let { Spacer(Modifier.width(12.dp)); Switch(it, { onClick() }) }
        }
        HorizontalDivider(Modifier.padding(start = 72.dp, end = 22.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun DriveCard(drive: DriveBackup.State, busy: Boolean, onConnect: () -> Unit, onBackup: () -> Unit, onRestore: () -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH) }
    Column(Modifier.padding(start = 72.dp, end = 22.dp, top = 8.dp, bottom = 14.dp)) {
        if (drive.connected) {
            Text(
                if (drive.lastBackup > 0) "Last backup:  ${fmt.format(Date(drive.lastBackup))}" else "No backup yet",
                fontSize = 17.sp,
            )
            if (drive.lastSize > 0) Text("Size:  ${formatSize(drive.lastSize)}", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("Back up to Google Drive", fontSize = 17.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Your SMS & MMS are saved in a private Sift folder in your Google Drive that only Sift can see. " +
                "If you lose your phone or switch to a new one, restore them after installing Sift.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        drive.lastError?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (drive.connected) {
                Button(onClick = onBackup, enabled = !busy) { Text("Backup") }
                OutlinedButton(onClick = onRestore, enabled = !busy && drive.lastBackup > 0) { Text("Restore") }
            } else {
                Button(onClick = onConnect, enabled = !busy) {
                    Icon(Icons.Outlined.AddToDrive, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Connect Google Drive")
                }
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> String.format(Locale.ENGLISH, "%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

@Composable
private fun ChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (key, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(key); onDismiss() }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = key == selected, onClick = { onSelect(key); onDismiss() })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun LargeScaffold(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { actions() },
                scrollBehavior = scroll,
            )
        },
        content = content,
    )
}

val SWIPE_LABELS = linkedMapOf("READ" to "Mark read", "MOVE" to "Move to", "ARCHIVE" to "Archive", "DELETE" to "Delete", "NONE" to "Nothing")

// ------------------------------------------------------------------------------------- settings

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, openRules: () -> Unit) {
    val ctx = LocalContext.current
    val p by vm.prefs.collectAsStateWithLifecycle()
    val backup by vm.backup.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var isDefault by remember { mutableStateOf(true) }
    val sims = remember { ctx.sift.repo.sims() }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isDefault = if (Build.VERSION.SDK_INT >= 29) ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        else Telephony.Sms.getDefaultSmsPackage(ctx) == ctx.packageName
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri -> uri?.let { vm.exportBackup(it) } }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importBackup(it) } }
    val drive by vm.drive.collectAsStateWithLifecycle()
    val consent by vm.driveConsent.collectAsStateWithLifecycle()
    val consentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> vm.onDriveConsent(r.data) }
    LaunchedEffect(consent) {
        consent?.let { pi ->
            runCatching { consentLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
                .onFailure { vm.onDriveConsent(null) }
        }
    }

    LargeScaffold("Settings", onBack) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                FlatRow(
                    Icons.Outlined.Flag, "App status",
                    value = if (isDefault) "Default SMS app" else "Tap to make default SMS app",
                    onClick = {
                        if (!isDefault) ctx.startActivity(Intent(SysSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    },
                )
            }

            item { SectionHeader("Appearance") }
            item { FlatRow(Icons.Outlined.Palette, "Theme", value = THEME_LABELS[p.theme]?.substringBefore(" (") ?: "Midnight", onClick = { dialog = "theme" }) }
            item {
                FlatRow(
                    Icons.Outlined.DarkMode, "Dark mode",
                    value = mapOf("SYSTEM" to "Use system", "LIGHT" to "Off", "DARK" to "On")[p.darkMode],
                    onClick = { dialog = "dark" },
                )
            }
            item { FlatRow(Icons.Outlined.Apps, "App icon", value = AppIcon.current(ctx).label, onClick = { dialog = "icon" }) }

            item { SectionHeader("Messages") }
            item {
                FlatRow(
                    Icons.Outlined.SimCard, "Default SIM",
                    value = sims.firstOrNull { it.subId == p.defaultSubId }?.label ?: "Phone default",
                    onClick = { dialog = "sim" },
                )
            }
            item {
                FlatRow(
                    Icons.Outlined.SwapHoriz, "Change tabs on swipe", "Turn off to use swipe actions on chats",
                    checked = p.swipeMode == "TABS",
                    onClick = { vm.updatePrefs { it.copy(swipeMode = if (it.swipeMode == "TABS") "ACTIONS" else "TABS") } },
                )
            }
            if (p.swipeMode != "TABS") {
                item { FlatRow(Icons.Outlined.SwapHoriz, "Left swipe", value = SWIPE_LABELS[p.swipeLeft], onClick = { dialog = "swipeLeft" }) }
                item { FlatRow(Icons.Outlined.SwapHoriz, "Right swipe", value = SWIPE_LABELS[p.swipeRight], onClick = { dialog = "swipeRight" }) }
            }
            item {
                FlatRow(Icons.AutoMirrored.Outlined.Chat, "Show quick replies", "One-tap replies in personal chats", checked = p.quickReplies,
                    onClick = { vm.updatePrefs { it.copy(quickReplies = !it.quickReplies) } })
            }
            if (p.quickReplies) item {
                FlatRow(Icons.AutoMirrored.Outlined.Chat, "Edit quick replies", value = "${p.quickReplyList.size}", onClick = { dialog = "replies" })
            }
            item { FlatRow(Icons.Outlined.Rule, "Message rules", "Senders moved to a tab, blocked senders and words", onClick = openRules) }
            item {
                FlatRow(Icons.Outlined.VisibilityOff, "Hide blocked messages", "Keep them in Spam & blocked only", checked = p.hideBlocked,
                    onClick = { vm.updatePrefs { it.copy(hideBlocked = !it.hideBlocked) } })
            }

            item { SectionHeader("OTPs") }
            item {
                FlatRow(Icons.Outlined.Lock, "Hide OTP on lock screen", "Show the code only after unlocking", checked = p.hideOtpOnLock,
                    onClick = { vm.updatePrefs { it.copy(hideOtpOnLock = !it.hideOtpOnLock) } })
            }
            item {
                FlatRow(Icons.Outlined.ContentCopy, "Auto-copy OTP", "Copy the code as soon as it arrives", checked = p.otpAutoCopy,
                    onClick = { vm.updatePrefs { it.copy(otpAutoCopy = !it.otpAutoCopy) } })
            }
            item {
                FlatRow(Icons.Outlined.DeleteSweep, "Auto-delete old OTPs", "Starred OTPs are kept", checked = p.otpAutoDelete,
                    onClick = { vm.updatePrefs { it.copy(otpAutoDelete = !it.otpAutoDelete) } })
            }
            if (p.otpAutoDelete) item {
                FlatRow(
                    Icons.Outlined.Timer, "Delete OTPs after",
                    value = mapOf(24 to "1 day", 48 to "2 days", 168 to "7 days")[p.otpRetentionHours] ?: "${p.otpRetentionHours} h",
                    onClick = { dialog = "otp" },
                )
            }

            item { SectionHeader("Notifications") }
            item {
                FlatRow(Icons.Outlined.NotificationsOff, "Silence promotions", "No alerts for offers and marketing SMS", checked = p.silentPromotions,
                    onClick = { vm.updatePrefs { it.copy(silentPromotions = !it.silentPromotions) } })
            }
            item {
                FlatRow(Icons.Outlined.Notifications, "Notifications", "Sound and vibration for each category", onClick = {
                    ctx.startActivity(Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SysSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                })
            }

            item { SectionHeader("Security") }
            item {
                FlatRow(Icons.Outlined.Security, "Lock Finance", "Ask for fingerprint or screen lock to open Finance", checked = p.financeLock, onClick = {
                    val act = ctx as? FragmentActivity ?: return@FlatRow
                    Security.authenticate(act, if (p.financeLock) "Turn off Finance lock" else "Turn on Finance lock") { ok ->
                        if (ok) vm.updatePrefs { it.copy(financeLock = !it.financeLock) }
                    }
                })
            }

            item { SectionHeader("Backup & restore") }
            item { DriveCard(drive, busy = backup.running, onConnect = vm::driveConnect, onBackup = vm::driveBackup, onRestore = { dialog = "driveRestore" }) }
            if (drive.connected) {
                item {
                    FlatRow(Icons.Outlined.AccountCircle, "Google Drive account", drive.email ?: "Connected", onClick = { dialog = "driveDisconnect" })
                }
                item {
                    FlatRow(Icons.Outlined.Schedule, "Auto backup", DriveBackup.FREQUENCIES[drive.frequency] ?: "Off", onClick = { dialog = "driveFreq" })
                }
                if (drive.frequency != "OFF") item {
                    FlatRow(Icons.Outlined.Wifi, "Back up over Wi-Fi only", "Don't use mobile data for auto backup", checked = drive.wifiOnly,
                        onClick = { vm.driveSet { it.copy(wifiOnly = !it.wifiOnly) } })
                }
            }
            item {
                FlatRow(Icons.Outlined.Description, "Back up to a file", "Save all SMS & MMS as an XML file on this phone or USB", onClick = {
                    runCatching { exportLauncher.launch("sift-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.ENGLISH).format(Date()) + ".xml") }
                        .onFailure { Toast.makeText(ctx, "Couldn't open the file picker: ${it.message}", Toast.LENGTH_LONG).show() }
                })
            }
            item {
                FlatRow(Icons.Outlined.CloudDownload, "Restore from a file", "Sift or “SMS Backup & Restore” files; duplicates are skipped",
                    onClick = {
                        runCatching { importLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) }
                            .onFailure { Toast.makeText(ctx, "Couldn't open the file picker: ${it.message}", Toast.LENGTH_LONG).show() }
                    })
            }
            if (backup.running || backup.result != null) item {
                Column(Modifier.padding(start = 72.dp, end = 22.dp, top = 10.dp, bottom = 6.dp)) {
                    if (backup.running) {
                        Text("${backup.label}… ${backup.done}${if (backup.total > 0) " / ${backup.total}" else ""}", fontSize = 13.sp)
                        Spacer(Modifier.height(6.dp))
                        if (backup.total > 0) LinearProgressIndicator(progress = { backup.done.toFloat() / backup.total }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else backup.result?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }

            item { SectionHeader("About") }
            item { FlatRow(Icons.Outlined.Lock, "Privacy", "Messages stay on your phone. Internet is used only for Google Drive backup, if you turn it on.") }
            item { FlatRow(Icons.Outlined.Info, "Version", value = version) }
            item { FlatRow(Icons.Outlined.CheckCircle, "Open source licences", "Android Jetpack, Material Components (Apache 2.0)") }
        }
    }

    when (dialog) {
        "theme" -> ChoiceDialog(
            "Theme",
            THEME_LABELS.entries.filter { it.key != "SYSTEM" || Build.VERSION.SDK_INT >= 31 }.map { it.key to it.value },
            p.theme, { k -> vm.updatePrefs { it.copy(theme = k) } }, { dialog = null },
        )
        "dark" -> ChoiceDialog(
            "Dark mode", listOf("SYSTEM" to "Use system setting", "LIGHT" to "Off (light)", "DARK" to "On (dark)"),
            p.darkMode, { k -> vm.updatePrefs { it.copy(darkMode = k) } }, { dialog = null },
        )
        "sim" -> ChoiceDialog(
            "Send SMS from", listOf("-1" to "Phone default") + sims.map { it.subId.toString() to it.label },
            p.defaultSubId.toString(), { k -> vm.updatePrefs { it.copy(defaultSubId = k.toInt()) } }, { dialog = null },
        )
        "swipeLeft" -> ChoiceDialog(
            "Left swipe", SWIPE_LABELS.entries.map { it.key to it.value },
            p.swipeLeft, { k -> vm.updatePrefs { it.copy(swipeLeft = k) } }, { dialog = null },
        )
        "swipeRight" -> ChoiceDialog(
            "Right swipe", SWIPE_LABELS.entries.map { it.key to it.value },
            p.swipeRight, { k -> vm.updatePrefs { it.copy(swipeRight = k) } }, { dialog = null },
        )
        "otp" -> ChoiceDialog(
            "Delete OTPs after", listOf("24" to "1 day", "48" to "2 days", "168" to "7 days"),
            p.otpRetentionHours.toString(), { k -> vm.updatePrefs { it.copy(otpRetentionHours = k.toInt()) } }, { dialog = null },
        )
        "icon" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("App icon") },
            text = { IconPicker() },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
        )
        "driveFreq" -> ChoiceDialog(
            "Auto backup", DriveBackup.FREQUENCIES.entries.map { it.key to it.value },
            drive.frequency, { k -> vm.driveSet { it.copy(frequency = k) } }, { dialog = null },
        )
        "driveRestore" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Restore from Google Drive?") },
            text = { Text("Messages from your latest Drive backup will be added. Messages already on this phone are kept, and duplicates are skipped.") },
            confirmButton = { TextButton(onClick = { dialog = null; vm.driveRestore() }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        "driveDisconnect" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Disconnect Google Drive?") },
            text = { Text("Auto backup stops. Your existing backup stays in Google Drive and can be restored after you connect again.") },
            confirmButton = { TextButton(onClick = { dialog = null; vm.driveDisconnect() }) { Text("Disconnect") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
        )
        "replies" -> QuickRepliesDialog(p.quickReplyList, onSave = { list -> vm.updatePrefs { it.copy(quickReplyList = list) } }, onDismiss = { dialog = null })
    }
}

@Composable
private fun QuickRepliesDialog(current: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current.joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick replies") },
        text = {
            Column {
                Text("One reply per line", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 5, maxLines = 10)
                TextButton(onClick = { text = DEFAULT_QUICK_REPLIES.joinToString("\n") }) { Text("Reset to defaults") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12)); onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun IconPicker() {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(AppIcon.current(ctx)) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppIcon.entries.forEach { icon ->
            val isSel = icon == selected
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(64.dp)
                        .border(if (isSel) 3.dp else 0.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(20.dp))
                        .padding(4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(icon.bg)
                        .clickable {
                            if (icon != selected) {
                                AppIcon.set(ctx, icon)
                                selected = icon
                                Toast.makeText(ctx, "Icon changed. Your home screen may take a few seconds to update.", Toast.LENGTH_LONG).show()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Image(painterResource(icon.fg), icon.label, Modifier.fillMaxSize().scale(1.5f)) }
                Spacer(Modifier.height(4.dp))
                Text(icon.label, fontSize = 12.sp, color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ------------------------------------------------------------------------------------- message rules

@Composable
fun MessageRulesScreen(vm: MainViewModel, onBack: () -> Unit) {
    val senders by vm.blockedSenders.collectAsStateWithLifecycle()
    val keywords by vm.blockedKeywords.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    var rules by remember { mutableStateOf<List<Pair<Conversation, MessageClassifier.Tab>>>(emptyList()) }
    var newKeyword by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(conversations) { rules = vm.threadRules() }

    LargeScaffold("Message rules", onBack) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item { SectionHeader("Always show in tab") }
            if (rules.isEmpty()) item {
                Text(
                    "Long-press a conversation in the inbox and choose “Always show in…” to add a rule.",
                    Modifier.padding(start = 72.dp, end = 22.dp, bottom = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(rules, key = { it.first.threadId }) { (c, tab) ->
                RuleRow(c.sender.header ?: c.title, "→ ${tab.name.lowercase().replaceFirstChar { it.uppercase() }}") { vm.clearThreadRule(c.threadId) }
            }

            item { SectionHeader("Blocked words") }
            item {
                Row(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newKeyword, { newKeyword = it }, Modifier.weight(1f), label = { Text("Block messages containing…") }, singleLine = true, shape = CircleShape)
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(onClick = { vm.addKeyword(newKeyword); newKeyword = "" }, enabled = newKeyword.isNotBlank()) { Text("Add") }
                }
            }
            if (keywords.isNotEmpty()) item {
                FlowRow(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    keywords.forEach { k ->
                        InputChip(selected = false, onClick = { vm.removeKeyword(k.keyword) }, label = { Text(k.keyword) },
                            trailingIcon = { Icon(Icons.Default.Close, "Remove") }, shape = CircleShape)
                    }
                }
            }

            item { SectionHeader("Blocked senders") }
            if (senders.isEmpty()) item {
                Text("No blocked senders", Modifier.padding(start = 72.dp, bottom = 8.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(senders, key = { "b" + it.address }) { s -> RuleRow(s.address, "Blocked", action = "Unblock") { vm.unblock(s.address) } }
        }
    }
}

@Composable
private fun RuleRow(title: String, value: String, action: String = "Remove", onAction: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(title, size = 36)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onAction) { Text(action) }
        }
        HorizontalDivider(Modifier.padding(start = 72.dp, end = 22.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

// ------------------------------------------------------------------------------------- spam & starred

@Composable
fun SpamScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val all by vm.conversations.collectAsStateWithLifecycle()
    val spam = all.filter { it.blocked }
    LargeScaffold("Spam & blocked", onBack, actions = {
        if (spam.isNotEmpty()) TextButton(onClick = { spam.forEach { vm.delete(it.threadId) } }) { Text("Delete all") }
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (spam.isEmpty()) item { Text("Nothing blocked", Modifier.padding(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(spam, key = { it.threadId }) { c ->
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { openThread(c.threadId) }.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(c.sender.header ?: c.title, size = 44)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.title, style = MaterialTheme.typography.titleMedium)
                            Text(c.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.unblock(c.address) }) { Text("Not spam") }
                    }
                    HorizontalDivider(Modifier.padding(start = 78.dp, end = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
