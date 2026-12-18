@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sift.sms.ui.settings

import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import app.sift.sms.ui.theme.THEME_SWATCHES
import app.sift.sms.ui.common.ListDensity
import androidx.compose.material.icons.outlined.ViewAgenda
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings as SysSettings
import android.provider.Telephony
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.material.icons.outlined.Block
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
import androidx.compose.material.icons.outlined.Visibility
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
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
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

/** File pickers that hide cloud locations: backups stay on the phone (or SD card / USB). */
private class LocalOnlyCreateDocument(mime: String) : ActivityResultContracts.CreateDocument(mime) {
    override fun createIntent(context: android.content.Context, input: String) =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

private class LocalOnlyOpenDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: android.content.Context, input: Array<String>) =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
private fun BackupNotice() {
    Surface(border = app.sift.sms.ui.theme.wireStroke(), 
        shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.CloudOff, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("No cloud backup, by design", fontWeight = FontWeight.SemiBold)
                    Text(
                        "To keep your messages private, Sift has no internet access, so it never uploads anything. Backups are saved only to this phone, SD card or USB drive. To keep a copy elsewhere, move the file yourself, for example with the Files app.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.PhonelinkLock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Your phone's backup still covers messages", fontWeight = FontWeight.SemiBold)
                    Text(
                        "SMS and MMS are stored by Android, not inside Sift, so your phone's Google backup (SMS & MMS) includes them if it's turned on. Sift's reminders, rules and settings are only in Sift's own backup.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Bin isn't included", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Messages in the Bin are not backed up. Restore anything you want to keep before backing up.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Settings → About → "Is my data safe?" Keep in line with the privacy policy. */
private val SAFE_POINTS = listOf(
    "No internet access" to "Sift doesn't have Android's internet permission, so it can't send your messages anywhere.",
    "Everything stays on your phone" to "Sorting, OTPs, Finance and reminders are worked out on your phone. No account, no ads, no tracking.",
    "Backups are yours" to "A backup is a file saved where you choose. You can protect it with a password.",
    "Only while it's your SMS app" to "If another app becomes your default SMS app, Sift stops reading messages until you switch back.",
    "Locks if you want" to "App lock, Finance lock, blocked screenshots and hidden lock-screen notifications are in Settings → Security.",
    "Check it yourself" to "On Sift's Play Store page, open About this app → App permissions. Network access isn't listed, because Sift doesn't have it.",
    "Questions?" to "Write to vstechlabs.apps@gmail.com. We read every message.",
)

private const val PRIVACY_URL = "https://vstechlabs-apps.github.io/sift/privacy.html"
private const val CONTACT_EMAIL = "vstechlabs.apps@gmail.com"

@Composable
private fun PasswordDialog(title: String, confirm: Boolean, note: String, onDismiss: () -> Unit, onOk: (CharArray) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val tooShort = confirm && pw.length < 6
    val mismatch = confirm && pw2.isNotEmpty() && pw != pw2
    val ok = pw.isNotEmpty() && !tooShort && (!confirm || pw == pw2)
    val vt = if (show) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true, visualTransformation = vt,
                    supportingText = if (confirm) ({ Text("At least 6 characters") }) else null,
                    trailingIcon = { IconButton(onClick = { show = !show }) { Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, "Show") } })
                if (confirm) OutlinedTextField(pw2, { pw2 = it }, label = { Text("Confirm password") }, singleLine = true, visualTransformation = vt,
                    isError = mismatch, supportingText = if (mismatch) ({ Text("Passwords don't match") }) else null)
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { onOk(pw.toCharArray()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Settings tabs: short pages instead of one long scroll. */
private val SETTINGS_TABS = listOf(
    "General" to Icons.Outlined.Tune,
    "Messages" to Icons.Outlined.ChatBubbleOutline,
    "OTPs & alerts" to Icons.Outlined.NotificationsNone,
    "Security" to Icons.Outlined.Shield,
    "Backup" to Icons.Outlined.CloudUpload,
)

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

private val LOCK_DELAYS = linkedMapOf(0 to "Immediately", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes")
private val LOCK_HIDE = linkedMapOf("OTP" to "Hide OTP codes", "ALL" to "Hide all message text", "OFF" to "Show everything")

private val OTP_NOTIF_CLEAR = linkedMapOf(1 to "1 minute", 3 to "3 minutes", 5 to "5 minutes", 10 to "10 minutes", 0 to "Never")

private val PROMO_CLEAN = linkedMapOf(7 to "7 days", 15 to "15 days", 30 to "30 days")

/** Themes bottom sheet like SMS Organizer: gradient swatches, radio buttons, Cancel / Apply. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSheet(current: String, onApply: (String) -> Unit, onDismiss: () -> Unit) {
    var pick by remember { mutableStateOf(current) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val themes = THEME_LABELS.entries.filter { it.key != "SYSTEM" || Build.VERSION.SDK_INT >= 31 }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text("Themes", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(themes.size) { i ->
                    val (key, label) = themes[i]
                    val colors = THEME_SWATCHES[key] ?: listOf(Color.Gray, Color.DarkGray)
                    Row(
                        Modifier.fillMaxWidth().clickable { pick = key }.padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape)
                                .background(if (colors.size > 2) Brush.sweepGradient(colors + colors.first()) else Brush.linearGradient(colors))
                                .border(if (pick == key) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Spacer(Modifier.width(18.dp))
                        Text(label, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        RadioButton(selected = pick == key, onClick = { pick = key })
                    }
                    if (i < themes.lastIndex) HorizontalDivider(Modifier.padding(start = 90.dp, end = 24.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { onApply(pick); onDismiss() }) { Text("Apply") }
                }
            }
        }
    }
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
    val sims = remember { ctx.sift.repo.sims() }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }

    // Backup: choose Standard or Encrypted, then where to save. Restore asks for the password only when needed.
    var backupPassword by remember { mutableStateOf<CharArray?>(null) }
    var askBackupKind by remember { mutableStateOf(false) }
    var askNewPassword by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(LocalOnlyCreateDocument("application/octet-stream")) { uri ->
        val pw = backupPassword; backupPassword = null
        if (uri != null) vm.exportBackup(uri, pw) else pw?.fill(' ')
    }
    val importLauncher = rememberLauncherForActivityResult(LocalOnlyOpenDocument()) { uri ->
        uri?.let { u -> vm.checkEncrypted(u) { enc -> if (enc) restoreUri = u else vm.importBackup(u) } }
    }
    val csvLauncher = rememberLauncherForActivityResult(LocalOnlyCreateDocument("text/csv")) { uri -> uri?.let { vm.exportAllMessagesCsv(it) } }
    fun stamp() = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ENGLISH).format(Date())
    fun launchExport(encrypted: Boolean) {
        runCatching { exportLauncher.launch("sift-backup-" + stamp() + if (encrypted) ".siftbak" else ".xml") }
            .onFailure { Toast.makeText(ctx, "Couldn't open the file picker: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    if (askBackupKind) AlertDialog(
        onDismissRequest = { askBackupKind = false },
        title = { Text("Back up messages") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(border = app.sift.sms.ui.theme.wireStroke(), onClick = { askBackupKind = false; launchExport(false) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Standard (.xml)", fontWeight = FontWeight.SemiBold)
                        Text("Opens in Sift and other SMS backup apps. Anyone with the file can read it.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(border = app.sift.sms.ui.theme.wireStroke(), onClick = { askBackupKind = false; askNewPassword = true }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Encrypted (.siftbak) · recommended", fontWeight = FontWeight.SemiBold)
                        Text("Locked with a password you choose (AES-256). Only Sift SMS can restore it.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = { askBackupKind = false }) { Text("Cancel") } },
    )
    if (askNewPassword) PasswordDialog(
        title = "Set a backup password", confirm = true,
        note = "You'll need this password to restore. It can't be recovered if you forget it.",
        onDismiss = { askNewPassword = false },
        onOk = { pw -> askNewPassword = false; backupPassword = pw; launchExport(true) },
    )
    restoreUri?.let { u ->
        PasswordDialog(
            title = "Enter backup password", confirm = false, note = "This backup is password-protected.",
            onDismiss = { restoreUri = null },
            onOk = { pw -> restoreUri = null; vm.importBackup(u, pw) },
        )
    }

    // Tabs swipe like the inbox: the chips and the pages share one pager.
    val pager = androidx.compose.foundation.pager.rememberPagerState { SETTINGS_TABS.size }
    val tabScope = rememberCoroutineScope()
    LargeScaffold("Settings", onBack) { padding ->
      Column(Modifier.padding(padding).fillMaxSize()) {
        val chipScroll = rememberScrollState()
        // Keep the selected chip in view when swiping to the last tabs.
        LaunchedEffect(pager.currentPage) { chipScroll.animateScrollTo(chipScroll.maxValue * pager.currentPage / (SETTINGS_TABS.size - 1)) }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(chipScroll).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SETTINGS_TABS.forEachIndexed { i, (label, icon) ->
                FilterChip(
                    selected = pager.currentPage == i, onClick = { tabScope.launch { pager.animateScrollToPage(i) } }, shape = CircleShape,
                    label = { Text(label) },
                    leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { it }, verticalAlignment = Alignment.Top) { tab ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        // (No "App status" row: when Sift isn't the default SMS app, the whole app shows the "paused" screen.)
            if (tab == 0) {
            item { SectionHeader("Appearance") }
            item { FlatRow(Icons.Outlined.Palette, "Theme", value = THEME_LABELS[p.theme]?.substringBefore(" (") ?: "Midnight", onClick = { dialog = "theme" }) }
            item {
                FlatRow(
                    Icons.Outlined.DarkMode, "Dark mode",
                    value = if (p.theme == "ONYX") "Always on with Onyx" else mapOf("SYSTEM" to "Use system", "LIGHT" to "Off", "DARK" to "On")[p.darkMode],
                    onClick = { if (p.theme == "ONYX") Toast.makeText(ctx, "Onyx is always dark. Pick another theme for light mode.", Toast.LENGTH_SHORT).show() else dialog = "dark" },
                )
            }
            item {
                FlatRow(Icons.Outlined.ViewAgenda, "Display density", "How many chats fit on the screen",
                    value = ListDensity.of(p.density).label, onClick = { dialog = "density" })
            }
            item { FlatRow(Icons.Outlined.Apps, "App icon", "Icon on your home screen", value = AppIcon.current(ctx).label, onClick = { dialog = "icon" }) }
            item { SectionHeader("Navigation") }
            item {
                FlatRow(
                    Icons.Outlined.SwapHoriz, "Swipe to change tabs", "Turn off to swipe chats for quick actions instead",
                    checked = p.swipeMode == "TABS",
                    onClick = { vm.updatePrefs { it.copy(swipeMode = if (it.swipeMode == "TABS") "ACTIONS" else "TABS") } },
                )
            }
            if (p.swipeMode != "TABS") {
                item { FlatRow(Icons.Outlined.SwapHoriz, "Swipe a chat left", value = SWIPE_LABELS[p.swipeLeft], onClick = { dialog = "swipeLeft" }) }
                item { FlatRow(Icons.Outlined.SwapHoriz, "Swipe a chat right", value = SWIPE_LABELS[p.swipeRight], onClick = { dialog = "swipeRight" }) }
            }

            }
            if (tab == 1) {
            item { SectionHeader("Messages") }
            item {
                FlatRow(
                    Icons.Outlined.SimCard, "Send from SIM",
                    value = sims.firstOrNull { it.subId == p.defaultSubId }?.label ?: "Phone default",
                    onClick = { dialog = "sim" },
                )
            }
            item {
                FlatRow(Icons.AutoMirrored.Outlined.Chat, "Show quick replies", "One-tap replies in personal chats", checked = p.quickReplies,
                    onClick = { vm.updatePrefs { it.copy(quickReplies = !it.quickReplies) } })
            }
            if (p.quickReplies) item {
                FlatRow(Icons.AutoMirrored.Outlined.Chat, "Edit quick replies", value = "${p.quickReplyList.size} saved", onClick = { dialog = "replies" })
            }
            item { FlatRow(Icons.Outlined.Rule, "Message rules", "Senders moved to a tab, blocked senders and words", onClick = openRules) }
            item {
                FlatRow(Icons.Outlined.DeleteSweep, "Clean up old promotions", "Moves old offer SMS to Bin. Bank, bill and OTP messages are kept",
                    checked = p.promoCleanDays > 0,
                    onClick = { vm.updatePrefs { it.copy(promoCleanDays = if (it.promoCleanDays > 0) 0 else 30) } })
            }
            if (p.promoCleanDays > 0) item {
                FlatRow(Icons.Outlined.Timer, "Clean up after", value = PROMO_CLEAN[p.promoCleanDays] ?: "${p.promoCleanDays} days",
                    onClick = { dialog = "promoClean" })
            }
            item {
                FlatRow(Icons.Outlined.VisibilityOff, "Hide spam from tabs", "Possible scams and blocked chats show only in Spam & blocked", checked = p.hideBlocked,
                    onClick = { vm.updatePrefs { it.copy(hideBlocked = !it.hideBlocked) } })
            }

            }
            if (tab == 2) {
            item { SectionHeader("OTPs") }
            item {
                FlatRow(Icons.Outlined.ContentCopy, "Auto-copy OTP", "Copy the code as soon as it arrives", checked = p.otpAutoCopy,
                    onClick = { vm.updatePrefs { it.copy(otpAutoCopy = !it.otpAutoCopy) } })
            }
            item {
                FlatRow(Icons.Outlined.Timer, "Clear OTP notification after",
                    "${OTP_NOTIF_CLEAR[p.otpNotifClearMin] ?: "${p.otpNotifClearMin} minutes"} · the message stays in the chat",
                    onClick = { dialog = "otpNotif" })
            }
            item {
                FlatRow(Icons.Outlined.DeleteSweep, "Auto-delete old OTPs", "Deleted for good, not moved to Bin. Starred OTPs are kept", checked = p.otpAutoDelete,
                    onClick = { vm.updatePrefs { it.copy(otpAutoDelete = !it.otpAutoDelete) } })
            }
            if (p.otpAutoDelete) item {
                FlatRow(
                    Icons.Outlined.Timer, "Delete OTPs after",
                    value = mapOf(24 to "1 day", 48 to "2 days", 168 to "7 days", 720 to "30 days")[p.otpRetentionHours] ?: "${p.otpRetentionHours} h",
                    onClick = { dialog = "otp" },
                )
            }

            }
            if (tab == 2) {
            item { SectionHeader("Notifications") }
            item {
                FlatRow(Icons.Outlined.NotificationsOff, "Silence promotions", "No alerts for offers and marketing SMS", checked = p.silentPromotions,
                    onClick = { vm.updatePrefs { it.copy(silentPromotions = !it.silentPromotions) } })
            }
            item {
                FlatRow(Icons.Outlined.Notifications, "Notification sounds", "Sound and vibration for each kind of message (Android settings)", onClick = {
                    ctx.startActivity(Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SysSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                })
            }

            }
            if (tab == 3) {
            item { SectionHeader("Security & privacy") }
            item {
                FlatRow(Icons.Outlined.Lock, "App lock", "Ask for fingerprint or screen lock to open Sift", checked = p.appLock, onClick = {
                    val act = ctx as? FragmentActivity ?: return@FlatRow
                    Security.authenticate(act, if (p.appLock) "Turn off app lock" else "Turn on app lock") { ok ->
                        if (ok) vm.updatePrefs { it.copy(appLock = !it.appLock) }
                    }
                })
            }
            if (p.appLock || p.financeLock) item {
                FlatRow(Icons.Outlined.Timer, "Ask again after leaving Sift", LOCK_DELAYS[p.lockDelaySec] ?: "Immediately", onClick = { dialog = "lockDelay" })
            }
            if (!p.appLock) item {
                FlatRow(Icons.Outlined.Security, "Lock Finance", "Ask for fingerprint or screen lock to open Finance", checked = p.financeLock, onClick = {
                    val act = ctx as? FragmentActivity ?: return@FlatRow
                    Security.authenticate(act, if (p.financeLock) "Turn off Finance lock" else "Turn on Finance lock") { ok ->
                        if (ok) vm.updatePrefs { it.copy(financeLock = !it.financeLock) }
                    }
                })
            }

            item {
                FlatRow(Icons.Outlined.ScreenLockPortrait, "Block screenshots & app preview", "Hides Sift in screenshots, screen recording and recent apps",
                    checked = p.secureScreen, onClick = { vm.updatePrefs { it.copy(secureScreen = !it.secureScreen) } })
            }
            item {
                FlatRow(Icons.Outlined.VisibilityOff, "Lock screen notifications", LOCK_HIDE[p.lockScreenHide] ?: "Hide OTP codes", onClick = { dialog = "lockHide" })
            }
            item {
                FlatRow(Icons.Outlined.GppMaybe, "Scam protection", "Flags possible scams, moves them to Spam, disables their links and blocks APK files",
                    checked = p.scamGuard, onClick = { vm.updatePrefs { it.copy(scamGuard = !it.scamGuard) } })
            }
            if (p.scamGuard) item {
                FlatRow(Icons.Outlined.Shield, "Silence & block clear scams", "For the clearest scams, also block the number and skip the notification",
                    checked = p.autoBlockScams, onClick = { vm.updatePrefs { it.copy(autoBlockScams = !it.autoBlockScams) } })
            }
            item {
                FlatRow(Icons.Outlined.Block, "Block at phone level too", "Blocked numbers also can't call or text you in any app", checked = p.phoneBlock,
                    onClick = { vm.updatePrefs { it.copy(phoneBlock = !it.phoneBlock) } })
            }

            }
            if (tab == 4) {
            item { SectionHeader("Backup & restore") }
            item { BackupNotice() }
            item {
                FlatRow(Icons.Outlined.CloudUpload, "Back up messages", "Saved as a file where you choose. Password protection is optional", onClick = { askBackupKind = true })
            }
            item {
                FlatRow(Icons.Outlined.CloudDownload, "Restore from file", "Sift backups (with or without a password) or “SMS Backup & Restore” files. Duplicates are skipped",
                    onClick = {
                        runCatching { importLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) }
                            .onFailure { Toast.makeText(ctx, "Couldn't open the file picker: ${it.message}", Toast.LENGTH_LONG).show() }
                    })
            }
            item {
                FlatRow(Icons.Outlined.TableChart, "Export messages as CSV", "A copy to open in Excel or Sheets. It can't be restored into Sift", onClick = {
                    runCatching { csvLauncher.launch("sift-messages-" + stamp() + ".csv") }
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

            }
            if (tab == 0) {
            item { SectionHeader("About") }
            item { FlatRow(Icons.Outlined.Lock, "Is my data safe?", "No internet permission. Messages never leave your phone.", onClick = { dialog = "safe" }) }
            item {
                FlatRow(Icons.Outlined.Policy, "Privacy policy", "Opens in your browser", onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PRIVACY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure { Toast.makeText(ctx, PRIVACY_URL, Toast.LENGTH_LONG).show() }
                })
            }
            item { FlatRow(Icons.Outlined.Email, "Contact", CONTACT_EMAIL, onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$CONTACT_EMAIL")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) }
            item { FlatRow(Icons.Outlined.Info, "Version", value = version) }
            item { FlatRow(Icons.Outlined.CheckCircle, "Open source licences", "Android Jetpack, Material Components (Apache 2.0)") }
            }
        }
        }
      }
    }

    when (dialog) {
        "theme" -> ThemeSheet(p.theme, onApply = { k -> vm.updatePrefs { it.copy(theme = k) } }, onDismiss = { dialog = null })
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
            "Delete OTPs after", listOf("24" to "1 day", "48" to "2 days", "168" to "7 days", "720" to "30 days"),
            p.otpRetentionHours.toString(), { k -> vm.updatePrefs { it.copy(otpRetentionHours = k.toInt()) } }, { dialog = null },
        )
        "icon" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("App icon") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { IconPicker() } }, // 12 icons: scrolls on small screens
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } },
        )
        "density" -> ChoiceDialog(
            "Display density",
            listOf(
                "MINI" to "Extra compact · smallest",
                "COMPACT" to "Compact · default",
                "COZY" to "Comfortable · category chips",
                "ROOMY" to "Roomy · largest",
            ),
            ListDensity.of(p.density).name, { k -> vm.updatePrefs { it.copy(density = k) } }, { dialog = null },
        )
        "lockDelay" -> ChoiceDialog(
            "Ask again after leaving Sift", LOCK_DELAYS.entries.map { it.key.toString() to it.value },
            p.lockDelaySec.toString(), { k -> vm.updatePrefs { it.copy(lockDelaySec = k.toInt()) } }, { dialog = null },
        )
        "lockHide" -> ChoiceDialog(
            "Lock screen notifications", LOCK_HIDE.entries.map { it.key to it.value },
            p.lockScreenHide, { k -> vm.updatePrefs { it.copy(lockScreenHide = k) } }, { dialog = null },
        )
        "otpNotif" -> ChoiceDialog(
            "Clear OTP notification after", OTP_NOTIF_CLEAR.entries.map { it.key.toString() to it.value },
            p.otpNotifClearMin.toString(), { k -> vm.updatePrefs { it.copy(otpNotifClearMin = k.toInt()) } }, { dialog = null },
        )
        "promoClean" -> ChoiceDialog(
            "Clean up promotions after", PROMO_CLEAN.entries.map { it.key.toString() to it.value },
            p.promoCleanDays.toString(), { k -> vm.updatePrefs { it.copy(promoCleanDays = k.toInt()) } }, { dialog = null },
        )
        "safe" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Is my data safe?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SAFE_POINTS.forEach { (q, a) ->
                        Column {
                            Text(q, fontWeight = FontWeight.SemiBold)
                            Text(a, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("OK") } },
        )
        "replies" -> QuickRepliesDialog(p.quickReplyList, onSave = { list -> vm.updatePrefs { it.copy(quickReplyList = list) } }, onDismiss = { dialog = null })
    }
}

@Composable
private fun QuickRepliesDialog(current: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    // One row per reply: tap to edit, ✕ to remove, field at the bottom to add. Order on screen = saved order;
    // in chats, the ones used most recently move to the front by themselves.
    val replies = remember { androidx.compose.runtime.mutableStateListOf<String>().apply { addAll(current) } }
    var editing by remember { mutableStateOf(-1) }
    var editText by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf("") }
    val max = 20
    fun commitEdit() {
        if (editing in replies.indices) {
            val t = editText.trim()
            if (t.isEmpty()) replies.removeAt(editing) else if (t !in replies || replies[editing] == t) replies[editing] = t
        }
        editing = -1
    }
    fun add() {
        val t = newText.trim()
        if (t.isNotEmpty() && t !in replies && replies.size < max) replies.add(t)
        newText = ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick replies") },
        text = {
            Column {
                Text("Tap a reply to edit it. The ones you use most show first in chats.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(replies.size) { i ->
                        if (editing == i) {
                            OutlinedTextField(
                                editText, { if (it.length <= 60) editText = it }, Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { commitEdit() }),
                                trailingIcon = { IconButton(onClick = { commitEdit() }) { Icon(Icons.Outlined.Check, "Done") } },
                            )
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clickable { commitEdit(); editing = i; editText = replies[i] }.padding(start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(replies[i], Modifier.weight(1f).padding(vertical = 12.dp), fontSize = 15.sp)
                                IconButton(onClick = { if (editing > i) editing--; replies.removeAt(i) }) {
                                    Icon(Icons.Outlined.Close, "Remove ${replies[i]}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (replies.size < max) OutlinedTextField(
                    newText, { if (it.length <= 60) newText = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Add a reply") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                    trailingIcon = { IconButton(onClick = { add() }, enabled = newText.isNotBlank()) { Icon(Icons.Outlined.Add, "Add") } },
                ) else Text("Up to $max replies", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { editing = -1; replies.clear(); replies.addAll(DEFAULT_QUICK_REPLIES) }) { Text("Reset to defaults") }
            }
        },
        confirmButton = {
            TextButton(onClick = { commitEdit(); add(); onSave(replies.toList()); onDismiss() }) { Text("Save") }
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
                    "Long-press a conversation in the inbox and tap Move to (folder icon) to add a rule.",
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
    val ctx = LocalContext.current
    val all by vm.conversations.collectAsStateWithLifecycle()
    val spam = all.filter { it.isSpam && !it.archived }
    var confirmAll by remember { mutableStateOf(false) }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text("Delete ${spam.size} conversation${if (spam.size > 1) "s" else ""}?") },
        text = { Text("They'll be moved to Bin and can be restored for 30 days.") },
        confirmButton = {
            TextButton(onClick = { confirmAll = false; spam.forEach { vm.delete(it.threadId) } }) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
    )
    LargeScaffold("Spam & blocked", onBack, actions = {
        if (spam.isNotEmpty()) TextButton(onClick = { confirmAll = true }) { Text("Delete all") }
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (spam.isEmpty()) item { EmptyState(Art.SPAM, "You're protected", "No spam or blocked messages right now.") }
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
                            Spacer(Modifier.height(4.dp))
                            if (c.blocked) Text("Blocked", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                            else app.sift.sms.ui.inbox.ScamChip()
                        }
                        TextButton(onClick = { vm.notSpam(c) }) { Text("Not spam") }
                        IconButton(onClick = {
                            vm.delete(c.threadId)
                            Toast.makeText(ctx, "Moved to Bin", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Outlined.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error) }
                    }
                    HorizontalDivider(Modifier.padding(start = 78.dp, end = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
