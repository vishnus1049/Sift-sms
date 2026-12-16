package app.sift.sms.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small per-chat state kept on the phone: unsent drafts and muted chats. */
object ChatState {
    private lateinit var sp: SharedPreferences
    private val _drafts = MutableStateFlow<Map<Long, String>>(emptyMap())
    val drafts: StateFlow<Map<Long, String>> = _drafts.asStateFlow()
    private val _muted = MutableStateFlow<Set<Long>>(emptySet())
    val muted: StateFlow<Set<Long>> = _muted.asStateFlow()

    fun init(context: Context) {
        sp = context.getSharedPreferences("sift_chat", Context.MODE_PRIVATE)
        _drafts.value = sp.all.entries.filter { it.key.startsWith("draft_") }
            .mapNotNull { e -> e.key.removePrefix("draft_").toLongOrNull()?.let { it to (e.value as? String).orEmpty() } }
            .filter { it.second.isNotBlank() }.toMap()
        _muted.value = sp.getStringSet("muted", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun draft(threadId: Long): String = _drafts.value[threadId].orEmpty()

    fun setDraft(threadId: Long, text: String) {
        if (threadId <= 0 || !::sp.isInitialized) return
        if (text.isBlank()) {
            if (threadId !in _drafts.value) return
            sp.edit().remove("draft_$threadId").apply()
            _drafts.value = _drafts.value - threadId
        } else {
            if (_drafts.value[threadId] == text) return
            sp.edit().putString("draft_$threadId", text).apply()
            _drafts.value = _drafts.value + (threadId to text)
        }
    }

    fun isMuted(threadId: Long) = threadId in _muted.value

    fun setMuted(threadId: Long, muted: Boolean) {
        val n = if (muted) _muted.value + threadId else _muted.value - threadId
        _muted.value = n
        sp.edit().putStringSet("muted", n.map { it.toString() }.toSet()).apply()
    }
}

/** "Open this chat at this message": set before navigating, read once by the chat screen. */
object PendingFocus {
    @Volatile private var target: Pair<Long, Long>? = null
    fun set(threadId: Long, messageId: Long) { target = threadId to messageId }
    fun take(threadId: Long): Long? = target?.takeIf { it.first == threadId }?.second?.also { target = null }
}

/** Number picked on the New message screen, for a chat that has no messages yet. */
object NewChatAddress {
    private val map = java.util.concurrent.ConcurrentHashMap<Long, String>()
    fun set(threadId: Long, address: String) { map[threadId] = address }
    fun get(threadId: Long): String? = map[threadId]
}
