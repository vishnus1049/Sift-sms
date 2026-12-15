package app.sift.sms.ui

import android.app.Application
import app.sift.sms.data.DriveBackup
import com.google.android.gms.auth.api.identity.Identity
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
import app.sift.sms.work.OtpCleanupWorker
import app.sift.sms.work.Reminders
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Re-runs [onChange] whenever the SMS/MMS provider changes. */
private class ProviderWatcher(private val app: Application, callback: () -> Unit) {
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = callback()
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

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()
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
    val pastReminders = dao.recentPast(today, today - 45).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var job: Job? = null
    private val watcher = ProviderWatcher(app) { refresh() }

    private var backfillJob: Job? = null

    init { refresh() }

    /** Scans recent SMS for bills/trips at most twice a day. */
    fun backfillReminders(force: Boolean = false) {
        if (backfillJob?.isActive == true) return
        backfillJob = viewModelScope.launch { runBackfill(force) }
    }

    private suspend fun runBackfill(force: Boolean) {
        val sp = getApplication<Application>().getSharedPreferences("sift_state", Application.MODE_PRIVATE)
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

    fun exportBackup(target: Uri) = runBackup("Backing up") { b ->
        val r = b.export(target) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
        "Backed up ${r.sms} SMS and ${r.mms} MMS"
    }

    fun importBackup(source: Uri) = runBackup("Restoring") { b ->
        val r = b.import(source) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
        refresh()
        "Restored ${r.sms} SMS and ${r.mms} MMS" + if (r.skipped > 0) " · ${r.skipped} already here, skipped" else ""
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

    // ---- Google Drive backup

    val drive = DriveBackup.state
    /** Set when Google needs the user to pick an account / approve; the UI launches it. */
    private val _driveConsent = MutableStateFlow<android.app.PendingIntent?>(null)
    val driveConsent: StateFlow<android.app.PendingIntent?> = _driveConsent.asStateFlow()
    private var pendingDrive: (suspend (String) -> Unit)? = null

    /** Runs [action] with a Drive token, asking the user first if needed. */
    private fun withDrive(action: suspend (String) -> Unit) = viewModelScope.launch {
        val r = runCatching { DriveBackup.authorize(getApplication()) }.getOrElse {
            _backup.value = BackupState(result = "Couldn't reach Google: ${it.message ?: it.javaClass.simpleName}"); return@launch
        }
        val token = r.accessToken
        if (r.hasResolution() || token == null) { pendingDrive = action; _driveConsent.value = r.pendingIntent }
        else action(token)
    }

    fun onDriveConsent(data: android.content.Intent?) {
        _driveConsent.value = null
        val action = pendingDrive.also { pendingDrive = null } ?: return
        val token = runCatching {
            Identity.getAuthorizationClient(getApplication<Application>()).getAuthorizationResultFromIntent(data).accessToken
        }.getOrNull()
        if (token == null) { _backup.value = BackupState(result = "Google Drive access wasn't granted"); return }
        viewModelScope.launch { action(token) }
    }

    fun driveConnect() = withDrive { token -> connectWith(token) }

    private suspend fun connectWith(token: String) {
        val ctx = getApplication<Application>()
        val email = DriveBackup.email(token)
        val last = runCatching { DriveBackup.list(token).firstOrNull() }.getOrNull()
        DriveBackup.update(ctx) {
            it.copy(connected = true, email = email, lastBackup = last?.modified ?: 0, lastSize = last?.size ?: 0, lastError = null)
        }
        DriveBackup.schedule(ctx)
        _backup.value = BackupState(result = if (last != null) "Connected. A backup from this account is available to restore." else "Connected to Google Drive")
    }

    fun driveBackup() = withDrive { token ->
        if (!DriveBackup.load(getApplication()).connected) connectWith(token)
        runBackup("Backing up to Google Drive") { _ ->
            val (r, remote) = DriveBackup.backup(getApplication(), token) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
            DriveBackup.update(getApplication()) { it.copy(lastBackup = remote.modified, lastSize = remote.size, lastError = null) }
            "Backed up ${r.sms} SMS and ${r.mms} MMS to Google Drive"
        }
    }

    fun driveRestore() = withDrive { token ->
        runBackup("Restoring from Google Drive") { _ ->
            val r = DriveBackup.restore(getApplication(), token) { p -> _backup.value = _backup.value.copy(done = p.done, total = p.total) }
            refresh()
            "Restored ${r.sms} SMS and ${r.mms} MMS" + if (r.skipped > 0) " · ${r.skipped} already here, skipped" else ""
        }
    }

    fun driveDisconnect() = viewModelScope.launch {
        DriveBackup.disconnect(getApplication())
        _backup.value = BackupState(result = "Google Drive disconnected")
    }

    fun driveSet(block: (DriveBackup.State) -> DriveBackup.State) {
        DriveBackup.update(getApplication(), block)
        DriveBackup.schedule(getApplication())
    }

    fun setReminderDone(smsId: Long, done: Boolean) = viewModelScope.launch {
        dao.setDone(smsId, done)
        if (done) Reminders.cancel(getApplication(), smsId)
        else dao.reminder(smsId)?.let { Reminders.schedule(getApplication(), it) }
    }

    fun deleteReminder(smsId: Long) = viewModelScope.launch {
        Reminders.cancel(getApplication(), smsId); dao.deleteReminder(smsId)
    }

    fun refresh() {
        backfillReminders()
        job?.cancel()
        job = viewModelScope.launch {
            delay(120) // coalesce bursts of provider notifications
            _conversations.value = repo.conversations()
            _otps.value = repo.recentOtps()
            _loading.value = false
            _summary.value = repo.monthSummary()
        }
    }

    fun markRead(threadId: Long) = viewModelScope.launch { repo.markRead(threadId); Notifier.cancel(getApplication(), threadId) }

    fun markAllRead(threadIds: List<Long>) = viewModelScope.launch { repo.markAllRead(threadIds); refresh() }

    fun delete(threadId: Long) = viewModelScope.launch { repo.deleteThread(threadId); refresh() }

    fun block(c: Conversation) = viewModelScope.launch {
        dao.block(BlockedSender(normalizeAddress(c.address)))
        repo.markRead(c.threadId)
        refresh()
    }

    fun unblock(address: String) = viewModelScope.launch {
        dao.unblock(normalizeAddress(address)); dao.unblock(address); refresh()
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

    fun deleteMany(threadIds: Collection<Long>) = viewModelScope.launch { threadIds.forEach { repo.deleteThread(it) }; refresh() }

    fun blockMany(convs: Collection<Conversation>) = viewModelScope.launch {
        convs.forEach { dao.block(BlockedSender(normalizeAddress(it.address))); repo.markRead(it.threadId) }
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
            val a = repo.addressOf(threadId).orEmpty()
            _address.value = a
            val sender = MessageClassifier.parseSender(a)
            _title.value = sender.header ?: repo.contactName(a) ?: a
            _photo.value = repo.contactPhoto(a)
        }
        load()
    }

    private fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            delay(80)
            _messages.value = repo.messages(threadId)
            repo.markRead(threadId)
            Notifier.cancel(getApplication(), threadId)
        }
    }

    fun send(text: String, subId: Int?) = viewModelScope.launch {
        val to = _address.value
        if (to.isNotBlank() && text.isNotBlank()) repo.send(to, text.trim(), subId)
    }

    fun retry(m: Message, subId: Int?) = viewModelScope.launch {
        repo.deleteMessage(m.id)
        repo.send(_address.value, m.body, subId)
    }

    fun delete(m: Message) = viewModelScope.launch { repo.deleteMessage(m.id); load() }

    fun deleteThread() = viewModelScope.launch { repo.deleteThread(threadId) }

    fun toggleStar(m: Message) = viewModelScope.launch {
        if (m.id in starredIds.value) dao.unstar(m.id)
        else dao.star(StarredMessage(m.id, threadId, _address.value, m.body, m.date))
    }

    fun block() = viewModelScope.launch { dao.block(BlockedSender(normalizeAddress(_address.value))) }

    override fun onCleared() { watcher.close() }
}
