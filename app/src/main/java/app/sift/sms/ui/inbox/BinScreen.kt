package app.sift.sms.ui.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.HourglassBottom
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.Extractors
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.data.BIN_DAYS
import app.sift.sms.data.BinMessage
import app.sift.sms.sift
import app.sift.sms.ui.MainViewModel
import app.sift.sms.ui.common.Avatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One bin entry: a single deleted message, or a whole deleted chat. */
private data class BinEntry(val batch: String, val messages: List<BinMessage>) {
    val first get() = messages.first()
    val latest get() = messages.maxBy { it.date }
    val deletedAt get() = first.deletedAt
}

private const val DAY = 24L * 3_600_000L

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BinScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val raw by vm.bin.collectAsStateWithLifecycle(emptyList())
    val now = System.currentTimeMillis()
    val entries = remember(raw) {
        raw.filter { now - it.deletedAt < BIN_DAYS * DAY }
            .groupBy { it.batch }.map { (b, m) -> BinEntry(b, m) }
            .sortedByDescending { it.deletedAt }
    }
    val titles by produceState(emptyMap<String, Pair<String, String?>>(), entries) {
        value = withContext(Dispatchers.IO) {
            val repo = ctx.sift.repo
            entries.map { it.first.address }.distinct().associateWith { a ->
                val name = repo.contactName(a)
                (name ?: MessageClassifier.parseSender(a).header?.let(Extractors::prettyHeader) ?: a) to (if (name != null) repo.contactPhoto(a) else null)
            }
        }
    }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var confirm by remember { mutableStateOf<String?>(null) } // "empty" or "forever"
    var opened by remember { mutableStateOf<BinEntry?>(null) }
    var confirmOne by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.purgeBin() }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    fun toggle(b: String) { selected = if (b in selected) selected - b else selected + b }

    Scaffold(topBar = {
        if (selected.isEmpty()) TopAppBar(
            title = { Text("Bin") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { if (entries.isNotEmpty()) TextButton(onClick = { confirm = "empty" }) { Text("Empty bin") } },
        ) else TopAppBar(
            title = { Text("${selected.size} selected") },
            navigationIcon = { IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Default.Close, "Cancel selection") } },
            actions = {
                val all = selected.size == entries.size
                IconButton(onClick = { selected = if (all) emptySet() else entries.map { it.batch }.toSet() }) {
                    Icon(if (all) Icons.Default.Deselect else Icons.Default.SelectAll, if (all) "Clear selection" else "Select all")
                }
                IconButton(onClick = { vm.restoreBin(selected); selected = emptySet() }) { Icon(Icons.Outlined.RestoreFromTrash, "Restore") }
                IconButton(onClick = { confirm = "forever" }) { Icon(Icons.Outlined.DeleteForever, "Delete forever") }
            },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            if (entries.isNotEmpty()) item {
                Text(
                    "Deleted messages are kept here for $BIN_DAYS days, then deleted permanently. Tap one to restore it.",
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entries.isEmpty()) item {
                EmptyState(Art.BIN, "Bin is empty", "Messages you delete stay here for $BIN_DAYS days, so you can bring them back.")
            }
            items(entries, key = { it.batch }) { e ->
                val promo = e.batch.startsWith("p-")
                val (title, photo) = if (promo) "Auto-cleaned promotions" to null else titles[e.first.address] ?: (e.first.address to null)
                val isSel = e.batch in selected
                val daysLeft = (BIN_DAYS - (now - e.deletedAt) / DAY).coerceAtLeast(1)
                val ago = ((now - e.deletedAt) / DAY).let { if (it == 0L) "today" else if (it == 1L) "yesterday" else "$it days ago" }
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (isSel) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .combinedClickable(onClick = { if (selected.isEmpty()) opened = e else toggle(e.batch) }, onLongClick = { toggle(e.batch) })
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected.isNotEmpty()) { Checkbox(isSel, { toggle(e.batch) }); Spacer(Modifier.width(4.dp)) }
                    Avatar(title, size = 44, photo = photo)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, Modifier.weight(1f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (promo) Text("${e.messages.size} messages", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            else if (e.first.wholeChat) Text("Chat · ${e.messages.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(e.latest.body.replace('\n', ' '), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Deleted $ago · $daysLeft day${if (daysLeft == 1L) "" else "s"} left", fontSize = 12.sp,
                            color = if (daysLeft <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider(Modifier.padding(start = 78.dp, end = 20.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    opened?.let { e ->
        val promo = e.batch.startsWith("p-")
        val (title, photo) = if (promo) "Auto-cleaned promotions" to null else titles[e.first.address] ?: (e.first.address to null)
        BinItemSheet(
            e, title, photo, promo, now,
            onRestore = { vm.restoreBin(setOf(e.batch)); opened = null },
            onDeleteForever = { confirmOne = e.batch; opened = null },
            onDismiss = { opened = null },
        )
    }

    confirmOne?.let { batch ->
        ConfirmDelete("Delete forever?", "This message can't be restored after this.",
            onConfirm = { vm.deleteBinForever(setOf(batch)); confirmOne = null }, onDismiss = { confirmOne = null })
    }

    confirm?.let { kind ->
        val n = if (kind == "empty") entries.size else selected.size
        ConfirmDelete(
            if (kind == "empty") "Empty bin?" else "Delete $n item${if (n == 1) "" else "s"} forever?",
            if (kind == "empty") "All ${entries.size} item${if (entries.size == 1) "" else "s"} in Bin will be deleted permanently." else "These messages will be deleted permanently.",
            onConfirm = {
                if (kind == "empty") vm.emptyBin() else vm.deleteBinForever(selected)
                selected = emptySet(); confirm = null
            },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
private fun ConfirmDelete(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.errorContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(28.dp))
            }
        },
        title = { Text(title) },
        text = { Text(text + " This can't be undone.", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
                Text("Delete")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BinItemSheet(
    e: BinEntry, title: String, photo: String?, promo: Boolean, now: Long,
    onRestore: () -> Unit, onDeleteForever: () -> Unit, onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val daysLeft = (BIN_DAYS - (now - e.deletedAt) / DAY).coerceAtLeast(1)
    val fmt = remember { java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.ENGLISH) }
    // Open fully (no half-open state) and scroll if the text is long, so the buttons are always reachable.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = scheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (promo) Box(Modifier.size(52.dp).background(scheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Campaign, null, tint = scheme.onSecondaryContainer)
                } else Avatar(title, size = 52, photo = photo)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            promo -> "${e.messages.size} promotional messages"
                            e.first.wholeChat -> "Whole chat · ${e.messages.size} message${if (e.messages.size == 1) "" else "s"}"
                            else -> fmt.format(java.util.Date(e.first.date))
                        },
                        fontSize = 13.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(shape = CircleShape, color = if (daysLeft <= 3) scheme.errorContainer else scheme.secondaryContainer) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.HourglassBottom, null, Modifier.size(14.dp),
                            tint = if (daysLeft <= 3) scheme.onErrorContainer else scheme.onSecondaryContainer)
                        Spacer(Modifier.width(4.dp))
                        Text("$daysLeft day${if (daysLeft == 1L) "" else "s"}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (daysLeft <= 3) scheme.onErrorContainer else scheme.onSecondaryContainer)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            // Message preview: the last few messages as bubbles.
            Surface(border = app.sift.sms.ui.theme.wireStroke(), shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val preview = e.messages.sortedBy { it.date }.takeLast(3)
                    if (e.messages.size > 3) Text("+ ${e.messages.size - 3} earlier", fontSize = 12.sp, color = scheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally))
                    preview.forEach { m ->
                        val incoming = m.type == android.provider.Telephony.Sms.MESSAGE_TYPE_INBOX || m.type == 0
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (incoming) Alignment.CenterStart else Alignment.CenterEnd) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (incoming) scheme.surfaceContainerHighest else scheme.primary,
                                modifier = Modifier.widthIn(max = 290.dp),
                            ) {
                                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(m.body, maxLines = 5, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                                        color = if (incoming) scheme.onSurface else scheme.onPrimary)
                                    Text(fmt.format(java.util.Date(m.date)), fontSize = 11.sp,
                                        color = (if (incoming) scheme.onSurfaceVariant else scheme.onPrimary).copy(alpha = 0.75f),
                                        modifier = Modifier.align(Alignment.End))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, null, Modifier.size(15.dp), tint = scheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text("Restores to the chat with its original time.", fontSize = 12.sp, color = scheme.onSurfaceVariant, maxLines = 2)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onDeleteForever, modifier = Modifier.weight(1f).height(52.dp),
                    border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.error),
                ) {
                    Icon(Icons.Outlined.DeleteForever, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Delete")
                }
                Button(onClick = onRestore, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Outlined.RestoreFromTrash, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Restore")
                }
            }
        }
    }
}
