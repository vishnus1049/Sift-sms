package app.sift.sms.ui.settings

import android.content.Intent
import android.provider.Settings as SysSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.formatTime

@Composable
private fun Section(title: String) =
    Text(title, Modifier.padding(16.dp, 20.dp, 16.dp, 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(16.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
        }
        Switch(checked, onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p by vm.prefs.collectAsStateWithLifecycle()
    val senders by vm.blockedSenders.collectAsStateWithLifecycle()
    val keywords by vm.blockedKeywords.collectAsStateWithLifecycle()
    var newKeyword by rememberSaveable { mutableStateOf("") }

    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = { Text("Settings") },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item { Section("OTPs") }
            item {
                SwitchRow("Auto-delete old OTPs", "Remove OTP messages after they expire. Starred ones are kept.", p.otpAutoDelete) { v ->
                    vm.updatePrefs { it.copy(otpAutoDelete = v) }
                }
            }
            if (p.otpAutoDelete) item {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(24 to "24 hours", 48 to "2 days", 168 to "7 days").forEach { (h, label) ->
                        FilterChip(selected = p.otpRetentionHours == h, onClick = { vm.updatePrefs { it.copy(otpRetentionHours = h) } }, label = { Text(label) })
                    }
                }
            }
            item {
                SwitchRow("Auto-copy OTP", "Copy the code to clipboard as soon as it arrives", p.otpAutoCopy) { v ->
                    vm.updatePrefs { it.copy(otpAutoCopy = v) }
                }
            }

            item { Section("Notifications") }
            item {
                SwitchRow("Silence promotions", "No alerts for offers and marketing SMS", p.silentPromotions) { v ->
                    vm.updatePrefs { it.copy(silentPromotions = v) }
                }
            }
            item {
                TextButton(onClick = {
                    ctx.startActivity(Intent(SysSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(SysSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                }, Modifier.padding(horizontal = 8.dp)) { Text("Sound & vibration per category…") }
            }

            item { Section("Blocking") }
            item {
                SwitchRow("Hide blocked from inbox", "Blocked senders go to Spam & blocked", p.hideBlocked) { v ->
                    vm.updatePrefs { it.copy(hideBlocked = v) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newKeyword, { newKeyword = it }, Modifier.weight(1f), label = { Text("Block messages containing…") }, singleLine = true)
                    TextButton(onClick = { vm.addKeyword(newKeyword); newKeyword = "" }, enabled = newKeyword.isNotBlank()) { Text("Add") }
                }
            }
            if (keywords.isNotEmpty()) item {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    keywords.forEach { k ->
                        InputChip(selected = false, onClick = { vm.removeKeyword(k.keyword) }, label = { Text(k.keyword) },
                            trailingIcon = { Icon(Icons.Default.Close, "Remove") })
                    }
                }
            }
            if (senders.isEmpty()) item {
                Text("No blocked senders", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.outline)
            }
            items(senders, key = { it.address }) { s ->
                Row(Modifier.fillMaxWidth().padding(16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.address, Modifier.weight(1f))
                    TextButton(onClick = { vm.unblock(s.address) }) { Text("Unblock") }
                }
            }

            item { Section("Privacy") }
            item {
                Text(
                    "Sift has no internet permission. Messages are sorted on your phone and never leave it.",
                    Modifier.padding(16.dp, 4.dp, 16.dp, 32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpamScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val all by vm.conversations.collectAsStateWithLifecycle()
    val spam = all.filter { it.blocked }
    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = { Text("Spam & blocked") },
            actions = { if (spam.isNotEmpty()) TextButton(onClick = { spam.forEach { vm.delete(it.threadId) } }) { Text("Delete all") } },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (spam.isEmpty()) item { Text("Nothing blocked", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.outline) }
            items(spam, key = { it.threadId }) { c ->
                Row(Modifier.fillMaxWidth().clickable { openThread(c.threadId) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.sender.header ?: c.title)
                        Text(c.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    TextButton(onClick = { vm.unblock(c.address) }) { Text("Not spam") }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val starred by vm.starred.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = { Text("Starred") },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            if (starred.isEmpty()) item {
                Text("Long-press a message and choose Star to keep it here.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.outline)
            }
            items(starred, key = { it.smsId }) { s ->
                Row(Modifier.fillMaxWidth().clickable { openThread(s.threadId) }.padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.address} · ${formatTime(s.date)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                        Text(s.body, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.unstar(s.smsId) }) { Icon(Icons.Default.Close, "Unstar") }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}
