@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.sift.sms.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import app.sift.sms.ui.common.AppIcon
import android.provider.Settings as SysSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.GroupedItem
import app.sift.sms.ui.common.SectionLabel
import app.sift.sms.ui.common.formatTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun SettingRow(
    index: Int, count: Int, icon: ImageVector, title: String, subtitle: String?,
    checked: Boolean? = null, onClick: () -> Unit, trailing: @Composable (() -> Unit)? = null,
) {
    GroupedItem(index, count, onClick = onClick) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (checked != null) Switch(checked, { onClick() })
        trailing?.invoke()
    }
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

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p by vm.prefs.collectAsStateWithLifecycle()
    val senders by vm.blockedSenders.collectAsStateWithLifecycle()
    val keywords by vm.blockedKeywords.collectAsStateWithLifecycle()
    val backup by vm.backup.collectAsStateWithLifecycle()
    var newKeyword by rememberSaveable { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/xml")) { uri ->
        uri?.let { vm.exportBackup(it) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importBackup(it) }
    }

    LargeScaffold("Settings", onBack) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item { SectionLabel("App icon") }
            item { IconPicker() }
            item { SectionLabel("OTPs") }
            item {
                SettingRow(0, 2, Icons.Default.DeleteSweep, "Auto-delete old OTPs", "Starred OTPs are kept", p.otpAutoDelete,
                    onClick = { vm.updatePrefs { it.copy(otpAutoDelete = !it.otpAutoDelete) } })
            }
            item {
                SettingRow(1, 2, Icons.Default.ContentCopy, "Auto-copy OTP", "Copy the code as soon as it arrives", p.otpAutoCopy,
                    onClick = { vm.updatePrefs { it.copy(otpAutoCopy = !it.otpAutoCopy) } })
            }
            if (p.otpAutoDelete) item {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Delete after", Modifier.align(Alignment.CenterVertically), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(24 to "1 day", 48 to "2 days", 168 to "7 days").forEach { (h, label) ->
                        FilterChip(selected = p.otpRetentionHours == h, onClick = { vm.updatePrefs { it.copy(otpRetentionHours = h) } }, label = { Text(label) }, shape = CircleShape)
                    }
                }
            }

            item { SectionLabel("Notifications") }
            item {
                SettingRow(0, 2, Icons.Default.NotificationsOff, "Silence promotions", "No alerts for offers and marketing SMS", p.silentPromotions,
                    onClick = { vm.updatePrefs { it.copy(silentPromotions = !it.silentPromotions) } })
            }
            item {
                SettingRow(1, 2, Icons.Default.Notifications, "Sounds & vibration", "Per category: personal, OTPs, bills, promotions",
                    onClick = {
                        ctx.startActivity(Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SysSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                    })
            }

            item { SectionLabel("Backup & restore") }
            item {
                SettingRow(0, 2, Icons.Default.CloudUpload, "Back up messages", "Save all SMS & MMS to a file (Drive, phone, USB)",
                    onClick = {
                        val name = "sift-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.ENGLISH).format(Date()) + ".xml"
                        exportLauncher.launch(name)
                    })
            }
            item {
                SettingRow(1, 2, Icons.Default.CloudDownload, "Restore from file", "Sift or “SMS Backup & Restore” .xml files; duplicates are skipped",
                    onClick = { importLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) })
            }
            if (backup.running || backup.result != null) item {
                Column(Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) {
                    if (backup.running) {
                        Text("${backup.label}… ${backup.done}${if (backup.total > 0) " / ${backup.total}" else ""}", fontSize = 13.sp)
                        Spacer(Modifier.padding(top = 6.dp))
                        if (backup.total > 0) LinearProgressIndicator(progress = { backup.done.toFloat() / backup.total }, Modifier.fillMaxWidth())
                        else LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else backup.result?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }

            item { SectionLabel("Blocking") }
            item {
                SettingRow(0, 1, Icons.Default.VisibilityOff, "Hide blocked from inbox", "Blocked senders go to Spam & blocked", p.hideBlocked,
                    onClick = { vm.updatePrefs { it.copy(hideBlocked = !it.hideBlocked) } })
            }
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        newKeyword, { newKeyword = it }, Modifier.weight(1f),
                        label = { Text("Block messages containing…") }, singleLine = true, shape = CircleShape,
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(onClick = { vm.addKeyword(newKeyword); newKeyword = "" }, enabled = newKeyword.isNotBlank()) { Text("Add") }
                }
            }
            if (keywords.isNotEmpty()) item {
                FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    keywords.forEach { k ->
                        InputChip(
                            selected = false, onClick = { vm.removeKeyword(k.keyword) }, label = { Text(k.keyword) },
                            trailingIcon = { Icon(Icons.Default.Close, "Remove") }, shape = CircleShape,
                        )
                    }
                }
            }
            if (senders.isNotEmpty()) {
                item { SectionLabel("Blocked senders") }
                itemsIndexed(senders, key = { _, s -> s.address }) { i, s ->
                    GroupedItem(i, senders.size) {
                        Avatar(s.address, size = 36)
                        Spacer(Modifier.width(14.dp))
                        Text(s.address, Modifier.weight(1f))
                        TextButton(onClick = { vm.unblock(s.address) }) { Text("Unblock") }
                    }
                }
            }

            item { SectionLabel("Privacy") }
            item {
                SettingRow(0, 1, Icons.Default.Lock, "Fully offline", "Sift has no internet permission. Messages never leave your phone.", onClick = {})
            }
        }
    }
}

@Composable
private fun IconPicker() {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(AppIcon.current(ctx)) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppIcon.entries.forEach { icon ->
            val isSel = icon == selected
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(68.dp)
                        .border(if (isSel) 3.dp else 0.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(22.dp))
                        .padding(4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(icon.bg)
                        .clickable {
                            if (icon != selected) {
                                AppIcon.set(ctx, icon)
                                selected = icon
                                Toast.makeText(ctx, "Icon changed. It may take a few seconds to update on your home screen.", Toast.LENGTH_LONG).show()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(icon.fg), icon.label, Modifier.fillMaxSize().scale(1.5f))
                }
                Spacer(Modifier.height(6.dp))
                Text(icon.label, fontSize = 12.sp, color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun SpamScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val all by vm.conversations.collectAsStateWithLifecycle()
    val spam = all.filter { it.blocked }
    LargeScaffold("Spam & blocked", onBack, actions = {
        if (spam.isNotEmpty()) TextButton(onClick = { spam.forEach { vm.delete(it.threadId) } }) { Text("Delete all") }
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
            if (spam.isEmpty()) item { Text("Nothing blocked", Modifier.padding(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(spam, key = { _, c -> c.threadId }) { i, c ->
                GroupedItem(i, spam.size, onClick = { openThread(c.threadId) }) {
                    Avatar(c.sender.header ?: c.title, size = 44)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.sender.header ?: c.title, style = MaterialTheme.typography.titleMedium)
                        Text(c.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { vm.unblock(c.address) }) { Text("Not spam") }
                }
            }
        }
    }
}

@Composable
fun StarredScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val starred by vm.starred.collectAsStateWithLifecycle()
    LargeScaffold("Starred", onBack) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
            if (starred.isEmpty()) item {
                Text("Long-press a message and choose Star to keep it here.", Modifier.padding(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(starred, key = { _, s -> s.smsId }) { i, s ->
                GroupedItem(i, starred.size, onClick = { openThread(s.threadId) }) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.address} · ${formatTime(s.date)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(s.body, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.unstar(s.smsId) }) { Icon(Icons.Default.Close, "Unstar") }
                }
            }
        }
    }
}
