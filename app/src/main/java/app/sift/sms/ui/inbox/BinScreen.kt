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
            item {
                Text(
                    "Deleted messages are kept here for $BIN_DAYS days, then deleted permanently. Tap one to restore it.",
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entries.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.TopCenter) {
                    Text("Bin is empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
        val title = if (promo) "Auto-cleaned promotions" else titles[e.first.address]?.first ?: e.first.address
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text(if (e.first.wholeChat || promo) "$title · ${e.messages.size} messages" else title) },
            text = {
                Text(
                    if (promo) "Promotional SMS older than your clean-up setting. Restore all of them?"
                    else if (e.first.wholeChat) "Restore this whole chat?" else e.first.body,
                    maxLines = 12, overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = { TextButton(onClick = { vm.restoreBin(setOf(e.batch)); opened = null }) { Text("Restore") } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { vm.deleteBinForever(setOf(e.batch)); opened = null }) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { opened = null }) { Text("Close") }
                }
            },
        )
    }

    confirm?.let { kind ->
        val n = if (kind == "empty") entries.size else selected.size
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (kind == "empty") "Empty bin?" else "Delete $n item${if (n == 1) "" else "s"} forever?") },
            text = { Text("These messages will be deleted permanently. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (kind == "empty") vm.emptyBin() else vm.deleteBinForever(selected)
                    selected = emptySet(); confirm = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}
