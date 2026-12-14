package app.sift.sms.ui.conversation

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.telephony.SmsMessage
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.data.Message
import app.sift.sms.data.MsgStatus
import app.sift.sms.notify.Notifier
import app.sift.sms.ui.ThreadViewModel
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.common.richText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(vm: ThreadViewModel, initialDraft: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val messages by vm.messages.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val address by vm.address.collectAsStateWithLifecycle()
    val starred by vm.starredIds.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf(initialDraft.orEmpty()) }
    var simIndex by rememberSaveable { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val canReply = address.isNotBlank() && vm.sender.type == MessageClassifier.SenderType.PERSONAL
    val subId = vm.sims.getOrNull(simIndex)?.subId

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                title = {
                    Column {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (title != address) Text(address, fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    }
                },
                actions = {
                    if (canReply) IconButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$address")))
                    }) { Icon(Icons.Default.Call, "Call") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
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
            Surface(tonalElevation = 3.dp) {
                if (canReply) {
                    Composer(
                        draft = draft, onDraft = { draft = it },
                        simLabel = if (vm.sims.size > 1) vm.sims[simIndex].label else null,
                        onSwitchSim = { simIndex = (simIndex + 1) % vm.sims.size.coerceAtLeast(1) },
                        onSend = { vm.send(draft, subId); draft = "" },
                    )
                } else if (address.isNotBlank()) {
                    Text(
                        "This sender can't receive replies",
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        color = MaterialTheme.colorScheme.outline, fontSize = 13.sp,
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(messages.asReversed(), key = { it.id }) { m ->
                Bubble(m, isStarred = m.id in starred, vm = vm, onRetry = { vm.retry(m, subId) })
            }
        }
    }
}

@Composable
private fun Composer(draft: String, onDraft: (String) -> Unit, simLabel: String?, onSwitchSim: () -> Unit, onSend: () -> Unit) {
    Column(Modifier.navigationBarsPadding().imePadding().padding(8.dp)) {
        if (simLabel != null) {
            TextButton(onClick = onSwitchSim) {
                Icon(Icons.Default.SimCard, null, Modifier.size(16.dp)); Text(" $simLabel", fontSize = 12.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft, onValueChange = onDraft, modifier = Modifier.weight(1f),
                placeholder = { Text("Text message") }, maxLines = 5, shape = RoundedCornerShape(24.dp),
                supportingText = if (draft.length > 40) {
                    {
                        val len = SmsMessage.calculateLength(draft, false)
                        Text("${len[2]} left · ${len[0]} SMS")
                    }
                } else null,
            )
            IconButton(onClick = onSend, enabled = draft.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(m: Message, isStarred: Boolean, vm: ThreadViewModel, onRetry: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val bg = if (m.incoming) scheme.surfaceVariant else scheme.primaryContainer
    val fg = if (m.incoming) scheme.onSurfaceVariant else scheme.onPrimaryContainer
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.incoming) Alignment.Start else Alignment.End) {
        Box {
            Column(
                Modifier
                    .widthIn(max = 300.dp)
                    .background(bg, RoundedCornerShape(18.dp))
                    .combinedClickable(onClick = { if (m.status == MsgStatus.FAILED) onRetry() }, onLongClick = { menu = true })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                m.imageUris.forEach { MmsImage(it) }
                if (m.body.isNotEmpty()) Text(richText(m.body, scheme.primary), color = fg)
                if (m.body.isEmpty() && m.imageUris.isEmpty() && m.isMms) Text("Media message", color = fg)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Copy text") }, onClick = {
                    menu = false; Notifier.copyToClipboard(ctx, "Message", m.body)
                })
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
                label = { Text("Copy OTP $otp", fontWeight = FontWeight.Medium) },
                leadingIcon = { Icon(Icons.Default.ContentCopy, null, Modifier.size(16.dp)) },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isStarred) Icon(Icons.Default.Star, null, Modifier.size(12.dp), tint = scheme.primary)
            val status = when (m.status) {
                MsgStatus.SENDING -> " · Sending…"
                MsgStatus.SENT -> if (m.incoming) "" else " · Sent"
                MsgStatus.DELIVERED -> " · Delivered"
                MsgStatus.FAILED -> " · Failed, tap to retry"
                MsgStatus.RECEIVED -> ""
            }
            Text(
                formatTime(m.date, full = true) + status, fontSize = 11.sp,
                color = if (m.status == MsgStatus.FAILED) scheme.error else scheme.outline,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        Spacer(Modifier.size(2.dp))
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
        Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().padding(bottom = 6.dp))
    }
}
