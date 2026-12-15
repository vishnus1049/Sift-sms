@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.sift.sms.ui.conversation

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.telephony.SmsMessage
import android.widget.Toast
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
    var draft by rememberSaveable { mutableStateOf(initialDraft.orEmpty()) }
    var simIndex by rememberSaveable { mutableIntStateOf(vm.defaultSimIndex) }
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val canReply = address.isNotBlank() && vm.sender.type == MessageClassifier.SenderType.PERSONAL
    val subId = vm.sims.getOrNull(simIndex)?.subId
    val reversed = messages.asReversed()

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(title.ifBlank { "#" }, size = 40, photo = photo)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (title != address && address.isNotBlank()) Text(address, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            DropdownMenuItem(text = { Text("Block sender") }, onClick = {
                                menu = false; vm.block(); Toast.makeText(ctx, "Blocked", Toast.LENGTH_SHORT).show(); onBack()
                            })
                            DropdownMenuItem(text = { Text("Delete conversation") }, onClick = {
                                menu = false; vm.deleteThread(); onBack()
                            })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (canReply) {
                Composer(
                    draft = draft, onDraft = { draft = it },
                    quickReplies = if (prefs.quickReplies && draft.isEmpty()) prefs.quickReplyList else emptyList(),
                    simLabel = if (vm.sims.size > 1) vm.sims[simIndex].label else null,
                    onSwitchSim = { simIndex = (simIndex + 1) % vm.sims.size.coerceAtLeast(1) },
                    onSend = { vm.send(draft, subId); draft = "" },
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
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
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
                Column {
                    if (older == null || dayOf(older.date) != day) DaySeparator(m.date)
                    Bubble(m, joinOlder, joinNewer, isStarred = m.id in starred, vm = vm, onRetry = { vm.retry(m, subId) })
                }
            }
        }
        }
    }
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
    draft: String, onDraft: (String) -> Unit, quickReplies: List<String>,
    simLabel: String?, onSwitchSim: () -> Unit, onSend: () -> Unit,
) {
    Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (quickReplies.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickReplies.forEach { r ->
                    SuggestionChip(onClick = { onDraft(r) }, label = { Text(r) }, shape = CircleShape)
                }
            }
        }
        if (draft.length > 60) {
            val len = SmsMessage.calculateLength(draft, false)
            Text(
                "${len[2]} characters left · ${len[0]} SMS",
                Modifier.padding(start = 18.dp, bottom = 4.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (simLabel != null) {
                        AssistChip(
                            onClick = onSwitchSim,
                            label = { Text(simLabel.replace("SIM ", "SIM").replace(" · ", " · "), fontSize = 12.sp, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.SimCard, null, Modifier.size(16.dp)) },
                            shape = CircleShape,
                            modifier = Modifier.padding(start = 8.dp),
                            border = null,
                            colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        )
                    }
                    TextField(
                        value = draft, onValueChange = onDraft, modifier = Modifier.weight(1f),
                        placeholder = { Text("Text message") }, maxLines = 6,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledIconButton(onClick = onSend, enabled = draft.isNotBlank(), modifier = Modifier.size(56.dp)) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send")
            }
        }
    }
}

@Composable
private fun Bubble(m: Message, joinOlder: Boolean, joinNewer: Boolean, isStarred: Boolean, vm: ThreadViewModel, onRetry: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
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
        Modifier.fillMaxWidth().padding(top = if (joinOlder) 2.dp else 8.dp),
        horizontalAlignment = if (m.incoming) Alignment.Start else Alignment.End,
    ) {
        Box {
            Surface(shape = shape, color = bg, modifier = Modifier.widthIn(max = 310.dp)) {
                Column(
                    Modifier
                        .combinedClickable(onClick = { if (m.status == MsgStatus.FAILED) onRetry() }, onLongClick = { menu = true })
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
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(16.dp)) {
                DropdownMenuItem(text = { Text("Copy text") }, onClick = { menu = false; Notifier.copyToClipboard(ctx, "Message", m.body) })
                DropdownMenuItem(text = { Text(if (isStarred) "Unstar" else "Star") }, onClick = { menu = false; vm.toggleStar(m) })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; vm.delete(m) })
            }
        }
        m.result.otp?.let { otp ->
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
        if (m.isMms || MessageClassifier.parseSender(m.address).type != MessageClassifier.SenderType.BUSINESS) return@remember null
        when (m.result.category) {
            Category.BILL -> Extractors.bill(m.body)?.let { b ->
                val due = b.due?.let { "Due ${Extractors.pretty(it)} · ${Reminders.whenText(it.toEpochDay())}" }
                Triple("BILL", b.amount?.let { "₹$it" } ?: "Bill", listOfNotNull(due, b.minDue?.let { "Min ₹$it" }).joinToString("\n"))
            }
            Category.OTP, Category.PROMOTION, Category.PERSONAL -> null
            else -> Extractors.travel(m.body)?.let { t ->
                val head = listOfNotNull(t.number, t.route).joinToString(" · ").ifEmpty { t.kind.name.lowercase().replaceFirstChar { it.uppercase() } }
                val sub = listOfNotNull(
                    t.date?.let { Extractors.pretty(it) + (t.time?.let { tm -> " · $tm" } ?: "") },
                    t.seat?.let { "Seat $it" }, t.pnr?.let { "PNR $it" },
                ).joinToString("\n")
                Triple(t.kind.name, head, sub)
            }
        }
    } ?: return
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.padding(bottom = 8.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(reminderIcon(card.first), null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(card.second, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                if (card.third.isNotBlank()) Text(card.third, fontSize = 13.sp, color = MaterialTheme.colorScheme.onTertiaryContainer)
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
