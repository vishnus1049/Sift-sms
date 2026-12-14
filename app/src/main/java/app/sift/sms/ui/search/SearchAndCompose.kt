package app.sift.sms.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sift.sms.data.ContactHit
import app.sift.sms.data.Message
import app.sift.sms.sift
import app.sift.sms.ui.common.Avatar
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.common.richText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(onBack: () -> Unit, openThread: (Long) -> Unit) {
    val repo = LocalContext.current.sift.repo
    var q by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Message>>(emptyList()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(q) { delay(250); results = repo.search(q.trim()) }

    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = {
                TextField(
                    q, { q = it }, Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text("Search messages, senders, amounts") }, singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            },
        )
    }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            items(results, key = { it.id }) { m ->
                Column(Modifier.fillMaxWidth().clickable { openThread(m.threadId) }.padding(16.dp, 12.dp)) {
                    Row {
                        Text(m.address, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text(formatTime(m.date), fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Text(richText(m.body, MaterialTheme.colorScheme.primary, q.trim()), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(onBack: () -> Unit, openThread: (threadId: Long) -> Unit) {
    val repo = LocalContext.current.sift.repo
    val scope = rememberCoroutineScope()
    var to by rememberSaveable { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<ContactHit>>(emptyList()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(to) { delay(150); hits = repo.searchContacts(to.trim()) }

    fun go(number: String) = scope.launch {
        val id = withContext(Dispatchers.IO) { repo.threadIdFor(number) }
        openThread(id)
    }

    val looksLikeNumber = to.count { it.isDigit() } >= 3 && to.all { it.isDigit() || it in "+ -()" }

    Scaffold(topBar = {
        TopAppBar(
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            title = { Text("New message") },
        )
    }) { padding ->
        Column(Modifier.padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    to, { to = it }, Modifier.weight(1f).focusRequester(focus),
                    label = { Text("To: name or number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                )
                IconButton(onClick = { go(to.trim()) }, enabled = looksLikeNumber) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, "Start")
                }
            }
            LazyColumn {
                items(hits, key = { it.number }) { h ->
                    Row(
                        Modifier.fillMaxWidth().clickable { go(h.number) }.padding(16.dp, 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(h.name, size = 40)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(h.name)
                            Text(h.number, fontSize = 13.sp, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
}
