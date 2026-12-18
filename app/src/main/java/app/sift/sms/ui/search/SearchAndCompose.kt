@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.sift.sms.ui.search

import app.sift.sms.data.PendingFocus
import app.sift.sms.data.NewChatAddress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.font.FontWeight
import app.sift.sms.data.SearchHit
import app.sift.sms.ui.common.excerpt
import app.sift.sms.ui.common.highlighted
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import app.sift.sms.ui.common.Art
import app.sift.sms.ui.common.EmptyState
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
import app.sift.sms.ui.common.GroupedItem
import app.sift.sms.ui.common.formatTime
import app.sift.sms.ui.common.richText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pill-shaped text field with a back button, used as the top bar of Search and New message. */
@Composable
private fun PillField(
    value: String, onValue: (String) -> Unit, placeholder: String, onBack: () -> Unit,
    focus: FocusRequester, keyboard: KeyboardOptions = KeyboardOptions.Default, trailing: @Composable () -> Unit = {},
) {
    Surface(border = app.sift.sms.ui.theme.wireStroke(), 
        shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth().height(60.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            TextField(
                value, onValue, Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text(placeholder) }, singleLine = true, keyboardOptions = keyboard,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            if (value.isNotEmpty()) IconButton(onClick = { onValue("") }) { Icon(Icons.Default.Close, "Clear") }
            trailing()
        }
    }
}

@Composable
fun SearchScreen(onBack: () -> Unit, openThread: (Long) -> Unit) {
    val repo = LocalContext.current.sift.repo
    var q by rememberSaveable { mutableStateOf("") }
    // Results are kept across opening a chat and coming back, so the list (and its scroll position) is there
    // straight away instead of being searched again from the top.
    var results by remember { mutableStateOf(SearchCache.hits(q)) }
    val focus = remember { FocusRequester() }
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focusedOnce) { focus.requestFocus(); focusedOnce = true } } // keyboard only on first open
    LaunchedEffect(q) {
        // Coming back: show the cached results at once, then refresh quietly (new messages appear, scroll stays).
        if (SearchCache.query == q.trim() && SearchCache.results != null) results = SearchCache.results!! else delay(250)
        results = repo.search(q.trim())
        SearchCache.put(q.trim(), results)
    }
    val term = q.trim()
    val listState = rememberLazyListState()

    Scaffold(topBar = { PillField(q, { q = it }, "Search messages, names, numbers", onBack, focus) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)) {
            if (term.isNotEmpty() && results.isEmpty()) item {
                EmptyState(Art.SEARCH, "No matches", "Try a different name, number or word.")
            }
            if (results.isNotEmpty()) item {
                Text(
                    "${results.size}${if (results.size == 300) "+" else ""} messages",
                    Modifier.padding(start = 24.dp, top = 4.dp, bottom = 4.dp),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(results, key = { it.message.id }) { hit ->
                val m = hit.message
                Row(
                    Modifier.fillMaxWidth().clickable { PendingFocus.set(m.threadId, m.id); openThread(m.threadId) }.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(hit.title, size = 48, photo = hit.photo)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                highlighted(hit.title, term), Modifier.weight(1f), fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(formatTime(m.date), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            highlighted((if (m.incoming) "" else "You: ") + excerpt(m.body, term), term),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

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
        NewChatAddress.set(id, number)
        openThread(id)
    }

    val looksLikeNumber = to.count { it.isDigit() } >= 3 && to.all { it.isDigit() || it in "+ -()" }

    Scaffold(topBar = {
        PillField(
            to, { to = it }, "To: name or number", onBack, focus,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Text),
        ) {
            if (looksLikeNumber) FilledIconButton(onClick = { go(to.trim()) }, modifier = Modifier.padding(end = 6.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Start chat")
            }
        }
    }) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)) {
            itemsIndexed(hits, key = { _, h -> h.number }) { i, h ->
                GroupedItem(i, hits.size, onClick = { go(h.number) }) {
                    Avatar(h.name, size = 44, photo = h.photo)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(h.name, style = MaterialTheme.typography.titleMedium)
                        Text(h.number, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Last search, so coming back from a chat shows the same results at once. In memory only. */
private object SearchCache {
    var query: String? = null; private set
    var results: List<SearchHit>? = null; private set
    fun put(q: String, r: List<SearchHit>) { query = q; results = r }
    fun hits(q: String): List<SearchHit> = if (q.trim() == query) results.orEmpty() else emptyList()
}
