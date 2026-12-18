@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.sift.sms.ui.inbox

import app.sift.sms.data.CardBill
import androidx.compose.ui.draw.scale
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Deselect
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedTextField
import app.sift.sms.work.Reminders
import app.sift.sms.data.PendingFocus
import androidx.compose.material3.Switch
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.VerifiedUser
import app.sift.sms.ui.common.ListDensity
import app.sift.sms.ui.common.LocalListDensity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.sift.sms.data.ChatState
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import app.sift.sms.classify.Categories
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.MessageClassifier.Tab as InboxTab
import app.sift.sms.data.Account
import app.sift.sms.data.Conversation
import app.sift.sms.data.FinanceOverview
import app.sift.sms.data.OtpItem
import app.sift.sms.data.StarredMessage
import app.sift.sms.data.Txn
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import app.sift.sms.data.FinanceMath
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import app.sift.sms.notify.Notifier
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.CategoryChip
import app.sift.sms.ui.common.Security
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.common.TimeBar
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.FilledTonalIconButton
import app.sift.sms.ui.theme.Credit
import app.sift.sms.ui.theme.Debit
import app.sift.sms.ui.theme.UnreadDot
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private enum class Section(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    MESSAGES("Messages", Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Filled.Chat),
    REMINDERS("Reminders", Icons.Outlined.Notifications, Icons.Default.Notifications),
    FINANCE("Finance", Icons.Outlined.CreditCard, Icons.Default.CreditCard),
}

private enum class MsgTab(val label: String) { PERSONAL("Personal"), TRANSACTIONS("Transactions"), OTP("OTPs"), PROMOTIONS("Promotions"), STARRED("Starred") }

/** App home: bottom navigation with Messages, Reminders and Finance. */
@Composable
fun InboxScreen(
    vm: MainViewModel,
    openThread: (Long) -> Unit,
    newMessage: () -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
    openSpam: () -> Unit,
    openArchived: () -> Unit,
    openBin: () -> Unit,
    openAccount: (String) -> Unit = {},
) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                Section.entries.forEachIndexed { i, s ->
                    NavigationBarItem(
                        selected = section == i,
                        onClick = { section = i },
                        icon = {
                            Box {
                                Icon(if (section == i) s.selectedIcon else s.icon, s.label)
                                if (s == Section.REMINDERS && upcoming.isNotEmpty()) {
                                    Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-1).dp).size(8.dp).background(UnreadDot, CircleShape))
                                }
                            }
                        },
                        label = { Text(s.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                    )
                }
            }
        },
        floatingActionButton = {
            if (Section.entries[section] == Section.MESSAGES) FloatingActionButton(
                onClick = newMessage, shape = CircleShape,
                containerColor = if (app.sift.sms.ui.theme.LocalWireframe.current) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primary,
                contentColor = if (app.sift.sms.ui.theme.LocalWireframe.current) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(64.dp).then(app.sift.sms.ui.theme.wireStroke(1.5.dp)?.let { Modifier.border(it, CircleShape) } ?: Modifier),
            ) { Icon(Icons.Default.Edit, "New message") }
        },
    ) { padding ->
        Box(Modifier.padding(bottom = padding.calculateBottomPadding()).fillMaxSize()) {
            when (Section.entries[section]) {
                Section.MESSAGES -> MessagesPage(vm, openThread, openSearch, openSettings, openSpam, openArchived, openBin)
                Section.REMINDERS -> RemindersPage(vm, openThread, openSettings, openSpam)
                Section.FINANCE -> FinancePage(vm, openThread, openSettings, openSpam, openAccount)
            }
        }
    }
}

@Composable
private fun UnreadStrip(total: Int, unread: Int, on: Boolean, onToggle: (Boolean) -> Unit) {
    fun n(v: Int, one: String) = "$v $one" + if (v == 1) "" else "s"
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Off: how many chats are in the tab. On: how many of them are unread.
        Text(
            when { !on -> n(total, "chat"); unread == 0 -> "All caught up"; else -> "$unread unread" },
            Modifier.weight(1f), fontSize = 14.sp, maxLines = 1,
            color = if (on && unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (on && unread > 0) FontWeight.SemiBold else FontWeight.Normal,
        )
        Text("Unread only", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Switch(checked = on, onCheckedChange = onToggle, modifier = Modifier.scale(0.8f))
    }
}

/** Quiet shortcut at the top of Promotions to the Spam & blocked folder; only shown when there is spam. */
@Composable
private fun SpamRow(count: Int, onOpen: () -> Unit) {
    val red = MaterialTheme.colorScheme.error
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(16.dp), color = red.copy(alpha = 0.08f),
        border = androidx.compose.foundation.BorderStroke(1.dp, red.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Block, null, Modifier.size(22.dp), tint = red)
            Spacer(Modifier.width(14.dp))
            Text("Spam", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = red)
            Text("  ·  $count", Modifier.weight(1f), fontSize = 16.sp, color = red)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open spam", Modifier.size(22.dp), tint = red)
        }
    }
}

@Composable
private fun OtpStrip(o: OtpItem, more: Int, onMore: () -> Unit, onCopy: () -> Unit, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    Surface(border = app.sift.sms.ui.theme.wireStroke(), 
        onClick = onOpen, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
      Column {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Key, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(10.dp))
            Text(o.otp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("  ·  ${o.title}", Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
            if (more > 0) TextButton(onClick = onMore) { Text("+$more more", fontSize = 13.sp) }
            FilledTonalIconButton(onClick = {
                Notifier.copyToClipboard(ctx, "OTP", o.otp)
                Toast.makeText(ctx, "Copied ${o.otp}", Toast.LENGTH_SHORT).show()
                onCopy()
            }) { Icon(Icons.Default.ContentCopy, "Copy OTP", Modifier.size(20.dp)) }
        }
        TimeBar(o.date, o.window, color = MaterialTheme.colorScheme.onPrimaryContainer)
      }
    }
}

@Composable
private fun RemindersPage(vm: MainViewModel, openThread: (Long) -> Unit, openSettings: () -> Unit, openSpam: () -> Unit) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val pager = rememberPagerState { 2 }
    val tabScope = rememberCoroutineScope()
    val tab = pager.currentPage
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header("Reminders") { HeaderMenu(openSettings, openSpam, null) }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                items(2) { i -> PillTab(listOf("All reminders", "History")[i], selected = tab == i, dot = false) { tabScope.launch { pager.animateScrollToPage(i) } } }
            }
            HorizontalPager(pager, userScrollEnabled = prefs.swipeMode == "TABS", modifier = Modifier.fillMaxSize(), key = { it }) { page ->
                UpcomingList(vm, openThread, history = page == 1)
            }
        }
        if (tab == 0) FloatingActionButton(
            onClick = { adding = true }, shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).size(64.dp)
                .then(app.sift.sms.ui.theme.wireStroke(1.5.dp)?.let { Modifier.border(it, CircleShape) } ?: Modifier),
        ) { Icon(Icons.Default.Add, "Add reminder") }
    }
    if (adding) AddReminderDialog(onAdd = { t, n, d, tm -> vm.addReminder(t, n, d, tm) }, onDismiss = { adding = false })
}

// ------------------------------------------------------------------------------------- header

@Composable
private fun Header(title: String, actions: @Composable () -> Unit) {
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tint, Color.Transparent)))) {
        Row(
            Modifier.statusBarsPadding().padding(start = 24.dp, end = 8.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun HeaderMenu(openSettings: () -> Unit, openSpam: () -> Unit, extra: (@Composable (close: () -> Unit) -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
            extra?.invoke { menu = false }
            DropdownMenuItem(text = { Text("Spam & blocked") }, leadingIcon = { Icon(Icons.Outlined.Block, null) }, onClick = { menu = false; openSpam() })
            DropdownMenuItem(text = { Text("Settings") }, leadingIcon = { Icon(Icons.Outlined.Settings, null) }, onClick = { menu = false; openSettings() })
        }
    }
}

// ------------------------------------------------------------------------------------- messages

@Composable
private fun MessagesPage(
    vm: MainViewModel,
    openThread: (Long) -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
    openSpam: () -> Unit,
    openArchived: () -> Unit,
    openBin: () -> Unit,
) {
    val ctx = LocalContext.current
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val otps by vm.otps.collectAsStateWithLifecycle()
    val starred by vm.starred.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val pager = rememberPagerState { MsgTab.entries.size }
    val scope = rememberCoroutineScope()
    val tabsState = rememberLazyListState()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteIds by remember { mutableStateOf(emptySet<Long>()) }
    var moveIds by remember { mutableStateOf(emptySet<Long>()) }
    var otpSelected by remember { mutableStateOf(setOf<Long>()) }
    var otpDeleteIds by remember { mutableStateOf(emptySet<Long>()) }

    val visible = conversations.filter { !it.archived && !(prefs.hideBlocked && it.isSpam) }
    val byTab = visible.groupBy { it.tab }
    val spamCount = conversations.count { it.isSpam && !it.archived }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    fun listFor(t: MsgTab): List<Conversation> = when (t) {
        MsgTab.PERSONAL -> byTab[InboxTab.PERSONAL]
        MsgTab.TRANSACTIONS -> byTab[InboxTab.TRANSACTIONS]
        MsgTab.PROMOTIONS -> byTab[InboxTab.PROMOTIONS]
        else -> null
    }.orEmpty().filter { !unreadOnly || it.unread > 0 }.sortedWith(compareByDescending<Conversation> { it.pinned }.thenByDescending { it.date })

    LaunchedEffect(pager.currentPage) {
        tabsState.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0))
        selected = emptySet()
        otpSelected = emptySet()
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    BackHandler(enabled = otpSelected.isNotEmpty()) { otpSelected = emptySet() }
    val selectedConvs = visible.filter { it.threadId in selected }
    val toggle: (Long) -> Unit = { id -> selected = if (id in selected) selected - id else selected + id }

    Column(Modifier.fillMaxSize()) {
        if (otpSelected.isNotEmpty()) {
            OtpSelectionBar(
                count = otpSelected.size,
                allSelected = otpSelected.size == otps.size,
                onClose = { otpSelected = emptySet() },
                onSelectAll = { otpSelected = if (otpSelected.size == otps.size) emptySet() else otps.map { it.messageId }.toSet() },
                onDelete = { otpDeleteIds = otpSelected },
            )
        } else if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onClose = { selected = emptySet() },
                onRead = { if (selectedConvs.any { it.unread > 0 }) vm.markAllRead(selected.toList()) else vm.markUnread(selected); selected = emptySet() },
                readLabel = if (selectedConvs.any { it.unread > 0 }) "Mark as read" else "Mark as unread",
                onArchive = { vm.setArchived(selected, true); selected = emptySet() },
                onBlock = { vm.blockMany(selectedConvs); selected = emptySet() },
                onDelete = { deleteIds = selected; confirmDelete = true },
                onPin = { vm.pinMany(selected, !selectedConvs.all { it.pinned }); selected = emptySet() },
                pinLabel = if (selectedConvs.isNotEmpty() && selectedConvs.all { it.pinned }) "Unpin" else "Pin to top",
                muteLabel = if (selected.isNotEmpty() && selected.all { it in app.sift.sms.data.ChatState.muted.value }) "Unmute" else "Mute",
                onMute = {
                    val unmute = selected.all { it in app.sift.sms.data.ChatState.muted.value }
                    selected.forEach { app.sift.sms.data.ChatState.setMuted(it, !unmute) }
                    Toast.makeText(ctx, if (unmute) "Notifications on" else "Muted. Messages still arrive, silently.", Toast.LENGTH_SHORT).show()
                    selected = emptySet()
                },
                onMove = { moveIds = selected },
                // Only the chats shown in this tab (respects "Unread only"); Delete still asks first.
                allSelected = listFor(MsgTab.entries[pager.currentPage]).let { l -> l.isNotEmpty() && l.all { it.threadId in selected } },
                onSelectAll = {
                    val ids = listFor(MsgTab.entries[pager.currentPage]).map { it.threadId }.toSet()
                    selected = if (ids.all { it in selected }) emptySet() else ids
                },
            )
        } else Header("Messages") {
            IconButton(onClick = openSearch) { Icon(Icons.Default.Search, "Search") }
            HeaderMenu(openSettings, openSpam) { close ->
                DropdownMenuItem(text = { Text("Mark all as read") }, leadingIcon = { Icon(Icons.Outlined.DoneAll, null) }, onClick = {
                    close()
                    when (MsgTab.entries[pager.currentPage]) {
                        MsgTab.PERSONAL -> vm.markTabRead(InboxTab.PERSONAL, prefs.hideBlocked)
                        MsgTab.TRANSACTIONS -> vm.markTabRead(InboxTab.TRANSACTIONS, prefs.hideBlocked)
                        MsgTab.PROMOTIONS -> vm.markTabRead(InboxTab.PROMOTIONS, prefs.hideBlocked)
                        else -> {}
                    }
                })
                DropdownMenuItem(text = { Text("Archived") }, leadingIcon = { Icon(Icons.Outlined.Archive, null) }, onClick = { close(); openArchived() })
                DropdownMenuItem(text = { Text("Bin") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { close(); openBin() })
            }
        }
        LazyRow(
            state = tabsState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            items(MsgTab.entries.size) { i ->
                val t = MsgTab.entries[i]
                val hasUnread = listFor(t).any { it.unread > 0 } ||
                    (t == MsgTab.OTP && otps.any { System.currentTimeMillis() - it.date < it.window })
                PillTab(t.label, selected = pager.currentPage == i, dot = hasUnread) { scope.launch { pager.animateScrollToPage(i) } }
            }
        }
        val curTab = MsgTab.entries[pager.currentPage]
        val chatTab = curTab == MsgTab.PERSONAL || curTab == MsgTab.TRANSACTIONS || curTab == MsgTab.PROMOTIONS
        // Fresh OTP: one-line quick-copy strip on the chat tabs (the OTPs tab shows a big card instead).
        val freshOtp = otps.firstOrNull()?.takeIf { System.currentTimeMillis() - it.date < it.window }
        var copiedOtp by rememberSaveable { mutableStateOf(-1L) }
        if (chatTab && freshOtp != null && copiedOtp != freshOtp.messageId) {
            val more = otps.drop(1).count { System.currentTimeMillis() - it.date < it.window }
            OtpStrip(
                freshOtp, more, onMore = { scope.launch { pager.animateScrollToPage(MsgTab.OTP.ordinal) } },
                onCopy = { copiedOtp = freshOtp.messageId }, onOpen = { PendingFocus.set(freshOtp.threadId, freshOtp.messageId); openThread(freshOtp.threadId) },
            )
        }
        if (chatTab) {
            val tabList = when (curTab) {
                MsgTab.PERSONAL -> byTab[InboxTab.PERSONAL]; MsgTab.TRANSACTIONS -> byTab[InboxTab.TRANSACTIONS]
                else -> byTab[InboxTab.PROMOTIONS]
            }.orEmpty()
            val total = tabList.size
            val unreadCount = remember(tabList) { tabList.count { it.unread > 0 } }
            UnreadStrip(total, unreadCount, unreadOnly) { unreadOnly = it }
        }
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = { vm.pullRefresh() }, modifier = Modifier.fillMaxSize(),
        ) { HorizontalPager(
            pager, userScrollEnabled = prefs.swipeMode == "TABS" && selected.isEmpty() && otpSelected.isEmpty(),
            modifier = Modifier.fillMaxSize(), key = { it },
        ) { page ->
            when (MsgTab.entries[page]) {
                MsgTab.OTP -> OtpList(
                    otps, otpSelected,
                    onOpen = { o -> if (otpSelected.isEmpty()) { PendingFocus.set(o.threadId, o.messageId); openThread(o.threadId) } else otpSelected = otpSelected.toggled(o.messageId) },
                    onLongPress = { o -> otpSelected = otpSelected.toggled(o.messageId) },
                    onDelete = { o -> vm.deleteOtps(setOf(o.messageId)) },
                )
                MsgTab.STARRED -> StarredList(starred, openThread, vm)
                else -> ConversationList(
                    listFor(MsgTab.entries[page]), selected, swipeActions = prefs.swipeMode != "TABS",
                    onOpen = { id -> if (selected.isEmpty()) openThread(id) else toggle(id) },
                    onLongPress = toggle, vm = vm,
                    swipeLeft = prefs.swipeLeft, swipeRight = prefs.swipeRight,
                    onSwipeMove = { id -> moveIds = setOf(id) },
                    onSwipeDelete = { id -> deleteIds = setOf(id); confirmDelete = true },
                    header = when {
                        MsgTab.entries[page] == MsgTab.TRANSACTIONS -> ({ CardBillsHeader(vm, openThread) })
                        MsgTab.entries[page] == MsgTab.PROMOTIONS && spamCount > 0 -> ({ SpamRow(spamCount, openSpam) })
                        else -> null
                    },
                )
            }
        } }
    }

    if (otpDeleteIds.isNotEmpty()) AlertDialog(
        onDismissRequest = { otpDeleteIds = emptySet() },
        title = { Text(if (otpDeleteIds.size == 1) "Delete this OTP?" else "Delete ${otpDeleteIds.size} OTPs?") },
        text = { Text("Only these OTP messages are moved to Bin. Other messages from the same sender stay.") },
        confirmButton = {
            TextButton(onClick = { vm.deleteOtps(otpDeleteIds); otpDeleteIds = emptySet(); otpSelected = emptySet() }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { otpDeleteIds = emptySet() }) { Text("Cancel") } },
    )

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${deleteIds.size} conversation${if (deleteIds.size > 1) "s" else ""}?") },
        text = {
            val hasMoney = visible.any { it.threadId in deleteIds && (it.tab == InboxTab.TRANSACTIONS || it.result.money != null) }
            Text(
                "They'll be moved to Bin and can be restored for 30 days." +
                    if (hasMoney) "\n\nTransactions in these chats will no longer count in Finance." else "",
            )
        },
        confirmButton = {
            TextButton(onClick = { vm.deleteMany(deleteIds); selected = emptySet(); deleteIds = emptySet(); confirmDelete = false }) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )

    if (moveIds.isNotEmpty()) {
        val current = visible.filter { it.threadId in moveIds }.map { it.tab }.distinct().singleOrNull()
        MoveSheet(
            count = moveIds.size, current = current,
            onDismiss = { moveIds = emptySet() },
            onMove = { t -> vm.moveMany(moveIds, t); moveIds = emptySet(); selected = emptySet() },
        )
    }
}

private fun tabIcon(t: InboxTab): ImageVector = when (t) {
    InboxTab.PERSONAL -> Icons.Outlined.Person
    InboxTab.TRANSACTIONS -> Icons.AutoMirrored.Outlined.ReceiptLong
    InboxTab.PROMOTIONS -> Icons.Outlined.Campaign
}

/** Bottom sheet: move chats to another tab; future messages from the same sender follow. */
@Composable
private fun MoveSheet(count: Int, current: InboxTab?, onDismiss: () -> Unit, onMove: (InboxTab) -> Unit) {
    val options = InboxTab.entries.filter { it != current }
    var choice by remember { mutableStateOf(options.first()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text(
                "Move $count conversation${if (count > 1) "s" else ""} to",
                style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp),
            )
            options.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { choice = t }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(tabIcon(t), null)
                    Spacer(Modifier.width(16.dp))
                    Text(t.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    RadioButton(selected = choice == t, onClick = { choice = t })
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
            Text(
                "New messages from ${if (count > 1) "these senders" else "this sender"} will also go here. " +
                    (if (choice == InboxTab.PROMOTIONS) "OTPs and bank alerts still notify and are never removed by promotion clean-up. " else "") +
                    "Undo any time in Settings → Message rules.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 20.dp),
            )
            Row {
                OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onMove(choice) }) { Text("Move") }
            }
        }
    }
}

/** Unpaid credit card bills pinned at the top of the Transactions tab. */
@Composable
private fun CardBillsHeader(vm: MainViewModel, openThread: (Long) -> Unit) {
    val finance by vm.finance.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadFinance() }
    val today = LocalDate.now().toEpochDay()
    val due = finance?.cards.orEmpty().filter { !it.paid && (it.dueEpochDay == null || it.dueEpochDay >= today - 7) }
    if (due.isEmpty()) return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        due.forEach { card ->
            val days = card.dueEpochDay?.let { it - today }
            Surface(border = app.sift.sms.ui.theme.wireStroke(), 
                onClick = { PendingFocus.set(card.threadId, card.smsId); openThread(card.threadId) },
                shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CreditCard, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(card.bank, style = MaterialTheme.typography.titleMedium)
                            card.tail?.let { Text("XX$it", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        card.dueEpochDay?.let { d ->
                            Column(horizontalAlignment = Alignment.End) {
                                Text(app.sift.sms.classify.Extractors.pretty(LocalDate.ofEpochDay(d)), fontSize = 15.sp)
                                Text(
                                    when {
                                        days == null -> ""
                                        days < 0 -> "Overdue ${-days}d"
                                        days == 0L -> "Due today"
                                        else -> "Due in ${days}d"
                                    },
                                    fontSize = 12.sp,
                                    color = if (days != null && days <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(start = 36.dp)) {
                            Text("Bill amount", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(card.totalDue?.let { rupees(it) } ?: "—", style = MaterialTheme.typography.titleLarge)
                            card.minDue?.let { Text("Minimum ${rupees(it)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            billProgress(card)?.let { Text(it, fontSize = 12.sp, color = CardPayBlue, fontWeight = FontWeight.Medium) }
                        }
                        OutlinedButton(onClick = { vm.setStatementPaid(card.smsId, true) }, shape = CircleShape) { Text("Mark paid") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int, onClose: () -> Unit, onRead: () -> Unit, onArchive: () -> Unit, onBlock: () -> Unit,
    onDelete: () -> Unit, onPin: () -> Unit, pinLabel: String, onMove: () -> Unit,
    muteLabel: String, onMute: () -> Unit, readLabel: String = "Mark as read",
    allSelected: Boolean, onSelectAll: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Cancel selection") }
            // One line always; if "1444 selected" doesn't fit (small phones, large font), show just "1444".
            var short by remember { mutableStateOf(false) }
            Text(
                if (short) "$count" else "$count selected", style = MaterialTheme.typography.titleLarge,
                maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                onTextLayout = { if (!short && it.hasVisualOverflow) short = true },
            )
            IconButton(onClick = onSelectAll) {
                Icon(if (allSelected) Icons.Outlined.Deselect else Icons.Outlined.SelectAll, if (allSelected) "Deselect all" else "Select all")
            }
            IconButton(onClick = onMove) { Icon(Icons.Outlined.DriveFileMove, "Move to") }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                    DropdownMenuItem(text = { Text(readLabel) }, onClick = { menu = false; onRead() })
                    DropdownMenuItem(text = { Text("Archive") }, onClick = { menu = false; onArchive() })
                    DropdownMenuItem(text = { Text(pinLabel) }, onClick = { menu = false; onPin() })
                    DropdownMenuItem(text = { Text(muteLabel) }, onClick = { menu = false; onMute() })
                    DropdownMenuItem(text = { Text("Block sender") }, onClick = { menu = false; onBlock() })
                }
            }
        }
    }
}

@Composable
private fun PillTab(label: String, selected: Boolean, dot: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = if (selected) scheme.primary else Color.Transparent,
            // Outline drawn by the Surface itself, so outlined and filled pills are the same 38 dp.
            border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, scheme.outline),
            modifier = Modifier.height(38.dp),
        ) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(
                    label, color = if (selected) scheme.onPrimary else scheme.onSurface,
                    fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
        if (dot) Box(Modifier.align(Alignment.TopEnd).offset(x = (-9).dp, y = 5.dp).size(7.dp).background(UnreadDot, CircleShape))
    }
}

@Composable
private fun EmptyText(text: String) {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ConversationList(
    list: List<Conversation>,
    selected: Set<Long>,
    swipeActions: Boolean,
    onOpen: (Long) -> Unit,
    onLongPress: (Long) -> Unit,
    vm: MainViewModel,
    swipeLeft: String = "READ",
    swipeRight: String = "MOVE",
    onSwipeMove: (Long) -> Unit = {},
    onSwipeDelete: (Long) -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    val scheduledMap by vm.scheduledByThread.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        header?.let { h -> item(key = "header") { h() } }
        if (list.isEmpty()) item(key = "empty") { EmptyState(Art.CHATS, "All clear", "No conversations in this tab yet.") }
        items(list, key = { it.threadId }, contentType = { "chat" }) { c ->
          // Rows slide/fade when chats are deleted, moved, pinned or marked read (built in, no extra library).
          Column(Modifier.animateItem()) {
            if (swipeActions && selected.isEmpty()) SwipeRow(c, vm, swipeLeft, swipeRight, onSwipeMove, onSwipeDelete) {
                ConversationRow(c, isSelected = false, onClick = { onOpen(c.threadId) }, onLongClick = { onLongPress(c.threadId) }, scheduled = scheduledMap[c.threadId].orEmpty())
            } else {
                ConversationRow(c, isSelected = c.threadId in selected, onClick = { onOpen(c.threadId) }, onLongClick = { onLongPress(c.threadId) }, scheduled = scheduledMap[c.threadId].orEmpty())
            }
            HorizontalDivider(Modifier.padding(start = LocalListDensity.current.let { (20 + it.avatar + if (it.ordinal <= ListDensity.COMPACT.ordinal) 12 else 16).dp }, end = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
    }
}

/** Configurable swipe: each direction can mark read, move to a tab, archive or delete. */
@Composable
private fun SwipeRow(
    c: Conversation, vm: MainViewModel, left: String, right: String,
    onMove: (Long) -> Unit, onDelete: (Long) -> Unit, content: @Composable () -> Unit,
) {
    fun run(action: String): Boolean = when (action) {
        "READ" -> { vm.markRead(c.threadId); vm.refresh(); false }
        "ARCHIVE" -> { vm.setArchived(listOf(c.threadId), true); true }
        "MOVE" -> { onMove(c.threadId); false }
        "DELETE" -> { onDelete(c.threadId); false }
        else -> false
    }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.EndToStart -> run(left)
            SwipeToDismissBoxValue.StartToEnd -> run(right)
            else -> false
        }
    })
    fun enabled(a: String) = a != "NONE" && !(a == "READ" && c.unread == 0)
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = enabled(right),
        enableDismissFromEndToStart = enabled(left),
        backgroundContent = {
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val action = if (toRight) right else left
            val (label, icon, color) = when (action) {
                "READ" -> Triple("Mark read", Icons.Default.DoneAll, MaterialTheme.colorScheme.primaryContainer)
                "MOVE" -> Triple("Move to", Icons.Outlined.DriveFileMove, Color(0xFFD99A6C))
                "ARCHIVE" -> Triple("Archive", Icons.Outlined.Archive, MaterialTheme.colorScheme.tertiaryContainer)
                "DELETE" -> Triple("Delete", Icons.Outlined.Delete, MaterialTheme.colorScheme.errorContainer)
                else -> Triple("", Icons.Default.DoneAll, Color.Transparent)
            }
            val fg = when (action) {
                "MOVE" -> Color.White
                "DELETE" -> MaterialTheme.colorScheme.onErrorContainer
                "ARCHIVE" -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }
            Row(
                Modifier.fillMaxSize().background(color).padding(horizontal = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End,
            ) {
                Text(label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Spacer(Modifier.width(12.dp))
                Icon(icon, null, tint = fg)
            }
        },
    ) { Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() } }
}

@Composable
private fun ConversationRow(
    c: Conversation, isSelected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit,
    scheduled: List<app.sift.sms.data.ScheduledSms> = emptyList(),
) {
    val unread = c.unread > 0
    val drafts by ChatState.drafts.collectAsStateWithLifecycle()
    val mutedSet by ChatState.muted.collectAsStateWithLifecycle()
    val draft = drafts[c.threadId]
    val dn = LocalListDensity.current
    Row(
        Modifier.fillMaxWidth()
            .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 20.dp, end = 20.dp, top = dn.rowPadding, bottom = dn.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelected) {
            Box(Modifier.size(dn.avatar.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.onPrimary)
            }
        } else Avatar(c.sender.header ?: c.title, size = dn.avatar, photo = c.photo, color = c.sender.rcsColor)
        Spacer(Modifier.width(if (dn.ordinal <= ListDensity.COMPACT.ordinal) 12.dp else 16.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (c.pinned) {
                    Icon(Icons.Default.PushPin, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    c.title, Modifier.weight(1f), fontSize = dn.title,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (c.threadId in mutedSet) {
                    Icon(Icons.Outlined.NotificationsOff, "Muted", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    formatTime(c.date), fontSize = dn.time,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(if (dn.ordinal <= ListDensity.COMPACT.ordinal) 1.dp else 4.dp))
            // Fixed green in every theme (Onyx/Mono/B&W primaries are white or grey); draft stays red.
            val schedColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF81C995) else Color(0xFF188038)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (draft != null) Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)) { append("Draft: ") }
                        append(draft.replace('\n', ' '))
                    },
                    Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = dn.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ) else if (scheduled.isNotEmpty()) Text(
                    // Like WhatsApp: a chat with a message waiting to go out says so in the list (soonest first).
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = schedColor, fontWeight = FontWeight.SemiBold)) { append("Scheduled: ") }
                        append(scheduled.first().body.replace('\n', ' '))
                        if (scheduled.size > 1) withStyle(SpanStyle(color = schedColor)) { append(" · +${scheduled.size - 1} more") }
                    },
                    Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = dn.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ) else Text(
                    c.snippet.replace('\n', ' '), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = dn.body,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (draft != null && scheduled.isNotEmpty()) {
                    // Draft wins the line; a small clock + count says messages are also scheduled.
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Outlined.Schedule, "${scheduled.size} scheduled", Modifier.size(14.dp), tint = schedColor)
                    Text("${scheduled.size}", fontSize = 12.sp, color = schedColor, modifier = Modifier.padding(start = 2.dp))
                }
                if (unread) {
                    Spacer(Modifier.width(10.dp))
                    Badge(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                        Text("${c.unread}", fontSize = 13.sp, modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp))
                    }
                }
            }
            val tip = remember(c.threadId, c.snippet, c.scam) { app.sift.sms.classify.SafetyTips.isTip(c.sender, c.snippet, c.result, c.scam) }
            val weather = remember(c.threadId, c.snippet) { app.sift.sms.classify.WeatherAlerts.isAlert(c.sender, c.snippet) } &&
                app.sift.sms.classify.WeatherAlerts.isFresh(c.date)
            if (c.scam != null) {
                Spacer(Modifier.height(6.dp))
                ScamChip()
            } else if (weather) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "⚠ Weather alert", fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFFC46B) else Color(0xFF8A4B00),
                )
            } else if (tip) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "🛡 Safety tip", fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF9CC8FF) else Color(0xFF0B3D91),
                )
            } else if (dn.showChips) {
                val r = c.result
                if (r.otp != null || r.money?.direction != null || r.category == app.sift.sms.classify.MessageClassifier.Category.BILL) {
                    Spacer(Modifier.height(6.dp))
                    CategoryChip(r)
                }
            }
        }
    }
}

@Composable
fun ScamChip() {
    Surface(
        shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer,
        border = if (app.sift.sms.ui.theme.LocalWireframe.current) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer) else null,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(4.dp))
            Text("Possible scam", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

/** Archived conversations, opened from the Messages menu. */
@Composable
fun ArchivedScreen(vm: MainViewModel, onBack: () -> Unit, openThread: (Long) -> Unit) {
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val archived = conversations.filter { it.archived }.sortedByDescending { it.date }
    Scaffold(topBar = {
        androidx.compose.material3.TopAppBar(
            title = { Text("Archived") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { padding ->
        if (archived.isEmpty()) Box(Modifier.padding(padding)) { EmptyState(Art.ARCHIVE, "Nothing archived", "Swipe a chat, or select it and tap Archive, to tuck it away here.") }
        else LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            items(archived, key = { it.threadId }) { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ConversationRow(c, false, onClick = { openThread(c.threadId) }, onLongClick = {}) }
                    TextButton(onClick = { vm.setArchived(listOf(c.threadId), false) }, modifier = Modifier.padding(end = 8.dp)) { Text("Unarchive") }
                }
                HorizontalDivider(Modifier.padding(start = 88.dp, end = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

private fun Set<Long>.toggled(id: Long) = if (id in this) this - id else this + id

@Composable
private fun OtpSelectionBar(count: Int, allSelected: Boolean, onClose: () -> Unit, onSelectAll: () -> Unit, onDelete: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Cancel selection") }
            Text("$count selected", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onSelectAll) {
                Icon(if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll, if (allSelected) "Clear selection" else "Select all")
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "Delete") }
        }
    }
}

@Composable
private fun OtpHero(o: OtpItem, now: Long, onOpen: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val minsLeft = ((o.window - (now - o.date) + 59_999L) / 60_000L).coerceAtLeast(1)
    Surface(border = app.sift.sms.ui.theme.wireStroke(), 
        onClick = onOpen, shape = RoundedCornerShape(28.dp), color = scheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Key, null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer)
                Spacer(Modifier.width(8.dp))
                Text("${o.title} · ${formatTime(o.date)}", Modifier.weight(1f), fontSize = 13.sp, color = scheme.onPrimaryContainer,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("expires in ~$minsLeft min", fontSize = 12.sp, color = scheme.onPrimaryContainer.copy(alpha = 0.75f))
            }
            Text(
                o.otp.chunked(if (o.otp.length == 6) 3 else 4).joinToString(" "),
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 44.sp, color = scheme.onPrimaryContainer,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    Notifier.copyToClipboard(ctx, "OTP", o.otp)
                    Toast.makeText(ctx, "Copied ${o.otp}", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy") }
                OutlinedButton(onClick = { onDelete(); Toast.makeText(ctx, "OTP moved to Bin", Toast.LENGTH_SHORT).show() }) {
                    Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Delete")
                }
            }
            TimeBar(o.date, o.window, Modifier.padding(top = 14.dp), color = scheme.onPrimaryContainer)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OtpList(otps: List<OtpItem>, selected: Set<Long>, onOpen: (OtpItem) -> Unit, onLongPress: (OtpItem) -> Unit, onDelete: (OtpItem) -> Unit) {
    val ctx = LocalContext.current
    if (otps.isEmpty()) { EmptyState(Art.OTP, "No OTPs", "Verification codes from your SMS show here with a Copy button."); return }
    val selecting = selected.isNotEmpty()
    val today = remember { LocalDate.now() }
    fun group(t: Long): String {
        val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return when {
            d == today -> "Today"
            d == today.minusDays(1) -> "Yesterday"
            d.isAfter(today.minusDays(7)) -> "This week"
            d.isAfter(today.minusDays(30)) -> "This month"
            else -> "Older"
        }
    }
    // Ticks every 20 s so the hero card's "expires in" and its 10-minute window stay current.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(20_000); now = System.currentTimeMillis() } }
    val hero = otps.firstOrNull()?.takeIf { !selecting && now - it.date < it.window }
    val grouped = remember(otps, hero) { otps.filter { it.messageId != hero?.messageId }.groupBy { group(it.date) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
      hero?.let { h -> item(key = "hero") { OtpHero(h, now, onOpen = { onOpen(h) }, onDelete = { onDelete(h) }) } }
      grouped.forEach { (label, list) ->
        item(key = "g$label") {
            Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp))
        }
        items(list, key = { it.messageId }, contentType = { "otp" }) { o ->
            val fresh = now - o.date < o.window // other OTPs still valid: tinted, with a countdown line
            val isSel = o.messageId in selected
          Column(Modifier.background(if (fresh && !isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent)) {
            Row(
                Modifier.fillMaxWidth()
                    .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .combinedClickable(onClick = { onOpen(o) }, onLongClick = { onLongPress(o) })
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selecting) {
                    Checkbox(checked = isSel, onCheckedChange = { onOpen(o) })
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("${o.title} · ${formatTime(o.date, full = true)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        o.otp.chunked(if (o.otp.length == 6) 3 else 4).joinToString(" "),
                        fontFamily = FontFamily.Monospace, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        color = if (fresh) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(o.body, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!selecting) {
                    FilledIconButton(
                        onClick = { onDelete(o); Toast.makeText(ctx, "OTP moved to Bin", Toast.LENGTH_SHORT).show() },
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFE5533D), contentColor = Color.White),
                    ) { Icon(Icons.Outlined.Delete, "Delete OTP", Modifier.size(20.dp)) }
                    Spacer(Modifier.width(8.dp))
                }
                if (!selecting) FilledTonalButton(onClick = {
                    Notifier.copyToClipboard(ctx, "OTP", o.otp)
                    Toast.makeText(ctx, "Copied ${o.otp}", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy")
                }
            }
            if (fresh) TimeBar(o.date, o.window)
            else HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
          }
        }
      }
    }
}

@Composable
private fun StarredList(starred: List<StarredMessage>, openThread: (Long) -> Unit, vm: MainViewModel) {
    if (starred.isEmpty()) { EmptyState(Art.STAR, "No starred messages", "Long-press a message and choose Star to keep it here."); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        items(starred, key = { it.smsId }) { s ->
            Row(
                Modifier.fillMaxWidth().clickable { PendingFocus.set(s.threadId, s.smsId); openThread(s.threadId) }.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("${s.address} · ${formatTime(s.date)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(s.body, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { vm.unstar(s.smsId) }) { Icon(Icons.Default.Star, "Unstar", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

// ------------------------------------------------------------------------------------- finance

internal fun rupees(v: Double): String =
    NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }.format(v)

@Composable
private fun FinancePage(vm: MainViewModel, openThread: (Long) -> Unit, openSettings: () -> Unit, openSpam: () -> Unit, openAccount: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val unlocked by vm.financeUnlocked.collectAsStateWithLifecycle()
    val data by vm.finance.collectAsStateWithLifecycle()
    // App lock already covers Finance; without a screen lock on the phone Finance can't be locked.
    val locked = prefs.financeLock && !prefs.appLock && !unlocked && Security.available(ctx)
    LaunchedEffect(locked) { if (!locked) vm.loadFinance() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (!locked) vm.loadFinance() }
    val unlock: () -> Unit = {
        (ctx as? FragmentActivity)?.let { act ->
            Security.authenticate(act, "Unlock Finance") { ok -> if (ok) vm.financeUnlocked.value = true }
        }
    }
    // Ask when Finance opens and each time Sift comes back to the front (fires once on entry too).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (locked) unlock() }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportCsv(it) }
    }

    Column(Modifier.fillMaxSize()) {
        Header("Finance") {
            HeaderMenu(openSettings, openSpam) { close ->
                if (!locked && data?.txns?.isNotEmpty() == true) DropdownMenuItem(text = { Text("Export transactions (CSV)") }, leadingIcon = { Icon(Icons.Outlined.FileDownload, null) }, onClick = {
                    close()
                    runCatching { csvLauncher.launch("sift-transactions-${LocalDate.now()}.csv") }
                        .onFailure { Toast.makeText(ctx, "Couldn't open the file picker", Toast.LENGTH_SHORT).show() }
                })
            }
        }
        val d = data
        when {
            locked -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Default.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(16.dp))
                Text("Finance is locked", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(20.dp))
                Button(onClick = unlock) { Text("Unlock") }
            }
            d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> FinanceContent(d, openThread, vm, openAccount)
        }
    }
}

/** Save-as picker limited to this phone (no cloud), for the Finance CSV. */
private class LocalOnlyCsv : androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv") {
    override fun createIntent(context: android.content.Context, input: String) =
        super.createIntent(context, input).putExtra(android.content.Intent.EXTRA_LOCAL_ONLY, true)
}

private val FIN_TABS = listOf("Overview", "Transactions", "Accounts", "Bills")

@Composable
private fun FinanceContent(f: FinanceOverview, openThread: (Long) -> Unit, vm: MainViewModel, openAccount: (String) -> Unit) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val pager = rememberPagerState { FIN_TABS.size }
    val tabScope = rememberCoroutineScope()
    val tab = pager.currentPage
    val goTo: (Int) -> Unit = { i -> tabScope.launch { pager.animateScrollToPage(i) } }
    val finTabsRow = rememberLazyListState()
    LaunchedEffect(pager.currentPage) { finTabsRow.animateScrollToItem((pager.currentPage - 1).coerceAtLeast(0)) }
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0 all, 1 spent, 2 received
    var catFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var showInactive by rememberSaveable { mutableStateOf(false) }
    val cardIds = remember(f) { f.cards.map { it.smsId }.toSet() }
    val bills = upcoming.filter { (it.isBill || it.isRecharge) && it.smsId !in cardIds }
    val autopays = upcoming.filter { it.isAutopay }
    val dueCards = f.cards.count { !it.paid }
    val openTxn: (Txn) -> Unit = { t -> PendingFocus.set(t.threadId, t.smsId); openThread(t.threadId) }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            state = finTabsRow,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            items(FIN_TABS.size) { i ->
                PillTab(FIN_TABS[i], selected = tab == i, dot = i == 3 && (dueCards > 0 || (bills + autopays).any { Reminders.daysUntil(it.dueEpochDay ?: 0) in 0..3 })) { goTo(i) }
            }
        }
        // Swipe between Overview / Transactions / Accounts / Bills (Settings → Change tabs on swipe).
        HorizontalPager(pager, userScrollEnabled = prefs.swipeMode == "TABS", modifier = Modifier.fillMaxSize(), key = { it }) { page ->
        when (page) {
            0 -> FinanceOverviewTab(f, openTxn, onCategory = { c -> catFilter = c; filter = 1; goTo(1) }, onSeeAll = { goTo(1) })
            1 -> FinanceTxnTab(f, filter, { filter = it }, catFilter, { catFilter = it }, query, { query = it }, openTxn)
            2 -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                if (f.accounts.isEmpty()) item { EmptyState(Art.FINANCE, "No accounts yet", "Bank, card and UPI SMS will add your accounts here.") }
                else {
                    // No SMS for 90+ days: folded under "Inactive accounts" so the list stays short.
                    val (inactive, active) = f.accounts.partition { FinanceMath.isInactive(it) }
                    val bank = active.filter { !it.isCard && !it.isWallet }.sortedByDescending { it.balanceAt.coerceAtLeast(it.lastActivity) }
                    val wallets = active.filter { it.isWallet && !it.isCard }.sortedByDescending { it.balanceAt.coerceAtLeast(it.lastActivity) }
                    val debitCards = active.filter { it.isCard && !it.isCredit }.sortedByDescending { it.lastActivity }
                    val creditCards = active.filter { it.isCredit }.sortedByDescending { it.lastActivity }
                    item { BalanceHeader(f, prefs.showBalance, onToggle = { vm.updatePrefs { p -> p.copy(showBalance = !p.showBalance) } }) }
                    listOf(
                        Triple("Accounts", Icons.Outlined.AccountBalance, bank),
                        Triple("Debit cards", Icons.Outlined.CreditCard, debitCards),
                        Triple("Credit cards", Icons.Outlined.CreditCard, creditCards),
                        Triple("Wallets", Icons.Outlined.AccountBalanceWallet, wallets),
                    ).filter { it.third.isNotEmpty() }.forEach { (label, icon, list) ->
                        item(key = "sec$label") { AccountSection(label, icon) }
                        items(list, key = { it.key }) { a -> AccountRow(a, prefs.showBalance) { openAccount(a.key) } }
                    }
                    if (inactive.isNotEmpty()) {
                        item(key = "inactiveHeader") {
                            Row(
                                Modifier.fillMaxWidth().clickable { showInactive = !showInactive }.padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Inactive accounts (${inactive.size})", style = MaterialTheme.typography.titleMedium)
                                    Text("No SMS in the last ${FinanceMath.INACTIVE_DAYS} days", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(if (showInactive) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (showInactive) "Hide" else "Show")
                            }
                        }
                        if (showInactive) items(inactive.sortedByDescending { it.balanceAt.coerceAtLeast(it.lastActivity) }, key = { "in" + it.key }) { a ->
                            AccountRow(a, prefs.showBalance) { openAccount(a.key) }
                        }
                    }
                    item { PrivacyNote() }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                if (autopays.isNotEmpty()) {
                    item { FinSectionTitle("Upcoming autopay") }
                    itemsIndexed(autopays, key = { _, r -> "a" + r.smsId }) { i, r -> ReminderRow(r, i, autopays.size, vm, openThread) }
                }
                if (f.subscriptions.isNotEmpty()) {
                    item {
                        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Subscriptions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            // Only repeats Sift is sure about: monthly in full, yearly ÷ 12; unknown ones are left out.
                            val monthly = f.subscriptions.mapNotNull { it.perMonth }
                            if (monthly.isNotEmpty()) Text("≈ ${rupees(monthly.sum())} / month", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(f.subscriptions, key = { "s" + it.merchant + it.smsId }) { sub ->
                        SubscriptionRow(sub) { PendingFocus.set(sub.threadId, sub.smsId); openThread(sub.threadId) }
                    }
                }
                if (f.cards.isEmpty() && bills.isEmpty() && autopays.isEmpty() && f.subscriptions.isEmpty()) item {
                    EmptyState(Art.REMINDERS, "No bills due", "Autopays, subscriptions, credit card statements, EMIs, utility bills and recharge expiry from your SMS show here.")
                }
                if (f.cards.isNotEmpty()) {
                    item { FinSectionTitle("Credit card bills") }
                    items(f.cards, key = { "card" + it.smsId }) { card ->
                        CardBillRow(card, onOpen = { PendingFocus.set(card.threadId, card.smsId); openThread(card.threadId) }, onPaid = { vm.setStatementPaid(card.smsId, !card.paid) })
                    }
                }
                if (bills.isNotEmpty()) {
                    item { FinSectionTitle("EMIs, bills & recharges") }
                    itemsIndexed(bills, key = { _, r -> "b" + r.smsId }) { i, r -> ReminderRow(r, i, bills.size, vm, openThread) }
                }
            }
        }
        }
    }
}

@Composable
private fun SubscriptionRow(sub: app.sift.sms.data.Subscription, onClick: () -> Unit) {
    val next = LocalDate.ofEpochDay(sub.nextEpochDay)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(Color(0xFF1E88E5).copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Autorenew, null, tint = Color(0xFF1E88E5))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(sub.merchant, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val date = app.sift.sms.classify.Extractors.pretty(next).let { d ->
                if (next.year == LocalDate.now().year || next.year == LocalDate.now().year + 1 && next.monthValue <= 3) d.substringBeforeLast(" ") else d
            }
            val repeat = when (sub.periodDays) { 30 -> "Monthly"; 365 -> "Yearly"; 91 -> "Quarterly"; 182 -> "Every 6 months"; 7 -> "Weekly"; null -> null; else -> "Every ${sub.periodDays} days" }
            Text(
                when {
                    !sub.hasNext -> "Last charged $date · repeats unknown"
                    repeat == null -> "Next $date" + if (sub.viaMandate) " · Autopay" else ""
                    else -> "Next ~$date · $repeat" + if (sub.viaMandate) " · Autopay" else ""
                },
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(rupees(sub.amount), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FinSectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp))
}

@Composable
private fun PrivacyNote() {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.VerifiedUser, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            "Worked out on this phone from your SMS. Sift has no internet access, so nothing is uploaded or shared.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FinanceOverviewTab(f: FinanceOverview, openTxn: (Txn) -> Unit, onCategory: (String) -> Unit, onSeeAll: () -> Unit) {
    val ctx = LocalContext.current
    val zone = java.time.ZoneId.systemDefault()
    val all = remember(f) { FinanceMath.months().map { FinanceMath.month(f.txns, it, zone) } } // [0] = this month
    var back by rememberSaveable { mutableIntStateOf(0) } // months back from this one (‹ ›)
    val cur = all[back]
    val prev = all.getOrNull(back + 1)
    val monthName = cur.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val title = if (cur.month.year == java.time.Year.now().value) monthName else "$monthName ${cur.month.year}"
    val months = remember(all) { all.reversed().map { it.month.atDay(1) to it.spent } }
    val onCard = MaterialTheme.colorScheme.onPrimaryContainer
    // CSV of the month shown; saved only to this phone (cloud locations hidden), Finance lock already applies.
    val csvScope = rememberCoroutineScope()
    val csvLauncher = rememberLauncherForActivityResult(LocalOnlyCsv()) { uri ->
        if (uri != null) csvScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(FinanceMath.csv(cur.txns, zone).toByteArray()) } != null }.getOrDefault(false)
            }
            Toast.makeText(ctx, if (ok) "Saved ${cur.txns.size} transactions" else "Couldn't save the file", Toast.LENGTH_SHORT).show()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Surface(border = app.sift.sms.ui.theme.wireStroke(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { back++ }, enabled = back < all.lastIndex) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = onCard.copy(alpha = if (back < all.lastIndex) 1f else 0.3f))
                        }
                        Text("Spent in $title", color = onCard, fontSize = 14.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        IconButton(onClick = { back-- }, enabled = back > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month", tint = onCard.copy(alpha = if (back > 0) 1f else 0.3f))
                        }
                        IconButton(onClick = {
                            if (cur.txns.isEmpty()) Toast.makeText(ctx, "No transactions in $title", Toast.LENGTH_SHORT).show()
                            else csvLauncher.launch("Sift transactions ${cur.month}.csv")
                        }) { Icon(Icons.Outlined.FileDownload, "Export $title as CSV", tint = onCard) }
                    }
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Text(rupees(cur.spent), style = MaterialTheme.typography.displaySmall, color = onCard)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            Column {
                                Text("Received", fontSize = 12.sp, color = onCard.copy(alpha = 0.75f))
                                Text(rupees(cur.received), fontWeight = FontWeight.SemiBold, color = onCard)
                            }
                            if (prev != null) Column {
                                Text("${prev.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} spent", fontSize = 12.sp, color = onCard.copy(alpha = 0.75f))
                                Text(rupees(prev.spent), fontWeight = FontWeight.SemiBold, color = onCard)
                            }
                        }
                        Text(
                            "Worked out from bank SMS, so some payments may be missed or counted twice. Most banks don't send SMS for payments of ₹500 or less, so these may be missing.",
                            fontSize = 11.sp, color = onCard.copy(alpha = 0.7f), modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        if (cur.byCategory.isNotEmpty()) {
            item { FinSectionTitle("Where it went in $monthName") }
            val top = cur.byCategory.first().second
            items(cur.byCategory, key = { "cat" + it.first }) { (cat, amt) ->
                CategoryBar(cat, amt, amt / top, selected = false) { onCategory(cat) }
            }
        }
        if (cur.topPayees.isNotEmpty()) {
            item { FinSectionTitle("Top payees") }
            items(cur.topPayees, key = { "payee" + it.name }) { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (p.count > 1) "${p.count}× " else "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupees(p.amount), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (months.any { it.second > 0 }) item { MonthlyTrend(months, selected = cur.month.atDay(1)) { m -> back = all.indexOfFirst { it.month.atDay(1) == m }.coerceAtLeast(0) } }
        item {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Latest transactions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onSeeAll) { Text("See all") }
            }
        }
        if (f.txns.isEmpty()) item { EmptyState(Art.FINANCE, "No transactions", "Bank and UPI SMS from the last 4 months show up here.", compact = true) }
        items(f.txns.take(5), key = { "r" + it.smsId }) { t -> TxnRow(t) { openTxn(t) } }
        item { PrivacyNote() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FinanceTxnTab(
    f: FinanceOverview, filter: Int, setFilter: (Int) -> Unit, catFilter: String?, setCat: (String?) -> Unit,
    query: String, setQuery: (String) -> Unit, openTxn: (Txn) -> Unit,
) {
    val q = query.trim()
    val txns = remember(f, filter, catFilter, q) {
        (when (filter) { 1 -> f.txns.filter { it.debit }; 2 -> f.txns.filter { !it.debit && !it.cardPay }; else -> f.txns })
            .let { l -> catFilter?.let { c -> l.filter { it.category == c } } ?: l }
            .let { l ->
                if (q.isEmpty()) l else l.filter { t ->
                    t.title.contains(q, true) || t.bank.contains(q, true) || t.category.contains(q, true) ||
                        (t.mode ?: "").contains(q, true) || (t.cardPay && "card payment".contains(q.lowercase())) ||
                        t.amount.toLong().toString().startsWith(q.filter(Char::isDigit).ifEmpty { "\u0000" })
                }
            }
    }
    val cats = remember(f) { f.txns.filter { it.debit }.map { it.category }.distinct().sortedBy { Categories.ALL.indexOf(it).let { i -> if (i < 0) 99 else i } } }
    val monthFmt = remember { java.text.SimpleDateFormat("MMMM yyyy", Locale.ENGLISH) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        stickyHeader(key = "filters") {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    OutlinedTextField(
                        query, setQuery, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        placeholder = { Text("Search payee, bank or amount") }, singleLine = true, shape = CircleShape,
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { setQuery("") }) { Icon(Icons.Default.Close, "Clear") } }) else null,
                    )
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        items(3) { i ->
                            FilterChip(selected = filter == i, onClick = { setFilter(i) }, label = { Text(listOf("All", "Spent", "Received")[i]) }, shape = CircleShape)
                        }
                        items(cats.size) { i ->
                            val c = cats[i]
                            FilterChip(selected = catFilter == c, onClick = { setCat(if (catFilter == c) null else c) }, label = { Text(c) }, shape = CircleShape)
                        }
                    }
                }
            }
        }
        if (txns.isEmpty()) item { EmptyState(Art.SEARCH, "No matching transactions", "Try another filter or search.", compact = true) }
        txns.take(500).groupBy { monthFmt.format(java.util.Date(it.date)) }.forEach { (m, list) ->
            item(key = "m$m") {
                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(m, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    val out = list.filter { it.debit && it.isInr && Categories.countsAsSpending(it.category) }.sumOf { it.amount }
                    val inn = list.filter { !it.debit && it.isInr }.sumOf { it.amount }
                    if (out > 0) Text("−" + rupees(out), fontSize = 13.sp, color = Debit)
                    if (inn > 0) Text("  +" + rupees(inn), fontSize = 13.sp, color = Credit)
                }
            }
            items(list, key = { it.smsId }, contentType = { "txn" }) { t -> TxnRow(t) { openTxn(t) } }
        }
    }
}

@Composable
private fun CategoryBar(cat: String, amount: Double, fraction: Double, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (selected) scheme.secondaryContainer else Color.Transparent)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(cat, Modifier.weight(1f), fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            Text(rupees(amount), fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(scheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxWidth(fraction.toFloat().coerceIn(0.02f, 1f)).height(6.dp).clip(CircleShape).background(scheme.primary))
        }
    }
}

@Composable
private fun MonthlyTrend(months: List<Pair<LocalDate, Double>>, selected: LocalDate? = null, onPick: (LocalDate) -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    val max = months.maxOf { it.second }.coerceAtLeast(1.0)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text("Monthly spending", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            months.forEachIndexed { i, (m, amt) ->
                val current = if (selected != null) m == selected else i == months.lastIndex
                Column(Modifier.weight(1f).clickable { onPick(m) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(compactRupees(amt), fontSize = 11.sp, color = scheme.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.width(34.dp).height((100 * (amt / max)).coerceAtLeast(3.0).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (current) scheme.primary else scheme.primary.copy(alpha = 0.35f)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(m.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), fontSize = 12.sp,
                        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

private fun compactRupees(v: Double): String = when {
    v >= 100_000 -> "₹" + String.format(Locale.ENGLISH, "%.1fL", v / 100_000)
    v >= 1_000 -> "₹" + String.format(Locale.ENGLISH, "%.1fk", v / 1_000)
    else -> "₹" + v.toInt()
}

@Composable
private fun CardBillRow(card: app.sift.sms.data.CardBill, onOpen: () -> Unit, onPaid: () -> Unit) {
    val days = card.dueEpochDay?.let { it - LocalDate.now().toEpochDay() }
    val overdue = !card.paid && days != null && days < 0
    val soon = !card.paid && days != null && days in 0..3
    val statusColor = when {
        card.paid -> Credit
        overdue || soon -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.CreditCard, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("${card.bank}${card.tail?.let { " •• $it" } ?: ""}", fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val due = card.dueEpochDay?.let { d ->
                val date = app.sift.sms.classify.Extractors.pretty(LocalDate.ofEpochDay(d)).substringBeforeLast(" ")
                when {
                    card.paid -> if (card.paidFromSms) "Paid (payment SMS received)" else "Marked as paid"
                    days == null -> "Due $date"
                    days < 0 -> "Overdue by ${-days} day${if (days < -1) "s" else ""} (was due $date)"
                    days == 0L -> "Due today"
                    days == 1L -> "Due tomorrow"
                    else -> "Due $date · in $days days"
                }
            } ?: if (card.paid) "Paid" else "Due date not in SMS"
            Text(due, fontSize = 13.sp, color = statusColor, fontWeight = if (overdue || soon) FontWeight.SemiBold else FontWeight.Normal)
            card.minDue?.let { Text("Minimum due ${rupees(it)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            billProgress(card)?.let { Text(it, fontSize = 12.sp, color = CardPayBlue, fontWeight = FontWeight.Medium) }
        }
        Column(horizontalAlignment = Alignment.End) {
            card.totalDue?.let { Text(rupees(it), fontWeight = FontWeight.SemiBold, color = if (card.paid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) }
            if (!card.paidFromSms) TextButton(onClick = onPaid, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text(if (card.paid) "Undo" else "Mark paid", fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun BalanceHeader(f: FinanceOverview, show: Boolean, onToggle: () -> Unit) {
    val latest = f.accounts.mapNotNull { a -> a.balanceAt.takeIf { a.balance != null } }.maxOrNull()
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Show balance", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Text("Balance from SMS, actual may vary", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = show, onCheckedChange = { onToggle() })
        }
        if (latest != null) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val recent = System.currentTimeMillis() - latest < 2 * 86_400_000L
            Icon(
                if (recent) Icons.Default.CheckCircle else Icons.Default.Schedule, null, Modifier.size(18.dp),
                tint = if (recent) Credit else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(if (recent) "Recently updated" else "Last update ${formatTime(latest)}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AccountSection(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AccountRow(a: Account, show: Boolean, onClick: () -> Unit) {
    val fresh = a.balance != null && System.currentTimeMillis() - a.balanceAt < 86_400_000L
    val day = java.text.SimpleDateFormat("dd MMM", Locale.ENGLISH)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(8.dp)) {
            if (fresh) Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.error, CircleShape))
        }
        Column(Modifier.weight(1f)) {
            Text(
                a.bank.uppercase() + (a.tail?.let { " XX$it" } ?: ""),
                fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    a.balance == null && a.isCredit -> "Last activity ${formatTime(a.lastActivity)}"
                    a.balance == null -> "Balance not in SMS · used ${formatTime(a.lastActivity)}"
                    a.isLimit || a.isCredit -> "Avl limit on ${day.format(java.util.Date(a.balanceAt))}"
                    else -> "Avbl bal on ${day.format(java.util.Date(a.balanceAt))}"
                },
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        a.balance?.let { b ->
            Text(
                if (show) rupees(b) else "₹ •••••", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = if (show) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountCard(a: Account, onClick: () -> Unit) {
    Surface(border = app.sift.sms.ui.theme.wireStroke(), onClick = onClick, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.width(210.dp)) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (a.isCard) Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(a.bank, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                (if (a.isCard) "Card" else "A/c") + (a.tail?.let { " •• $it" } ?: ""),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(14.dp))
            val bal = a.balance
            if (bal != null) {
                Text(if (a.isLimit) "Available limit" else "Balance", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rupees(bal), style = MaterialTheme.typography.titleLarge)
                Text("as of ${formatTime(a.balanceAt)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Balance not in SMS", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Last used ${formatTime(a.lastActivity)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val CardPayBlue = Color(0xFF1E88E5)

/** "Minimum paid · ₹409.71 left" / "Partly paid · ₹2,000 left" for a card bill with part-payments. */
private fun billProgress(card: CardBill): String? {
    val left = card.left ?: return null
    if (card.paidAmount <= 0) return null
    return (if (card.minPaid) "Minimum paid · " else "Partly paid · ") + "${rupees(left)} left"
}

@Composable
private fun TxnRow(t: Txn, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val tint = if (t.cardPay) CardPayBlue else if (t.debit) Debit else Credit
        Box(
            Modifier.size(42.dp).background(tint.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when { t.cardPay -> Icons.Default.Check; t.debit -> Icons.Default.ArrowUpward; else -> Icons.Default.ArrowDownward },
                null, tint = tint,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Mode first when the title is a payee name: "UPI · HDFC Bank •• 7088 · 2:03 pm".
            val modePrefix = if (t.merchant != null && t.mode != null && !t.cardPay) "${t.mode} · " else ""
            Text(
                if (t.cardPay) "Card bill payment · ${formatTime(t.date)}"
                else modePrefix + "${t.bank}${t.tail?.let { " •• $it" } ?: ""} · ${formatTime(t.date)}" + (if (t.debit && t.category != Categories.OTHER) " · ${t.category}" else ""),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text((if (t.cardPay) "" else if (t.debit) "−" else "+") + t.label, color = tint, fontWeight = FontWeight.SemiBold)
    }
}
