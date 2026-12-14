package app.sift.sms.ui.inbox

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.MessageClassifier.Tab as InboxTab
import app.sift.sms.data.Conversation
import app.sift.sms.data.MoneySummary
import app.sift.sms.data.OtpItem
import app.sift.sms.notify.Notifier
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.CategoryChip
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.theme.Credit
import app.sift.sms.ui.theme.Debit
import java.text.NumberFormat
import java.util.Locale

private enum class HomeTab(val label: String) { PERSONAL("Personal"), TRANSACTIONS("Transactions"), OTP("OTPs"), PROMOTIONS("Promotions") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    vm: MainViewModel,
    openThread: (Long) -> Unit,
    newMessage: () -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
    openSpam: () -> Unit,
    openStarred: () -> Unit,
) {
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val otps by vm.otps.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val visible = conversations.filter { !it.archived && !(prefs.hideBlocked && it.blocked) }
    val byTab = visible.groupBy { it.tab }
    val tab = HomeTab.entries[tabIndex]
    val list = when (tab) {
        HomeTab.PERSONAL -> byTab[InboxTab.PERSONAL]
        HomeTab.TRANSACTIONS -> byTab[InboxTab.TRANSACTIONS]
        HomeTab.PROMOTIONS -> byTab[InboxTab.PROMOTIONS]
        HomeTab.OTP -> null
    }.orEmpty().sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date })

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Sift", fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = openSearch) { Icon(Icons.Default.Search, "Search") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Mark all read in this tab") }, onClick = {
                                    menu = false; vm.markAllRead(list.filter { it.unread > 0 }.map { it.threadId })
                                })
                                DropdownMenuItem(text = { Text("Starred") }, onClick = { menu = false; openStarred() })
                                DropdownMenuItem(text = { Text("Spam & blocked") }, onClick = { menu = false; openSpam() })
                                DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; openSettings() })
                            }
                        }
                    },
                )
                TabRow(selectedTabIndex = tabIndex) {
                    HomeTab.entries.forEachIndexed { i, t ->
                        val unread = when (t) {
                            HomeTab.PERSONAL -> byTab[InboxTab.PERSONAL]
                            HomeTab.TRANSACTIONS -> byTab[InboxTab.TRANSACTIONS]
                            HomeTab.PROMOTIONS -> byTab[InboxTab.PROMOTIONS]
                            HomeTab.OTP -> null
                        }.orEmpty().count { it.unread > 0 }
                        Tab(selected = tabIndex == i, onClick = { tabIndex = i }, text = {
                            if (unread > 0 && t != HomeTab.PROMOTIONS) {
                                BadgedBox(badge = { Badge { Text("$unread") } }) { Text(t.label, maxLines = 1, fontSize = 13.sp) }
                            } else Text(t.label, maxLines = 1, fontSize = 13.sp)
                        })
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = newMessage) { Icon(Icons.AutoMirrored.Filled.Message, "New message") }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                tab == HomeTab.OTP -> OtpList(otps, openThread)
                list.isEmpty() -> Text("Nothing here yet", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.outline)
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                    if (tab == HomeTab.TRANSACTIONS) summary?.takeIf { it.count > 0 }?.let { s -> item { SummaryCard(s) } }
                    items(list, key = { it.threadId }) { c ->
                        ConversationRow(c, onClick = { openThread(c.threadId) }, vm = vm)
                        HorizontalDivider(Modifier.padding(start = 72.dp), thickness = 0.5.dp)
                    }
                }
            }
        }
    }
}

private fun rupees(v: Double): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 0 }.format(v)

@Composable
private fun SummaryCard(s: MoneySummary) {
    Card(Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("This month (from bank SMS, approx.)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.size(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text("Spent", style = MaterialTheme.typography.labelSmall)
                    Text(rupees(s.spent), color = Debit, style = MaterialTheme.typography.titleLarge)
                }
                Column {
                    Text("Received", style = MaterialTheme.typography.labelSmall)
                    Text(rupees(s.received), color = Credit, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(c: Conversation, onClick: () -> Unit, vm: MainViewModel) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { menu = true })
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(c.sender.header ?: c.title)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (c.pinned) Icon(Icons.Default.PushPin, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        c.sender.header ?: c.title,
                        Modifier.weight(1f),
                        fontWeight = if (c.unread > 0) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatTime(c.date), fontSize = 12.sp,
                        color = if (c.unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.snippet, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (c.unread > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (c.unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        Badge { Text("${c.unread}") }
                    }
                }
                Spacer(Modifier.size(4.dp))
                CategoryChip(c.result)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (c.unread > 0) DropdownMenuItem(text = { Text("Mark read") }, onClick = { menu = false; vm.markRead(c.threadId); vm.refresh() })
            DropdownMenuItem(text = { Text(if (c.pinned) "Unpin" else "Pin") }, onClick = { menu = false; vm.togglePin(c.threadId) })
            InboxTab.entries.filter { it != c.tab }.forEach { t ->
                DropdownMenuItem(
                    text = { Text("Move to ${t.name.lowercase().replaceFirstChar { it.uppercase() }}") },
                    onClick = { menu = false; vm.moveTo(c.threadId, t) },
                )
            }
            DropdownMenuItem(text = { Text("Block sender") }, onClick = { menu = false; vm.block(c) })
            DropdownMenuItem(text = { Text("Delete conversation") }, onClick = { menu = false; vm.delete(c.threadId) })
        }
    }
}

@Composable
private fun OtpList(otps: List<OtpItem>, openThread: (Long) -> Unit) {
    val ctx = LocalContext.current
    if (otps.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No OTPs in the last 48 hours", color = MaterialTheme.colorScheme.outline)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp, 12.dp, 12.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(otps, key = { it.messageId }) { o ->
            val fresh = System.currentTimeMillis() - o.date < 10 * 60_000L
            Card(onClick = { openThread(o.threadId) }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${o.title} · ${formatTime(o.date, full = true)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                        Text(
                            o.otp, fontFamily = FontFamily.Monospace, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            color = if (fresh) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(o.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(onClick = {
                        Notifier.copyToClipboard(ctx, "OTP", o.otp)
                        Toast.makeText(ctx, "Copied ${o.otp}", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }
        }
    }
}
