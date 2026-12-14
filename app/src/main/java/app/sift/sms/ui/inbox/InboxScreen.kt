@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.sift.sms.ui.inbox

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import app.sift.sms.data.Reminder
import app.sift.sms.notify.Notifier
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.CategoryChip
import app.sift.sms.ui.common.ChipTabs
import app.sift.sms.ui.common.Dot
import app.sift.sms.ui.common.GroupedItem
import app.sift.sms.ui.common.SearchPill
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.theme.Credit
import app.sift.sms.ui.theme.Debit
import app.sift.sms.work.Reminders
import java.text.NumberFormat
import java.util.Locale

private enum class HomeTab(val label: String) { PERSONAL("Personal"), TRANSACTIONS("Transactions"), OTP("OTPs"), PROMOTIONS("Promotions") }

@Composable
fun InboxScreen(
    vm: MainViewModel,
    openThread: (Long) -> Unit,
    newMessage: () -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
    openSpam: () -> Unit,
    openStarred: () -> Unit,
    openUpcoming: () -> Unit,
) {
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val otps by vm.otps.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val expandedFab by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    val visible = conversations.filter { !it.archived && !(prefs.hideBlocked && it.blocked) }
    val byTab = visible.groupBy { it.tab }
    val tab = HomeTab.entries[tabIndex]
    fun listFor(t: HomeTab) = when (t) {
        HomeTab.PERSONAL -> byTab[InboxTab.PERSONAL]
        HomeTab.TRANSACTIONS -> byTab[InboxTab.TRANSACTIONS]
        HomeTab.PROMOTIONS -> byTab[InboxTab.PROMOTIONS]
        HomeTab.OTP -> null
    }.orEmpty()
    val list = listFor(tab).sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date })
    val soonCount = upcoming.count { (it.dueEpochDay ?: 0) - java.time.LocalDate.now().toEpochDay() <= 7 }

    Scaffold(
        topBar = {
            Column(Modifier.statusBarsPadding().padding(top = 8.dp, bottom = 8.dp)) {
                Row(Modifier.padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sift", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = openUpcoming) {
                        if (soonCount > 0) BadgedBox(badge = { Badge { Text("$soonCount") } }) { Icon(Icons.Default.Event, "Bills & trips") }
                        else Icon(Icons.Default.Event, "Bills & trips")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                            DropdownMenuItem(text = { Text("Mark all read in this tab") }, onClick = {
                                menu = false; vm.markAllRead(list.filter { it.unread > 0 }.map { it.threadId })
                            })
                            DropdownMenuItem(text = { Text("Bills & trips") }, onClick = { menu = false; openUpcoming() })
                            DropdownMenuItem(text = { Text("Starred") }, onClick = { menu = false; openStarred() })
                            DropdownMenuItem(text = { Text("Spam & blocked") }, onClick = { menu = false; openSpam() })
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; openSettings() })
                        }
                    }
                }
                SearchPill("Search messages", openSearch, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                ChipTabs(
                    HomeTab.entries.map { t ->
                        t.label to if (t == HomeTab.OTP || t == HomeTab.PROMOTIONS) 0 else listFor(t).count { it.unread > 0 }
                    },
                    selected = tabIndex, onSelect = { tabIndex = it },
                )
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = newMessage, expanded = expandedFab,
                icon = { Icon(Icons.AutoMirrored.Filled.Chat, null) }, text = { Text("Start chat") },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                tab == HomeTab.OTP -> OtpList(otps, openThread)
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
                    if (tab == HomeTab.TRANSACTIONS) {
                        if (upcoming.isNotEmpty()) item(key = "upcoming") { UpcomingStrip(upcoming, openUpcoming) }
                        summary?.takeIf { it.count > 0 }?.let { s -> item(key = "summary") { SummaryCard(s) } }
                    }
                    if (list.isEmpty()) item(key = "empty") {
                        Text("Nothing here yet", Modifier.fillMaxWidth().padding(40.dp), color = MaterialTheme.colorScheme.outline)
                    }
                    itemsIndexed(list, key = { _, c -> c.threadId }) { i, c ->
                        ConversationRow(c, i, list.size, onClick = { openThread(c.threadId) }, vm = vm)
                    }
                }
            }
        }
    }
}

private fun rupees(v: Double): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 0 }.format(v)

@Composable
private fun UpcomingStrip(items: List<Reminder>, open: () -> Unit) {
    val next = items.first()
    val bills = items.count { it.isBill }
    val trips = items.size - bills
    Card(
        onClick = open,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (next.isBill) Icons.Default.Event else Icons.Default.Train, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${next.title}${next.amount?.let { " · ₹$it" } ?: ""} ${next.dueEpochDay?.let { Reminders.whenText(it) } ?: ""}",
                    color = MaterialTheme.colorScheme.onTertiaryContainer, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(bills.takeIf { it > 0 }?.let { "$it bill${if (it > 1) "s" else ""}" }, trips.takeIf { it > 0 }?.let { "$it trip${if (it > 1) "s" else ""}" })
                        .joinToString(" · ") + " coming up",
                    color = MaterialTheme.colorScheme.onTertiaryContainer, fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(s: MoneySummary) {
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text("This month · from bank SMS (approx.)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column {
                    Text("Spent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupees(s.spent), color = Debit, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text("Received", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupees(s.received), color = Credit, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(c: Conversation, index: Int, count: Int, onClick: () -> Unit, vm: MainViewModel) {
    var menu by remember { mutableStateOf(false) }
    val unread = c.unread > 0
    Box {
        GroupedItem(index, count, onClick = onClick, onLongClick = { menu = true }) {
            Avatar(c.sender.header ?: c.title, size = 48)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (c.pinned) {
                        Icon(Icons.Default.PushPin, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        c.sender.header ?: c.title, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatTime(c.date), fontSize = 12.sp,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.snippet, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (unread) {
                        Spacer(Modifier.width(10.dp))
                        if (c.unread > 1) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("${c.unread}") } else Dot()
                    }
                }
                CategoryChipRow(c)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
            if (unread) DropdownMenuItem(text = { Text("Mark read") }, onClick = { menu = false; vm.markRead(c.threadId); vm.refresh() })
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
private fun CategoryChipRow(c: Conversation) {
    val r = c.result
    val show = r.otp != null || r.money != null ||
        r.category == app.sift.sms.classify.MessageClassifier.Category.BILL ||
        r.category == app.sift.sms.classify.MessageClassifier.Category.TRAVEL
    if (show) {
        Spacer(Modifier.height(6.dp))
        CategoryChip(r)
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
    LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp)) {
        itemsIndexed(otps, key = { _, o -> o.messageId }) { i, o ->
            val fresh = System.currentTimeMillis() - o.date < 10 * 60_000L
            GroupedItem(i, otps.size, onClick = { openThread(o.threadId) }, highlighted = fresh) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${o.title} · ${formatTime(o.date, full = true)}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        o.otp.chunked(if (o.otp.length == 6) 3 else 4).joinToString(" "),
                        fontFamily = FontFamily.Monospace, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        color = if (fresh) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(o.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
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
