@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.sift.sms.ui.conversation

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.CheckCircle
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.activity.compose.BackHandler
import app.sift.sms.data.PendingFocus
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.telephony.SmsMessage
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.TextButton
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SuggestionChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import app.sift.sms.work.Scheduler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.Extractors
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.data.Message
import app.sift.sms.data.MsgStatus
import app.sift.sms.notify.Notifier
import app.sift.sms.ui.ThreadViewModel
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.common.TimeBar
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.Snackbar
import app.sift.sms.ui.common.richText
import app.sift.sms.ui.inbox.reminderIcon
import app.sift.sms.work.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ConversationScreen(vm: ThreadViewModel, initialDraft: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val messages by vm.messages.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val photo by vm.photo.collectAsStateWithLifecycle()
    val address by vm.address.collectAsStateWithLifecycle()
    val starred by vm.starredIds.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf(initialDraft?.takeIf { it.isNotEmpty() } ?: vm.savedDraft) }
    val muted by vm.muted.collectAsStateWithLifecycle()
    val isMuted = vm.threadId in muted
    val scheduled by vm.scheduled.collectAsStateWithLifecycle()
    var scheduleDialog by remember { mutableStateOf(false) }
    var simIndex by rememberSaveable { mutableIntStateOf(vm.defaultSimIndex) }
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val canReply = address.isNotBlank() && vm.sender.type == MessageClassifier.SenderType.PERSONAL
    val chatSender = remember(address) { MessageClassifier.parseSender(address) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }
    // Export chat as PDF: pick what to include, then where to save.
    var pdfScope by remember { mutableStateOf(false) }
    var pdfRange by remember { mutableStateOf<Triple<Long?, Long?, Set<Long>?>?>(null) }
    val exporting by vm.exporting.collectAsStateWithLifecycle()
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val r = pdfRange; pdfRange = null
        if (uri != null && r != null) {
            Toast.makeText(ctx, "Saving PDF…", Toast.LENGTH_SHORT).show()
            vm.exportPdf(uri, title, r.first, r.second, r.third) { res ->
                Toast.makeText(ctx, res.fold({ "PDF saved · $it page${if (it == 1) "" else "s"}" }, { "Couldn't save the PDF" }), Toast.LENGTH_LONG).show()
            }
        }
    }
    fun startPdf(from: Long?, to: Long?, ids: Set<Long>?) {
        pdfRange = Triple(from, to, ids)
        val safe = title.replace(Regex("""[^\p{L}\p{N} ._-]"""), "").trim().ifEmpty { "chat" }.take(40)
        pdfLauncher.launch("Sift chat - $safe - ${java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ENGLISH).format(java.util.Date())}.pdf")
    }
    if (pdfScope) PdfScopeDialog(onDismiss = { pdfScope = false }) { from, to -> pdfScope = false; startPdf(from, to, null) }
    if (confirmDeleteChat) AlertDialog(
        onDismissRequest = { confirmDeleteChat = false },
        title = { Text("Delete this conversation?") },
        text = {
            val hasMoney = messages.any { it.result.money != null }
            Text(
                "It'll be moved to Bin and can be restored for 30 days." +
                    if (hasMoney) "\n\nTransactions in this chat will no longer count in Finance." else "",
            )
        },
        confirmButton = {
            TextButton(onClick = { confirmDeleteChat = false; vm.deleteThread(); onBack() }) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDeleteChat = false }) { Text("Cancel") } },
    )

    if (renaming) {
        var text by remember { mutableStateOf(vm.customSenderName() ?: title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename sender") },
            text = {
                Column {
                    androidx.compose.material3.OutlinedTextField(text, { text = it.take(40) }, singleLine = true, label = { Text("Name") })
                    Text("Only on this phone. Leave empty to use the default name.", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.renameSender(text); renaming = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    val subId = vm.sims.getOrNull(simIndex)?.subId
    val reversed = messages.asReversed()
    // Message selection (long-press): Copy / Star / Delete for one or many messages.
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    val selMsgs = messages.filter { it.id in selected }
    var details by remember { mutableStateOf<Message?>(null) }
    var selectText by remember { mutableStateOf<Message?>(null) } // "Select text": pick part of one message
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    BackHandler(enabled = selecting) { selected = emptySet() }
    LaunchedEffect(messages) { // drop ids that no longer exist
        if (selecting) selected = selected.filter { id -> messages.any { it.id == id } }.toSet()
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                val shownAt = remember(data) { System.currentTimeMillis() }
                Snackbar(
                    modifier = Modifier.padding(12.dp),
                    action = data.visuals.actionLabel?.let { label -> { TextButton(onClick = { data.performAction() }) { Text(label) } } },
                ) {
                    Column {
                        Text(data.visuals.message)
                        if (data.visuals.actionLabel != null) TimeBar(shownAt, UNDO_MS, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.inversePrimary)
                    }
                }
            }
        },
        topBar = {
          if (selecting) {
            val allStarred = selMsgs.isNotEmpty() && selMsgs.all { it.id in starred }
            var selMenu by remember { mutableStateOf(false) }
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = { IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Default.Close, "Clear selection") } },
                title = { Text("${selected.size} selected") },
                actions = {
                    IconButton(onClick = {
                        val text = selMsgs.sortedBy { it.date }.joinToString("\n\n") { it.body }
                        Notifier.copyToClipboard(ctx, "Message", text)
                        Toast.makeText(ctx, if (selMsgs.size == 1) "Copied" else "Copied ${selMsgs.size} messages", Toast.LENGTH_SHORT).show()
                        selected = emptySet()
                    }) { Icon(Icons.Default.ContentCopy, "Copy") }
                    IconButton(onClick = {
                        vm.starMany(selMsgs, star = !allStarred)
                        Toast.makeText(ctx, if (allStarred) "Unstarred" else "Starred", Toast.LENGTH_SHORT).show()
                        selected = emptySet()
                    }) { Icon(if (allStarred) Icons.Default.Star else Icons.Outlined.StarBorder, if (allStarred) "Unstar" else "Star") }
                    IconButton(onClick = {
                        val ids = selected; val n = ids.size
                        val hasMoney = selMsgs.any { it.result.money != null }
                        selected = emptySet()
                        vm.deleteMany(ids) { batch ->
                            scope.launch {
                                // Undo stays 6 s; the bar's line runs out with it (cancelling the wait dismisses the bar).
                                val res = kotlinx.coroutines.withTimeoutOrNull(UNDO_MS) {
                                    snackbar.showSnackbar(
                                        (if (n == 1) "Message moved to Bin" else "$n messages moved to Bin") +
                                            if (hasMoney) " · no longer counted in Finance" else "",
                                        actionLabel = if (batch != null) "Undo" else null, duration = SnackbarDuration.Indefinite,
                                    )
                                }
                                if (res == SnackbarResult.ActionPerformed && batch != null) vm.undoDelete(batch)
                            }
                        }
                    }) { Icon(Icons.Outlined.Delete, "Delete") }
                    Box {
                        IconButton(onClick = { selMenu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = selMenu, onDismissRequest = { selMenu = false }, shape = RoundedCornerShape(16.dp)) {
                            if (selMsgs.size == 1) DropdownMenuItem(text = { Text("Select text") }, onClick = {
                                selMenu = false; selectText = selMsgs.first(); selected = emptySet()
                            })
                            DropdownMenuItem(text = { Text("Select all") }, onClick = { selMenu = false; selected = messages.map { it.id }.toSet() })
                            DropdownMenuItem(text = { Text("Export as PDF") }, enabled = !exporting, onClick = {
                                selMenu = false; val ids = selected; selected = emptySet(); startPdf(null, null, ids)
                            })
                            DropdownMenuItem(text = { Text("Share") }, onClick = {
                                selMenu = false
                                val text = selMsgs.sortedBy { it.date }.joinToString("\n\n") { it.body }
                                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))
                                selected = emptySet()
                            })
                            if (selMsgs.size == 1) DropdownMenuItem(text = { Text("Message details") }, onClick = {
                                selMenu = false; details = selMsgs.first(); selected = emptySet()
                            })
                        }
                    }
                },
            )
          } else {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(title.ifBlank { "#" }, size = 40, photo = photo, color = chatSender.rcsColor)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(title, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                if (isMuted) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(Icons.Outlined.NotificationsOff, "Muted", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            // RCS Business: name decoded from Google's sender ID; Sift can't check the verified badge offline.
                            if (chatSender.isRcs) Text("RCS business · name from sender ID", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            else if (title != address && address.isNotBlank()) Text(address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                actions = {
                    if (canReply) IconButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$address")))
                    }) { Icon(Icons.Default.Call, "Call") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                            if (canReply) DropdownMenuItem(text = { Text("Schedule message") }, onClick = {
                                menu = false
                                if (draft.isBlank()) Toast.makeText(ctx, "Type the message first, then schedule it", Toast.LENGTH_SHORT).show()
                                else scheduleDialog = true
                            })
                            DropdownMenuItem(text = { Text("Mark as unread") }, onClick = {
                                menu = false; vm.markUnread(); onBack()
                            })
                            DropdownMenuItem(text = { Text(if (isMuted) "Unmute notifications" else "Mute notifications") }, onClick = {
                                menu = false; vm.setMuted(!isMuted)
                                Toast.makeText(ctx, if (isMuted) "Notifications on" else "Muted. Messages still arrive, silently.", Toast.LENGTH_SHORT).show()
                            })
                            DropdownMenuItem(text = { Text("Export chat as PDF") }, enabled = !exporting, onClick = { menu = false; pdfScope = true })
                            if (!canReply && address.isNotBlank()) DropdownMenuItem(text = { Text("Rename sender") }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text("Block sender") }, onClick = {
                                menu = false; vm.block(); Toast.makeText(ctx, "Blocked", Toast.LENGTH_SHORT).show(); onBack()
                            })
                            DropdownMenuItem(text = { Text("Delete conversation") }, onClick = {
                                menu = false; confirmDeleteChat = true
                            })
                        }
                    }
                },
            )
          }
        },
        bottomBar = {
            if (canReply) Column {
                scheduled.forEach { sc ->
                    ScheduledRow(sc.body, sc.sendAt, onSendNow = { vm.sendScheduledNow(sc.id) }, onCancel = {
                        vm.cancelScheduled(sc.id); Toast.makeText(ctx, "Scheduled message cancelled", Toast.LENGTH_SHORT).show()
                    })
                }
                Composer(
                    draft = draft, onDraft = { draft = it; vm.saveDraft(it) },
                    onSchedule = { scheduleDialog = true },
                    quickReplies = if (prefs.quickReplies && draft.isEmpty()) remember(prefs.quickReplyList, draft) {
                        app.sift.sms.data.QuickReplyUse.ordered(ctx, prefs.quickReplyList)
                    } else emptyList(),
                    simLabel = if (vm.sims.size > 1) vm.sims[simIndex].label else null,
                    onSwitchSim = { simIndex = (simIndex + 1) % vm.sims.size.coerceAtLeast(1) },
                    onSend = { vm.send(draft, subId); draft = ""; vm.saveDraft(""); scope.launch { listState.animateScrollToItem(0) } },
                )
            } else if (address.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Text(
                        "This sender can't receive replies",
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
            }
        },
    ) { padding ->
        val scam = messages.lastOrNull { it.scam != null }?.scam
        Column(Modifier.padding(padding).fillMaxSize()) {
        if (scam != null) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Possible scam", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            "${scam.reason}. Links are disabled. Don't call back or share OTPs.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    TextButton(onClick = {
                        vm.block(); Toast.makeText(ctx, "Blocked", Toast.LENGTH_SHORT).show(); onBack()
                    }) { Text("Block", color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
        // Opened from a transaction, OTP, reminder or search result: jump to that message and flash it.
        var focusId by remember { mutableStateOf(PendingFocus.take(vm.threadId)) }
        var flashId by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(messages, focusId) {
            val id = focusId ?: return@LaunchedEffect
            val idx = reversed.indexOfFirst { it.id == id }
            if (idx < 0) return@LaunchedEffect // not loaded yet
            focusId = null
            listState.scrollToItem(idx, scrollOffset = -220)
            flashId = id
            kotlinx.coroutines.delay(3300)
            flashId = null
        }
        // Keep the newest message in view: after sending, when one arrives while you're at the bottom,
        // and when the keyboard opens.
        val newestId = reversed.firstOrNull()?.id
        val newestOutgoing = reversed.firstOrNull()?.incoming == false
        var lastNewest by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(newestId) {
            val prev = lastNewest
            lastNewest = newestId
            if (prev == null || newestId == null || newestId == prev || focusId != null) return@LaunchedEffect
            if (newestOutgoing || listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
        }
        val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(imeBottom > 0) {
            if (imeBottom > 0 && listState.firstVisibleItemIndex <= 1) listState.animateScrollToItem(0)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        ) {
            itemsIndexed(reversed, key = { _, m -> m.id }) { i, m ->
                // reversed list: i-1 is the newer neighbour, i+1 the older one
                val older = reversed.getOrNull(i + 1)
                val newer = reversed.getOrNull(i - 1)
                val day = dayOf(m.date)
                val joinOlder = older != null && older.incoming == m.incoming && dayOf(older.date) == day && m.date - older.date < 5 * 60_000
                val joinNewer = newer != null && newer.incoming == m.incoming && dayOf(newer.date) == day && newer.date - m.date < 5 * 60_000
                Column(Modifier.animateItem()) { // deleted / undone / new messages slide and fade instead of jumping
                    if (older == null || dayOf(older.date) != day) DaySeparator(m.date)
                    Bubble(
                        m, joinOlder, joinNewer, isStarred = m.id in starred, vm = vm, onRetry = { vm.retry(m, subId) },
                        isSelected = m.id in selected, selecting = selecting, flash = flashId == m.id,
                        onToggle = { selected = if (m.id in selected) selected - m.id else selected + m.id },
                    )
                }
            }
        }
        }
    }

    selectText?.let { m ->
        // Android's own text selection: drag the handles, then Copy / Share / Select all (Translate if installed).
        AlertDialog(
            onDismissRequest = { selectText = null },
            title = { Text("Select text") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text("Drag the handles to choose part of the message.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(m.body, fontSize = 18.sp, lineHeight = 26.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectText = null }) { Text("Done") } },
        )
    }

    details?.let { m ->
        val fmt = java.text.SimpleDateFormat("d MMM yyyy, hh:mm a", java.util.Locale.ENGLISH)
        AlertDialog(
            onDismissRequest = { details = null },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } },
            title = { Text("Message details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text((if (m.incoming) "From: " else "To: ") + address)
                    Text((if (m.incoming) "Received: " else "Sent: ") + fmt.format(java.util.Date(m.date)))
                    vm.simName(m.subId)?.let { Text("SIM: $it") }
                    Text("Type: " + if (m.isMms) "MMS" else "SMS")
                    if (!m.incoming) Text("Status: " + m.status.name.lowercase().replaceFirstChar { it.uppercase() })
                    Text("Characters: ${m.body.length}")
                }
            },
        )
    }

    if (scheduleDialog) ScheduleDialog(
        onPick = { at ->
            vm.schedule(draft, at, subId); draft = ""; vm.saveDraft("")
            Toast.makeText(ctx, "Scheduled for ${scheduleLabel(at)}", Toast.LENGTH_SHORT).show()
        },
        onDismiss = { scheduleDialog = false },
    )
}

@Composable
private fun ScheduledRow(body: String, at: Long, onSendNow: () -> Unit, onCancel: () -> Unit) {
    Surface(border = app.sift.sms.ui.theme.wireStroke(), 
        color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp),
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Scheduled · ${scheduleLabel(at)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(body, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            TextButton(onClick = onSendNow) { Text("Send now") }
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel scheduled message") }
        }
    }
}

private fun scheduleLabel(at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    val time = t.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
    val today = LocalDate.now()
    return when (t.toLocalDate()) {
        today -> "Today, $time"
        today.plusDays(1) -> "Tomorrow, $time"
        else -> t.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", java.util.Locale.ENGLISH))
    }
}

/** Quick picks plus a full date & time picker. Calls [onPick] with epoch millis. */
@Composable
private fun ScheduleDialog(onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val now = java.time.LocalDateTime.now()
    fun at(d: java.time.LocalDateTime) = d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val tonight = now.toLocalDate().atTime(21, 0).let { if (it.isAfter(now.plusMinutes(5))) it else null }
    val options = listOfNotNull(
        "In 1 hour" to at(now.plusHours(1).withSecond(0).withNano(0)),
        tonight?.let { "Tonight, 9:00 PM" to at(it) },
        "Tomorrow, 9:00 AM" to at(now.toLocalDate().plusDays(1).atTime(9, 0)),
    )
    val exact = Scheduler.canBeExact(ctx)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule message") },
        text = {
            Column {
                options.forEach { (label, millis) ->
                    Text(label, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(millis); onDismiss() }.padding(vertical = 14.dp, horizontal = 4.dp), fontSize = 16.sp)
                }
                Text(
                    "Pick date & time",
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                        android.app.DatePickerDialog(ctx, { _, y, m, d ->
                            android.app.TimePickerDialog(ctx, { _, h, min ->
                                val picked = java.time.LocalDateTime.of(y, m + 1, d, h, min)
                                if (picked.isAfter(java.time.LocalDateTime.now())) { onPick(at(picked)); onDismiss() }
                                else Toast.makeText(ctx, "Pick a time in the future", Toast.LENGTH_SHORT).show()
                            }, now.hour, now.minute, android.text.format.DateFormat.is24HourFormat(ctx)).show()
                        }, now.year, now.monthValue - 1, now.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
                    }.padding(vertical = 14.dp, horizontal = 4.dp),
                    fontSize = 16.sp, color = MaterialTheme.colorScheme.primary,
                )
                if (!exact && android.os.Build.VERSION.SDK_INT >= 31) {
                    Spacer(Modifier.height(8.dp))
                    Text("Android may send it a few minutes late. Allow alarms for Sift to send at the exact minute.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = {
                        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }
                    }) { Text("Allow exact time") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
private fun DaySeparator(millis: Long) {
    val d = dayOf(millis)
    val today = LocalDate.now()
    val label = when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> Extractors.pretty(d).let { if (d.year == today.year) it.substringBeforeLast(" ") else it }
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Composer(
    draft: String, onDraft: (String) -> Unit, onSchedule: () -> Unit, quickReplies: List<String>,
    simLabel: String?, onSwitchSim: () -> Unit, onSend: () -> Unit,
) {
    Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
        val chipCtx = LocalContext.current
        if (quickReplies.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickReplies.forEach { r ->
                    SuggestionChip(onClick = { app.sift.sms.data.QuickReplyUse.record(chipCtx, r); onDraft(r) }, label = { Text(r) }, shape = CircleShape)
                }
            }
        }
        // One quiet line above the box: SIM (tap to switch) and, while typing, characters left.
        val hintPrefs = remember { chipCtx.getSharedPreferences("sift_state", android.content.Context.MODE_PRIVATE) }
        var showScheduleHint by remember { mutableStateOf(!hintPrefs.getBoolean("schedule_hint_done", false)) }
        if (simLabel != null || draft.isNotEmpty()) {
            Row(Modifier.padding(start = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (simLabel != null) {
                    Text(
                        "${simLabel.replace("SIM ", "SIM")} ▾", fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onSwitchSim).padding(horizontal = 4.dp, vertical = 2.dp)
                            .semantics { contentDescription = "Sending from $simLabel. Tap to switch SIM" },
                    )
                }
                if (draft.isNotEmpty()) {
                    // [messages, units used, units left in current part, encoding]; encoding 3 = Unicode (Malayalam, emoji): 70 per SMS.
                    val len = SmsMessage.calculateLength(draft, false)
                    Text(
                        (if (simLabel != null) " · " else "") + "${len[2]} left · ${len[0]} SMS" + if (len[3] == 3) " · Unicode" else "",
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (showScheduleHint && draft.isNotBlank()) {
            Text(
                "Tip: long-press Send to schedule", Modifier.padding(start = 18.dp, bottom = 4.dp),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Surface(border = app.sift.sms.ui.theme.wireStroke(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                TextField(
                    value = draft, onValueChange = onDraft, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Text message") }, maxLines = 6,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            }
            Spacer(Modifier.width(8.dp))
            // Tap = send now; long-press = schedule (as in Google / Samsung Messages).
            val enabled = draft.isNotBlank()
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            Box(
                Modifier.size(56.dp).clip(CircleShape)
                    .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    .combinedClickable(
                        enabled = enabled,
                        onClickLabel = "Send", onLongClickLabel = "Schedule",
                        onClick = onSend,
                        onLongClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            if (showScheduleHint) { showScheduleHint = false; hintPrefs.edit().putBoolean("schedule_hint_done", true).apply() }
                            onSchedule()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send, "Send. Long-press to schedule",
                    tint = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                )
            }
        }
    }
}

@Composable
private fun Bubble(
    m: Message, joinOlder: Boolean, joinNewer: Boolean, isStarred: Boolean, vm: ThreadViewModel, onRetry: () -> Unit,
    isSelected: Boolean, selecting: Boolean, onToggle: () -> Unit, flash: Boolean = false,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val bg = if (m.incoming) scheme.surfaceContainerHigh else scheme.primary
    val fg = if (m.incoming) scheme.onSurface else scheme.onPrimary
    val big = 22.dp
    val small = 6.dp
    val shape = if (m.incoming) RoundedCornerShape(
        topStart = if (joinOlder) small else big, topEnd = big, bottomEnd = big, bottomStart = if (joinNewer) small else big,
    ) else RoundedCornerShape(
        topStart = big, topEnd = if (joinOlder) small else big, bottomEnd = if (joinNewer) small else big, bottomStart = big,
    )
    Column(
        Modifier.fillMaxWidth()
            .background(if (isSelected) scheme.primary.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(18.dp))
            .combinedClickable(enabled = selecting, onClick = onToggle)
            .padding(top = if (joinOlder) 2.dp else 8.dp),
        horizontalAlignment = if (m.incoming) Alignment.Start else Alignment.End,
    ) {
        Box {
            // "Jump to this message": outline around the bubble that pulses twice, then fades.
            val pulse = remember { Animatable(0f) }
            LaunchedEffect(flash) {
                if (!flash) { pulse.animateTo(0f, tween(300)); return@LaunchedEffect }
                repeat(2) { pulse.animateTo(1f, tween(260)); pulse.animateTo(0.35f, tween(260)) }
                pulse.animateTo(1f, tween(200))
                kotlinx.coroutines.delay(700)
                pulse.animateTo(0f, tween(900))
            }
            Surface(
                shape = shape, color = bg,
                border = if (pulse.value > 0.01f) BorderStroke(2.5.dp, scheme.primary.copy(alpha = pulse.value))
                    else if (m.incoming) app.sift.sms.ui.theme.wireStroke() else null,
                shadowElevation = (pulse.value * 6).dp,
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Column(
                    Modifier
                        .combinedClickable(
                            onClick = { if (selecting) onToggle() else if (m.status == MsgStatus.FAILED) onRetry() },
                            onLongClick = onToggle,
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                ) {
                    if (m.incoming) RichCard(m)
                    m.imageUris.forEach { MmsImage(it) }
                    if (m.body.isNotEmpty()) Text(richText(m.body, if (m.incoming) scheme.primary else scheme.onPrimary, links = m.scam == null), color = fg, style = MaterialTheme.typography.bodyLarge)
                    if (m.body.isEmpty() && m.imageUris.isEmpty() && m.isMms) Text("Media message", color = fg)
                    // Footer inside the bubble: time · SIM it came in on / went out from · delivery status.
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isStarred) {
                            Icon(Icons.Default.Star, null, Modifier.size(12.dp), tint = fg.copy(alpha = 0.7f))
                            Spacer(Modifier.width(4.dp))
                        }
                        val status = when (m.status) {
                            MsgStatus.SENDING -> "  · Sending…"
                            MsgStatus.SENT -> if (m.incoming) "" else "  · Sent"
                            MsgStatus.DELIVERED -> "  · Delivered"
                            MsgStatus.FAILED -> "  · Not sent, tap to retry"
                            MsgStatus.RECEIVED -> ""
                        }
                        Text(
                            timeOnly.format(java.util.Date(m.date)) + (vm.simName(m.subId)?.let { "   $it" } ?: "") + status,
                            fontSize = 12.sp,
                            color = if (m.status == MsgStatus.FAILED) scheme.error else fg.copy(alpha = 0.65f),
                        )
                    }
                }
            }
            if (isSelected) Icon(
                Icons.Default.CheckCircle, null,
                Modifier.align(if (m.incoming) Alignment.TopEnd else Alignment.TopStart).offset(x = if (m.incoming) 8.dp else (-8).dp, y = (-6).dp)
                    .size(22.dp).background(scheme.surface, CircleShape),
                tint = scheme.primary,
            )
        }
        // Copy chip only on received OTPs; your own sent message doesn't need one.
        m.result.otp?.takeIf { m.incoming }?.let { otp ->
            AssistChip(
                onClick = {
                    Notifier.copyToClipboard(ctx, "OTP", otp)
                    Toast.makeText(ctx, "Copied $otp", Toast.LENGTH_SHORT).show()
                },
                label = { Text("Copy $otp", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp)) },
                shape = CircleShape,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private val timeOnly = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.ENGLISH)

/** Structured card for bill and travel messages, shown at the top of the bubble. */
@Composable
private fun RichCard(m: Message) {
    val card = remember(m.id) {
        val sender = MessageClassifier.parseSender(m.address)
        if (m.isMms || sender.type != MessageClassifier.SenderType.BUSINESS) return@remember null
        if (m.result.category == Category.OTP) return@remember null
        if (app.sift.sms.classify.WeatherAlerts.isAlert(sender, m.body)) {
            val at = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(m.date))
            return@remember if (app.sift.sms.classify.WeatherAlerts.isFresh(m.date)) Triple("WEATHER", "Weather alert", "From the disaster management authority · issued $at")
            else Triple("WEATHER_OLD", "Older alert", "Issued ${Extractors.pretty(Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).toLocalDate())} $at · may no longer apply")
        }
        if (app.sift.sms.classify.SafetyTips.isTip(sender, m.body, m.result, m.scam)) {
            val who = app.sift.sms.classify.FinanceRules.knownName(sender.header) ?: "the government"
            return@remember Triple("SAFETY", "Safety tip from $who", "Genuine banks and officials never ask for your OTP, PIN or CVV")
        }
        val msgDay = Instant.ofEpochMilli(m.date).atZone(ZoneId.systemDefault()).toLocalDate()
        Extractors.delivery(m.body, sender.header, msgDay)?.takeIf { m.result.category != Category.PROMOTION }?.let { d ->
            val head = (d.merchant ?: "Order") + " · " + d.status.label
            val sub = listOfNotNull(
                d.item,
                d.eta?.let { "Arriving ${Reminders.whenText(it.toEpochDay())} · ${Extractors.pretty(it)}" },
                d.orderId?.let { "Order $it" },
            ).joinToString("\n")
            return@remember Triple("DELIVERY", head, sub)
        }
        Extractors.dataUsed(m.body)?.let { pct ->
            return@remember Triple("DATA", "${Extractors.operatorOf(sender.header, m.body) ?: "Mobile"} data · $pct% used", if (pct >= 100) "Daily high-speed data is over" else "${100 - pct}% of today's data left")
        }
        Extractors.recharge(m.body, sender.header, msgDay)?.let { rc ->
            val head = "${rc.operator ?: "Mobile"} recharge" + (rc.amount?.let { " · ₹$it" } ?: "")
            val sub = if (rc.expired) "Plan has expired" else rc.expiry?.let { "Validity ends ${Reminders.whenText(it.toEpochDay())} · ${Extractors.pretty(it)}" }.orEmpty()
            return@remember Triple("RECHARGE", head, sub)
        }
        when (m.result.category) {
            Category.BILL -> Extractors.bill(m.body, msgDay)?.let { b ->
                val due = b.due?.let { "Due ${Extractors.pretty(it)} · ${Reminders.whenText(it.toEpochDay())}" }
                val head = Reminders.money(b.amount) ?: if (m.body.contains("renew", ignoreCase = true)) "Renewal due" else "Bill due"
                Triple("BILL", head, listOfNotNull(due, Reminders.money(b.minDue)?.let { "Min $it" }).joinToString("\n"))
            }
            Category.OTP, Category.PROMOTION, Category.PERSONAL -> null
            else -> Extractors.travel(m.body, msgDay)?.let { t ->
                val head = listOfNotNull(t.number, t.route).joinToString(" · ").ifEmpty { t.kind.name.lowercase().replaceFirstChar { it.uppercase() } }
                val sub = listOfNotNull(
                    t.date?.let { Extractors.pretty(it) + (t.time?.let { tm -> " · $tm" } ?: "") },
                    t.seat?.let { "Seat $it" }, t.pnr?.let { "PNR $it" },
                ).joinToString("\n")
                Triple(t.kind.name, head, sub)
            }
        }
    } ?: return
    // Safety tips use a fixed calm blue in every theme (never red: it's advice, not a warning).
    val safety = card.first == "SAFETY"
    val weather = card.first == "WEATHER"
    val oldWeather = card.first == "WEATHER_OLD"
    val fixed = safety || weather // fixed colours in every theme
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val wire = app.sift.sms.ui.theme.LocalWireframe.current
    val bg = when {
        oldWeather -> MaterialTheme.colorScheme.surfaceVariant
        !fixed -> MaterialTheme.colorScheme.tertiaryContainer
        wire -> MaterialTheme.colorScheme.background
        weather -> if (dark) AlertAmberDarkBg else AlertAmberLightBg
        dark -> SafetyBlueDarkBg
        else -> SafetyBlueLightBg
    }
    val fg = when {
        oldWeather -> MaterialTheme.colorScheme.onSurfaceVariant
        !fixed -> MaterialTheme.colorScheme.onTertiaryContainer
        weather -> if (dark) AlertAmberDarkFg else AlertAmberLightFg
        dark -> SafetyBlueDarkFg
        else -> SafetyBlueLightFg
    }
    val border = if (fixed && wire) androidx.compose.foundation.BorderStroke(1.dp, fg) else app.sift.sms.ui.theme.wireStroke()
    Surface(border = border, shape = RoundedCornerShape(16.dp), color = bg, modifier = Modifier.padding(bottom = 8.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                when { safety -> Icons.Outlined.Shield; weather || oldWeather -> Icons.Outlined.WarningAmber; else -> reminderIcon(card.first) },
                null, tint = fg,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(card.second, fontWeight = FontWeight.SemiBold, color = fg)
                if (card.third.isNotBlank()) Text(card.third, fontSize = 13.sp, color = fg)
            }
        }
    }
}

@Composable
private fun MmsImage(uri: Uri) {
    val ctx = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1080) sample *= 2
                ctx.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(
            it.asImageBitmap(), null,
            Modifier.fillMaxWidth().height(220.dp).padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}


/** What to put in the PDF: whole chat, a recent period, or a custom date range. */
@Composable
private fun PdfScopeDialog(onDismiss: () -> Unit, onPick: (Long?, Long?) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val day = 86_400_000L
    val now = System.currentTimeMillis()
    if (custom) {
        val state = androidx.compose.material3.rememberDateRangePickerState()
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val start = state.selectedStartDateMillis ?: return@TextButton
                        // The picker gives UTC midnights; cover the whole local days.
                        val zone = java.util.TimeZone.getDefault()
                        val from = start - zone.getOffset(start)
                        val endDay = state.selectedEndDateMillis ?: start
                        onPick(from, endDay - zone.getOffset(endDay) + day)
                    },
                ) { Text("Export") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) {
            androidx.compose.material3.DateRangePicker(state, Modifier.weight(1f), title = { Text("Choose dates", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export chat as PDF") },
        text = {
            Column {
                listOf<Pair<String, () -> Unit>>(
                    "Whole chat" to { onPick(null, null) },
                    "Last 30 days" to { onPick(now - 30 * day, null) },
                    "Last 6 months" to { onPick(now - 183 * day, null) },
                    "Choose dates…" to { custom = true },
                ).forEach { (label, action) ->
                    TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) { Text(label, Modifier.fillMaxWidth()) }
                }
                Text(
                    "Saved where you choose. Photos show as [Photo]. To export only some messages, long-press them and use ⋮ → Export as PDF.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val UNDO_MS = 6_000L

private val AlertAmberLightBg = Color(0xFFFFF0D6)
private val AlertAmberLightFg = Color(0xFF6B3A00)
private val AlertAmberDarkBg = Color(0xFF4A3000)
private val AlertAmberDarkFg = Color(0xFFFFDDB3)
private val SafetyBlueLightBg = Color(0xFFE3F0FF)
private val SafetyBlueLightFg = Color(0xFF0B3D91)
private val SafetyBlueDarkBg = Color(0xFF12305A)
private val SafetyBlueDarkFg = Color(0xFFCFE3FF)
