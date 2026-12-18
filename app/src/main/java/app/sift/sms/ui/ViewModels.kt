package app.sift.sms.ui

import kotlinx.coroutines.flow.flowOn
import app.sift.sms.data.NewChatAddress
import app.sift.sms.data.InboxCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import android.app.Application
import app.sift.sms.data.ChatState
import app.sift.sms.data.Reminder
import app.sift.sms.data.ScheduledSms
import app.sift.sms.work.Scheduler
import app.sift.sms.widget.OtpWidget
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.data.BlockedKeyword
import app.sift.sms.data.BlockedSender
import app.sift.sms.data.Conversation
import app.sift.sms.data.Message
import app.sift.sms.data.MoneySummary
import app.sift.sms.data.OtpItem
import app.sift.sms.data.Prefs
import app.sift.sms.data.SimInfo
import app.sift.sms.data.StarredMessage
import app.sift.sms.data.ThreadOverride
import app.sift.sms.data.normalizeAddress
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import app.sift.sms.SmsRole
import app.sift.sms.work.OtpCleanupWorker
import app.sift.sms.work.Reminders
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Re-runs [onChange] whenever the SMS/MMS provider changes. */
private class ProviderWatcher(private val app: Application, callback: () -> Unit) {
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        // Paused (not the default SMS app): don't re-read messages when another app changes them.
        override fun onChange(selfChange: Boolean) { if (SmsRole.isDefault(app)) callback() }
    }

    init {
        app.contentResolver.registerContentObserver(Uri.parse("content://mms-sms/"), true, observer)
        app.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer)
    }

    fun close() = app.contentResolver.unregisterContentObserver(observer)
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val s = app.sift
    private val repo = s.repo
    private val dao = s.db.meta()
    /** Scheduled messages per chat, soonest first, for the "Scheduled:" line in the chat list. */
    val scheduledByThread = dao.scheduledAll()
        .map { all -> all.groupBy { it.threadId }.mapValues { (_, l) -> l.sortedBy { it.sendAt } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    /** Inbox list plus drafts: chats with a draft move up to the draft's time; draft-only new chats are added. */
    val conversations: StateFlow<List<Conversation>> =
        kotlinx.coroutines.flow.combine(_conversations, ChatState.draftMeta) { list, meta -> withDrafts(list, meta) }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun withDrafts(list: List<Conversation>, meta: Map<Long, app.sift.sms.data.DraftMeta>): List<Conversation> {
        if (meta.isEmpty()) return list
        val known = HashSet<Long>(list.size)
        val merged = list.map { c ->
            known += c.threadId
            val m = meta[c.threadId]
            if (m != null && m.time > c.date) c.copy(date = m.time) else c
        }
        val extra = meta.filter { (id, m) -> id !in known && m.address.isNotBlank() }.map { (id, m) ->
            val sender = MessageClassifier.parseSender(m.address)
            Conversation(
                threadId = id, address = m.address, name = repo.contactName(m.address), snippet = "",
                date = m.time, unread = 0, tab = MessageClassifier.Tab.PERSONAL, sender = sender,
                result = MessageClassifier.classify(sender, ""), blocked = false, pinned = false, archived = false,
                scam = null, photo = repo.contactPhoto(m.address),
            )
        }
        return merged + extra
    }
    private val _otps = MutableStateFlow<List<OtpItem>>(emptyList())
    val otps: StateFlow<List<OtpItem>> = _otps.asStateFlow()
    private val _summary = MutableStateFlow<MoneySummary?>(null)
    val summary: StateFlow<MoneySummary?> = _summary.asStateFlow()
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val prefs: StateFlow<Prefs> = s.settings.state
    val blockedSenders = dao.blockedSenders().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val blockedKeywords = dao.blockedKeywords().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val starred = dao.starred().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val today get() = java.time.LocalDate.now().toEpochDay()
    val upcoming = dao.upcoming(today).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pastReminders = dao.recentPast(today, today - 365).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var job: Job? = null
    private val watcher = ProviderWatcher(app) { refresh() }

    private var backfillJob: Job? = null

    private val inboxCache = InboxCache(app)
    @Volatile private var freshLoaded = false

    init {
        // Show the last inbox straight away; the real refresh replaces it a moment later.
        viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { inboxCache.load(s.settings.current.scamGuard) }
            if (cached != null && !freshLoaded && cached.first.isNotEmpty()) {
                _conversations.value = cached.first
                _otps.value = cached.second
                _loading.value = false
            }
        }
        refresh()
    }

    /** Scans recent SMS for bills/trips at most twice a day. */
    fun backfillReminders(force: Boolean = false) {
        if (backfillJob?.isActive == true) return
        backfillJob = viewModelScope.launch { runBackfill(force) }
    }

    private suspend fun runBackfill(force: Boolean) {
        val sp = getApplication<Application>().getSharedPreferences("sift_state", Application.MODE_PRIVATE)
        // One-off after the rule update: drop JioTune-style "recharge" reminders and fix wrong dates.
        // v4 (1.10.1): also removes duplicate bill reminders (same bill from two sender IDs).
        if (sp.getInt("reminderRules", 0) < 4) {
            runCatching { Reminders.revalidate(getApplication()) }
            sp.edit().putInt("reminderRules", 4).putLong("lastBackfill", 0).apply() // re-scan for autopay notices
        }
        val last = sp.getLong("lastBackfill", 0)
        if (!force && System.currentTimeMillis() - last < 12 * 3_600_000L) return
        if (!Reminders.backfill(getApplication())) return
        sp.edit().putLong("lastBackfill", System.currentTimeMillis()).apply()
    }

    // ---- finance

    private val _finance = MutableStateFlow<app.sift.sms.data.FinanceOverview?>(null)
    val finance: StateFlow<app.sift.sms.data.FinanceOverview?> = _finance.asStateFlow()
    private var financeJob: Job? = null
    /** Unlocked with fingerprint / screen lock for this app session. */
    val financeUnlocked = MutableStateFlow(false)

    fun loadFinance() {
        if (financeJob?.isActive == true) return
        financeJob = viewModelScope.launch { _finance.value = runCatching { repo.finance() }.getOrNull() }
    }

    fun setStatementPaid(smsId: Long, paid: Boolean) = viewModelScope.launch {
        val sp = getApplication<Application>().getSharedPreferences("sift_state", Application.MODE_PRIVATE)
        val set = sp.getStringSet("paidStatements", emptySet()).orEmpty().toMutableSet()
        if (paid) set += smsId.toString() else set -= smsId.toString()
        sp.edit().putStringSet("paidStatements", set).apply()
        dao.reminder(smsId)?.let { setReminderDone(smsId, paid) }
        financeJob?.cancel(); financeJob = null
        loadFinance()
    }

    fun clearThreadRule(threadId: Long) = viewModelScope.launch {
        val cur = dao.override(threadId) ?: return@launch
        dao.setOverride(cur.copy(tab = null)); refresh()
    }

    suspend fun threadRules(): List<Pair<Conversation, MessageClassifier.Tab>> {
        val overrides = dao.overrides().filter { it.tab != null }.associateBy { it.threadId }
        return conversations.value.mapNotNull { c ->
            val t = overrides[c.threadId]?.tab?.let { runCatching { MessageClassifier.Tab.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
            c to t
        }
    }

    // ---- backup & restore

    data class BackupState(val running: Boolean = false, val label: String = "", val done: Int = 0, val total: Int = 0, val result: String? = null)
    private val _backup = MutableStateFlow(BackupState())
    val backup: StateFlow<BackupState> = _backup.asStateFlow()

    fun exportBackup(target: Uri, password: CharArray? = null) = runBackup(if (password != null) "Backing up (encrypted)" else "Backing up") { b ->
        val r = b.export(target, password) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
        password?.fill(' ')
        "Backed up ${r.sms} SMS and ${r.mms} MMS" + if (password != null) " · password-protected" else ""
    }

    /** Asks the screen for a password when the chosen file is an encrypted backup. */
    fun checkEncrypted(source: Uri, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        onResult(runCatching { app.sift.sms.data.Backup(getApplication()).isEncrypted(source) }.getOrDefault(false))
    }

    fun importBackup(source: Uri, password: CharArray? = null) = runBackup("Restoring") { b ->
        val r = try {
            b.import(source, password) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
        } catch (e: app.sift.sms.data.Backup.WrongPassword) {
            return@runBackup "Wrong password. Nothing was restored."
        } finally { password?.fill(' ') }
        refresh()
        "Restored ${r.sms} SMS and ${r.mms} MMS" + if (r.skipped > 0) " · ${r.skipped} already here, skipped" else ""
    }

    fun exportAllMessagesCsv(target: Uri) = runBackup("Exporting") { b ->
        val n = b.exportCsv(target, { repo.contactName(it) }) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
        "Exported $n messages to CSV"
    }

    private fun runBackup(label: String, block: suspend (app.sift.sms.data.Backup) -> String) {
        if (_backup.value.running) return
        viewModelScope.launch {
            _backup.value = BackupState(running = true, label = label)
            val msg = runCatching { block(app.sift.sms.data.Backup(getApplication())) }
                .getOrElse { "Failed: ${it.message ?: it.javaClass.simpleName}" }
            _backup.value = BackupState(result = msg)
        }
    }

    fun setReminderDone(smsId: Long, done: Boolean) = viewModelScope.launch {
        dao.setDone(smsId, done)
        if (done) Reminders.cancel(getApplication(), smsId)
        else dao.reminder(smsId)?.let { Reminders.schedule(getApplication(), it) }
    }

    /** A reminder you add yourself. Uses a negative id so it never clashes with an SMS id. */
    fun addReminder(title: String, note: String?, day: java.time.LocalDate, time: java.time.LocalTime?) = viewModelScope.launch {
        val r = Reminder(
            smsId = -System.currentTimeMillis(), threadId = 0, address = "", kind = "CUSTOM", title = title.trim(),
            amount = null, minDue = null, dueEpochDay = day.toEpochDay(), pnr = null, number = null,
            time = time?.let { String.format(java.util.Locale.ENGLISH, "%02d:%02d", it.hour, it.minute) },
            route = note?.trim()?.ifEmpty { null }, seat = null, receivedAt = System.currentTimeMillis(), done = false,
        )
        dao.insertReminder(r)
        Reminders.schedule(getApplication(), r)
    }

    fun deleteReminder(smsId: Long) = viewModelScope.launch {
        Reminders.cancel(getApplication(), smsId); dao.deleteReminder(smsId)
    }

    fun refresh() {
        if (!SmsRole.isDefault(getApplication())) return // Play policy: no SMS reads while another app is default
        backfillReminders()
        job?.cancel()
        job = viewModelScope.launch {
            delay(120) // coalesce bursts of provider notifications
            // Chats, OTPs and the month summary load side by side; each shows as soon as it's ready.
            coroutineScope {
                val otps = async { repo.recentOtps() }
                launch { _summary.value = repo.monthSummary() }
                val list = repo.conversations()
                freshLoaded = true
                _conversations.value = list
                _loading.value = false
                _otps.value = otps.await()
            }
            val list = _conversations.value
            val otps = _otps.value
            withContext(Dispatchers.IO) { inboxCache.save(list, otps) }
        }
    }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Pull-to-refresh: reload from the SMS store; the spinner stays until the new list is in (at least ~0.5 s). */
    fun pullRefresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        val started = System.currentTimeMillis()
        refresh()
        viewModelScope.launch {
            try {
                while (true) { val j = job; j?.join(); if (job === j) break } // a newer refresh may replace this one
                delay((500 - (System.currentTimeMillis() - started)).coerceAtLeast(0))
            } finally { _refreshing.value = false }
        }
    }

    fun markRead(threadId: Long) = viewModelScope.launch { repo.markRead(threadId); Notifier.cancel(getApplication(), threadId) }

    fun markUnread(threadIds: Collection<Long>) = viewModelScope.launch { repo.markUnread(threadIds); refresh() }

    fun markAllRead(threadIds: List<Long>) = viewModelScope.launch {
        clearUnread(threadIds.toSet())
        repo.markAllRead(threadIds); refresh()
    }

    /**
     * "Mark all as read" for a tab. Uses a fresh chat list, not the one on screen: the screen may still show the
     * cached list from launch, which can miss chats that got new messages since, so those stayed unread.
     */
    fun markTabRead(tab: MessageClassifier.Tab, hideBlocked: Boolean) = viewModelScope.launch {
        val shown = _conversations.value.filter { it.tab == tab && it.unread > 0 }.map { it.threadId }.toSet()
        clearUnread(shown)
        val fresh = repo.conversations()
        val ids = fresh.filter { it.tab == tab && it.unread > 0 && !it.archived && !(hideBlocked && it.isSpam) }.map { it.threadId }
        repo.markAllRead(ids + shown)
        // Show the list we just loaded, marked read, instead of loading it a second time.
        val done = (ids + shown).toSet()
        _conversations.value = fresh.map { if (it.threadId in done) it.copy(unread = 0) else it }
    }

    /** Shows the chats as read straight away, before the provider update and reload finish. */
    private fun clearUnread(ids: Set<Long>) {
        if (ids.isEmpty()) return
        _conversations.value = _conversations.value.map { if (it.threadId in ids && it.unread > 0) it.copy(unread = 0) else it }
    }

    fun delete(threadId: Long) = viewModelScope.launch { repo.deleteThread(threadId); refresh() }

    fun block(c: Conversation) = viewModelScope.launch {
        repo.blockSender(c.address, s.settings.current.phoneBlock)
        repo.markRead(c.threadId)
        refresh()
    }

    fun unblock(address: String) = viewModelScope.launch {
        repo.unblockSender(address); refresh()
    }

    /** Spam screen "Not spam": unblocks if blocked, and stops scam flags for this sender. */
    fun notSpam(c: Conversation) = viewModelScope.launch {
        if (c.blocked) repo.unblockSender(c.address)
        repo.markNotSpam(c.address); refresh()
    }

    fun moveTo(threadId: Long, tab: MessageClassifier.Tab) = viewModelScope.launch {
        val cur = dao.override(threadId) ?: ThreadOverride(threadId)
        dao.setOverride(cur.copy(tab = tab.name)); refresh()
    }

    fun setArchived(threadIds: Collection<Long>, archived: Boolean) = viewModelScope.launch {
        threadIds.forEach { id ->
            val cur = dao.override(id) ?: ThreadOverride(id)
            dao.setOverride(cur.copy(archived = archived))
            if (archived) { repo.markRead(id); Notifier.cancel(getApplication(), id) }
        }
        refresh()
    }

    /** Writes all Finance transactions as a CSV file (opens in Excel / Google Sheets). */
    fun exportCsv(target: Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val txns = _finance.value?.txns ?: repo.finance().txns
        val ok = runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                fun q(v: String?) = "\"" + v.orEmpty().replace("\"", "\"\"") + "\""
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ENGLISH)
                ctx.contentResolver.openOutputStream(target, "wt")!!.bufferedWriter().use { w ->
                    w.write("\uFEFFDate,Bank,Account,Type,Amount,Payee,Category,Mode\n")
                    txns.sortedBy { it.date }.forEach { t ->
                        w.write(listOf(
                            fmt.format(java.util.Date(t.date)), q(t.bank), q(t.tail?.let { (if (t.isCard) "Card " else "A/c ") + "XX$it" }),
                            if (t.debit) "Debit" else "Credit", String.format(java.util.Locale.ENGLISH, "%.2f", t.amount),
                            q(t.merchant), q(t.category), q(t.mode),
                        ).joinToString(",") + "\n")
                    }
                }
            }
        }.isSuccess
        android.widget.Toast.makeText(ctx, if (ok) "Exported ${txns.size} transactions" else "Export failed", android.widget.Toast.LENGTH_SHORT).show()
    }

    // ---- bin

    val bin = repo.bin()

    fun restoreBin(batches: Collection<String>) = viewModelScope.launch {
        val n = repo.restoreFromBin(batches)
        refresh()
        android.widget.Toast.makeText(getApplication(), "Restored $n message${if (n == 1) "" else "s"}", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun deleteBinForever(batches: Collection<String>) = viewModelScope.launch { repo.deleteFromBin(batches.toList()) }
    fun emptyBin() = viewModelScope.launch { repo.emptyBin() }
    fun purgeBin() = viewModelScope.launch { repo.purgeBin() }

    /** Deletes individual OTP messages (not whole conversations). */
    fun deleteOtps(messageIds: Collection<Long>) = viewModelScope.launch {
        messageIds.forEach { repo.deleteMessage(it) }
        _otps.value = _otps.value.filter { it.messageId !in messageIds }
        refresh()
        OtpWidget.refresh(getApplication())
    }

    fun deleteMany(threadIds: Collection<Long>) = viewModelScope.launch { threadIds.forEach { repo.deleteThread(it) }; refresh() }

    fun blockMany(convs: Collection<Conversation>) = viewModelScope.launch {
        convs.forEach { repo.blockSender(it.address, s.settings.current.phoneBlock); repo.markRead(it.threadId) }
        refresh()
    }

    fun pinMany(threadIds: Collection<Long>, pinned: Boolean) = viewModelScope.launch {
        threadIds.forEach { id -> val cur = dao.override(id) ?: ThreadOverride(id); dao.setOverride(cur.copy(pinned = pinned)) }
        refresh()
    }

    fun moveMany(threadIds: Collection<Long>, tab: MessageClassifier.Tab) = viewModelScope.launch {
        threadIds.forEach { id -> val cur = dao.override(id) ?: ThreadOverride(id); dao.setOverride(cur.copy(tab = tab.name)) }
        refresh()
    }

    fun togglePin(threadId: Long) = viewModelScope.launch {
        val cur = dao.override(threadId) ?: ThreadOverride(threadId)
        dao.setOverride(cur.copy(pinned = !cur.pinned)); refresh()
    }

    fun addKeyword(k: String) = viewModelScope.launch {
        if (k.isNotBlank()) dao.addKeyword(BlockedKeyword(k.trim().lowercase())); refresh()
    }

    fun removeKeyword(k: String) = viewModelScope.launch { dao.removeKeyword(k); refresh() }

    fun unstar(id: Long) = viewModelScope.launch { dao.unstar(id) }

    fun updatePrefs(block: (Prefs) -> Prefs) {
        val before = s.settings.current
        s.settings.update(block)
        if (before.otpAutoDelete != s.settings.current.otpAutoDelete) {
            OtpCleanupWorker.schedule(getApplication(), s.settings.current.otpAutoDelete)
        }
        if (s.settings.current.otpAutoDelete) {
            viewModelScope.launch { repo.deleteOldOtps(s.settings.current.otpRetentionHours) }
        }
    }

    override fun onCleared() { watcher.close() }
}

class ThreadViewModel(app: Application, val threadId: Long) : AndroidViewModel(app) {
    private val s = app.sift
    private val repo = s.repo
    private val dao = s.db.meta()

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()
    private val _address = MutableStateFlow("")
    val address: StateFlow<String> = _address.asStateFlow()
    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()
    private val _photo = MutableStateFlow<String?>(null)
    val photo: StateFlow<String?> = _photo.asStateFlow()

    /** "Airtel" for the SIM a message came in on or went out from. */
    fun simName(subId: Int): String? = if (subId < 0) null else sims.firstOrNull { it.subId == subId }?.carrier
    val sims: List<SimInfo> = repo.sims()
    val prefs = s.settings.state

    /** Index into [sims] to preselect: the SIM chosen in Settings, else the phone's default SMS SIM. */
    val defaultSimIndex: Int = run {
        val wanted = s.settings.current.defaultSubId.takeIf { it >= 0 }
            ?: runCatching { android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId() }.getOrDefault(-1)
        sims.indexOfFirst { it.subId == wanted }.coerceAtLeast(0)
    }
    val starredIds = dao.starredIds().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var job: Job? = null
    private val watcher = ProviderWatcher(app) { load() }

    val sender get() = MessageClassifier.parseSender(_address.value)

    init {
        viewModelScope.launch {
            val a = repo.addressOf(threadId) ?: NewChatAddress.get(threadId) ?: ChatState.draftAddress(threadId).orEmpty()
            _address.value = a
            val sender = MessageClassifier.parseSender(a)
            _title.value = repo.customSenderName(a)?.takeIf { sender.type == MessageClassifier.SenderType.BUSINESS }
                ?: sender.header ?: repo.contactName(a) ?: a
            _photo.value = repo.contactPhoto(a)
        }
        load()
    }

    /** Set by "Mark as unread" so a reload while leaving the chat doesn't mark it read again. */
    @Volatile private var keepUnread = false

    fun markUnread() {
        keepUnread = true; job?.cancel()
        // Not viewModelScope: the chat closes right after, which would cancel the update.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
            .launch { repo.markUnread(listOf(threadId)) }
    }

    private fun load() {
        if (!SmsRole.isDefault(getApplication())) return
        job?.cancel()
        job = viewModelScope.launch {
            delay(80)
            _messages.value = repo.messages(threadId)
            if (!keepUnread) {
                repo.markRead(threadId)
                Notifier.cancel(getApplication(), threadId)
            }
        }
    }

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    /** Saves the chat (or [ids] only, or messages between [fromMs] and [toMs]) as a PDF at [uri]. */
    fun exportPdf(uri: Uri, title: String, fromMs: Long?, toMs: Long?, ids: Set<Long>?, done: (Result<Int>) -> Unit) {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val all = repo.messages(threadId)
                    val picked = all.filter { m ->
                        (ids == null || m.id in ids) && (fromMs == null || m.date >= fromMs) && (toMs == null || m.date < toMs)
                    }
                    app.sift.sms.export.ChatPdf.write(getApplication(), uri, title, _address.value, picked)
                }
            }
            _exporting.value = false
            done(r)
        }
    }

    fun send(text: String, subId: Int?) = viewModelScope.launch {
        val to = _address.value
        if (to.isNotBlank() && text.isNotBlank()) repo.send(to, text.trim(), subId)
    }

    fun retry(m: Message, subId: Int?) = viewModelScope.launch {
        repo.deleteMessage(m.id, toBin = false) // the failed copy is replaced by the resend
        repo.send(_address.value, m.body, subId)
    }

    fun delete(m: Message) = viewModelScope.launch { repo.deleteMessage(m.id); load() }

    fun deleteThread() = viewModelScope.launch { repo.deleteThread(threadId) }

    /** Deletes the selected messages to the Bin; [onDone] gets the batch id for Undo. */
    fun deleteMany(ids: Collection<Long>, onDone: (String?) -> Unit) = viewModelScope.launch {
        val batch = repo.deleteMessages(ids); load(); onDone(batch)
    }

    fun undoDelete(batch: String) = viewModelScope.launch { repo.restoreFromBin(listOf(batch)); load() }

    /** Stars all of [msgs], or unstars them all if every one is already starred. */
    fun starMany(msgs: List<Message>, star: Boolean) = viewModelScope.launch {
        msgs.forEach { m ->
            if (!star) dao.unstar(m.id)
            else if (m.id !in starredIds.value) dao.star(StarredMessage(m.id, threadId, _address.value, m.body, m.date))
        }
    }

    fun toggleStar(m: Message) = viewModelScope.launch {
        if (m.id in starredIds.value) dao.unstar(m.id)
        else dao.star(StarredMessage(m.id, threadId, _address.value, m.body, m.date))
    }

    fun block() = viewModelScope.launch { repo.blockSender(_address.value, s.settings.current.phoneBlock) }

    val muted = ChatState.muted
    fun setMuted(on: Boolean) = ChatState.setMuted(threadId, on)

    /** Your own name for a business sender (empty = back to the default). Stored on the phone only. */
    fun renameSender(name: String) {
        val a = _address.value
        if (a.isBlank()) return
        repo.setCustomSenderName(a, name)
        _title.value = name.trim().ifEmpty { null } ?: sender.header ?: a
    }
    fun customSenderName(): String? = _address.value.takeIf { it.isNotBlank() }?.let(repo::customSenderName)
    val savedDraft: String get() = ChatState.draft(threadId)
    fun saveDraft(text: String) = ChatState.setDraft(threadId, text, _address.value)

    val scheduled = dao.scheduledFor(threadId).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun schedule(text: String, at: Long, subId: Int?) = viewModelScope.launch {
        val to = _address.value
        if (to.isBlank() || text.isBlank()) return@launch
        Scheduler.add(getApplication(), ScheduledSms(threadId = threadId, address = to, body = text.trim(), subId = subId ?: -1, sendAt = at))
    }
    fun cancelScheduled(id: Long) = viewModelScope.launch { Scheduler.cancel(getApplication(), id) }
    fun sendScheduledNow(id: Long) = viewModelScope.launch { Scheduler.sendNow(getApplication(), id) }

    override fun onCleared() { watcher.close() }
}
