package app.sift.sms.data

import android.Manifest
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import app.sift.sms.classify.Categories
import app.sift.sms.classify.Extractors
import app.sift.sms.classify.FinanceRules
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.ScamDetector
import app.sift.sms.classify.MessageClassifier.Result
import app.sift.sms.classify.MessageClassifier.SenderInfo
import app.sift.sms.classify.MessageClassifier.Tab
import app.sift.sms.receiver.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class Conversation(
    val threadId: Long,
    val address: String,
    val name: String?,
    val snippet: String,
    val date: Long,
    val unread: Int,
    val tab: Tab,
    val sender: SenderInfo,
    val result: Result,
    val blocked: Boolean,
    val pinned: Boolean,
    val archived: Boolean,
    val scam: ScamDetector.Risk? = null,
    val photo: String? = null,
) {
    val title: String get() = name ?: address
    /** Shown in Spam & blocked instead of its tab: blocked, or the latest message looks like a scam. */
    val isSpam: Boolean get() = blocked || scam != null
    val canReply: Boolean get() = sender.type == MessageClassifier.SenderType.PERSONAL
}

enum class MsgStatus { RECEIVED, SENDING, SENT, DELIVERED, FAILED }

@Immutable
data class Message(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val incoming: Boolean,
    val status: MsgStatus,
    val result: Result,
    val isMms: Boolean = false,
    val imageUris: List<Uri> = emptyList(),
    val scam: ScamDetector.Risk? = null,
    val subId: Int = -1,
)

@Immutable
data class OtpItem(
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val title: String,
    val otp: String,
    val body: String,
    val date: Long,
) {
    /** How long the code is valid (from the SMS text, else 10 min). */
    val window: Long by lazy { app.sift.sms.classify.OtpValidity.windowMs(body) }
}

data class SimInfo(val subId: Int, val slot: Int, val carrier: String) {
    /** "SIM 1 · Airtel" */
    /** "SIM 1 · Jio"; just "SIM 1" when the phone reports no real carrier name (e.g. "SIM1"). */
    val label: String get() {
        val c = carrier.trim()
        val generic = c.isEmpty() || c.replace(" ", "").lowercase().matches(Regex("(sim|slot|card)\\d*"))
        return if (generic) "SIM ${slot + 1}" else "SIM ${slot + 1} · $c"
    }
}

data class MoneySummary(val spent: Double, val received: Double, val count: Int)

data class SearchHit(val message: Message, val title: String, val photo: String?)

data class ContactHit(val name: String, val number: String, val photo: String? = null)

@Immutable
data class Account(
    val key: String,
    val bank: String,
    val tail: String?,
    val isCard: Boolean,
    val balance: Double?,
    val isLimit: Boolean,
    val balanceAt: Long,
    val lastActivity: Long,
    val threadId: Long,
    /** A credit card (limit, statements) rather than a debit card or bank account. */
    val isCredit: Boolean = false,
    /** A wallet (Amazon Pay, Paytm…), listed under Wallets. */
    val isWallet: Boolean = false,
)

@Immutable
data class Txn(
    val smsId: Long,
    val threadId: Long,
    val date: Long,
    val bank: String,
    val tail: String?,
    val isCard: Boolean,
    val amount: Double,
    val debit: Boolean,
    val merchant: String?,
    val mode: String? = null,
    val category: String = Categories.OTHER,
    val currency: String = "INR",
    /** Credit-card bill payment received by the card: shown in blue, never income. */
    val cardPay: Boolean = false,
) {
    /** Counts in ₹ totals: rupee amounts only, and never card bill payments. */
    val isInr: Boolean get() = currency == "INR" && !cardPay
    val label: String get() = Extractors.formatAmount(amount, currency)
    /** Row title: payee if known, else "HDFC Bank · UPI"; card payments say so. */
    val title: String get() = when {
        cardPay -> "Card payment · ${bank.removeSuffix(" Bank")}" + (tail?.let { " ••$it" } ?: "")
        merchant != null -> merchant
        mode != null -> "$bank · $mode"
        else -> bank
    }
}

@Immutable
data class CardBill(
    val smsId: Long,
    val threadId: Long,
    val bank: String,
    val tail: String?,
    val totalDue: Double?,
    val minDue: Double?,
    val dueEpochDay: Long?,
    val statementAt: Long,
    val paid: Boolean,
    /** True when a "payment received" SMS was found; false when marked by hand. */
    val paidFromSms: Boolean,
    /** Sum of card payments seen after this statement (may be partial). */
    val paidAmount: Double = 0.0,
) {
    /** What's still owed after partial payments, or null if unknown / fully paid. */
    val left: Double? get() = totalDue?.let { (it - paidAmount).takeIf { r -> r > 0.5 && !paid } }
    val minPaid: Boolean get() = paidAmount > 0 && minDue != null && paidAmount + 0.5 >= minDue
}

/** A recurring payment seen as an autopay/e-mandate notice or a subscription debit. */
@Immutable
data class Subscription(
    val merchant: String,
    val amount: Double,
    val lastDate: Long,
    /** Next expected debit (epoch day). */
    val nextEpochDay: Long,
    val viaMandate: Boolean,
    val threadId: Long,
    val smsId: Long,
    /** Repeat interval in days (30 monthly, 365 yearly…), or null when Sift can't tell yet. */
    val periodDays: Int? = null,
    /** False when there's no known upcoming date: then [lastDate] is "last charged". */
    val hasNext: Boolean = true,
) {
    /** Monthly-equivalent amount for the "≈ ₹/month" total; null when the repeat is unknown. */
    val perMonth: Double? get() = app.sift.sms.classify.FinanceRules.perMonth(amount, periodDays)
}


@Immutable
data class FinanceOverview(
    val monthSpent: Double,
    val monthReceived: Double,
    val lastMonthSpent: Double,
    val accounts: List<Account>,
    val txns: List<Txn>,
    val cards: List<CardBill> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
)

private val OTP_HINT = Regex("""(?<!\d)\d{4,8}(?!\d)""")

/** Rule version of the message index; bump when classifier/extractor rules change. */
private const val INDEX_RULES = 4
private const val INDEX_DAYS = 400L

/** Words that make a business SMS worth a look on the Finance screen. */
private val FIN_HINT = Regex(
    """card|mandate|autopay|auto-?debit|statement|a/?c|acct|account|\bbal|debit|credit|payment|paid|due|emi|upi|neft|imps|rs\.?|inr|₹""",
    RegexOption.IGNORE_CASE,
)

private data class CardPaymentSeen(val bank: String, val tail: String?, val date: Long, val amount: Double?)

private class FinRow(val id: Long, val threadId: Long, val address: String, val body: String, val date: Long)

/** Lets the Finance loop read [FinRow]s with the same calls it used on the provider cursor. */
private class FinCursor(private val rows: List<FinRow>) {
    private var i = -1
    fun moveToNext(): Boolean = ++i < rows.size
    fun getLong(col: Int): Long = when (col) { 0 -> rows[i].id; 1 -> rows[i].threadId; 4 -> rows[i].date; else -> error("col $col") }
    fun getString(col: Int): String? = when (col) { 2 -> rows[i].address; 3 -> rows[i].body; else -> error("col $col") }
}

private val CREDIT_CARD = Regex("""credit\s*card|\bcc\b|card\s*limit|avl\.?\s*lmt|available\s*limit""", RegexOption.IGNORE_CASE)

class SmsRepository(private val context: Context, private val db: LocalDb) {
    /** Settings → Scam link guard. */
    private val scamOn: Boolean get() = (context.applicationContext as? app.sift.sms.SiftApp)?.settings?.current?.scamGuard ?: true
    /** Senders the user marked "Not spam": never flagged as a possible scam again. */
    private val notSpamPrefs = context.getSharedPreferences("not_spam", Context.MODE_PRIVATE)
    fun isNotSpam(address: String) = notSpamPrefs.getBoolean(normalizeAddress(address), false)
    fun markNotSpam(address: String) = notSpamPrefs.edit().putBoolean(normalizeAddress(address), true).apply()
    private val cr get() = context.contentResolver
    private val nameCache = ConcurrentHashMap<String, String>()
    private val noName = "\u0000"

    // ------------------------------------------------------------ helpers

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private inline fun <T> Cursor?.mapAll(block: (Cursor) -> T): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(count.coerceAtLeast(0))
        use { while (it.moveToNext()) out += block(it) }
        return out
    }

    private fun Cursor.str(col: String): String? = getColumnIndex(col).let { if (it < 0) null else getString(it) }
    private fun Cursor.long(col: String): Long = getColumnIndex(col).let { if (it < 0) 0L else getLong(it) }
    private fun Cursor.int(col: String): Int = getColumnIndex(col).let { if (it < 0) 0 else getInt(it) }

    private val photoCache = ConcurrentHashMap<String, String>()
    /** Scam result per chat, kept until its latest message (date/snippet) or contact status changes. */
    private val scamCache = KeyedCache<Long, ScamDetector.Risk?>()
    private fun scamFor(threadId: Long, key: String, check: () -> ScamDetector.Risk?) = scamCache.get(threadId, key, check)

    // ---- contacts: read the whole address book once, then match numbers in memory.
    private val contactBook = ConcurrentHashMap<String, Pair<String, String?>>()
    @Volatile private var contactsLoadedAt = 0L
    @Volatile private var contactsWatching = false

    private fun contactKey(number: String): String = number.filter(Char::isDigit).takeLast(10)

    /** One query for every phone number in Contacts; refreshed when Contacts change. */
    private fun ensureContactBook() {
        if (contactsLoadedAt != 0L || !has(Manifest.permission.READ_CONTACTS)) return
        synchronized(contactBook) {
            if (contactsLoadedAt != 0L) return
            if (!contactsWatching) {
                contactsWatching = true
                cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true,
                    object : android.database.ContentObserver(null) {
                        override fun onChange(selfChange: Boolean) {
                            contactsLoadedAt = 0L; nameCache.clear(); photoCache.clear()
                        }
                    })
            }
            contactBook.clear()
            runCatching {
                cr.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.NUMBER,
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                    ), null, null, null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val key = contactKey(c.getString(0) ?: continue)
                        val name = c.getString(1) ?: continue
                        if (key.length >= 5) contactBook.putIfAbsent(key, name to c.getString(2))
                    }
                }
            }
            contactsLoadedAt = System.currentTimeMillis()
        }
    }

    private fun lookupContact(address: String) {
        ensureContactBook()
        if (contactsLoadedAt != 0L) {
            val hit = contactBook[contactKey(address)]
            nameCache[address] = hit?.first ?: noName
            photoCache[address] = hit?.second ?: noName
            return
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address))
        val (name, photo) = runCatching {
            cr.query(
                uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI), null, null, null,
            )?.use { if (it.moveToFirst()) it.getString(0) to it.getString(1) else null }
        }.getOrNull() ?: (null to null)
        nameCache[address] = name ?: noName
        photoCache[address] = photo ?: noName
    }

    // ------------------------------------------------------------ sender names (Rename sender)

    private val senderNamePrefs get() = context.getSharedPreferences("sender_names", Context.MODE_PRIVATE)

    /** Name the user gave a business sender (chat ⋮ → Rename sender), or null. */
    fun customSenderName(address: String): String? = senderNamePrefs.getString(normalizeAddress(address), null)

    fun setCustomSenderName(address: String, name: String?) {
        val key = normalizeAddress(address)
        senderNamePrefs.edit().apply { if (name.isNullOrBlank()) remove(key) else putString(key, name.trim().take(40)) }.apply()
    }

    /**
     * What a business chat is called: your own name for it, else the RCS name, else a known bank / biller name
     * (MYSBIC → SBI Card, KFONLT → KFON), else null (the sender ID is shown). The ID stays under the chat title.
     */
    fun businessName(address: String, sender: MessageClassifier.SenderInfo): String? =
        customSenderName(address) ?: sender.rcsName ?: FinanceRules.knownName(sender.header)

    fun contactName(address: String): String? {
        if (!has(Manifest.permission.READ_CONTACTS)) return null
        if (address.any { it.isLetter() }) return null
        if (!nameCache.containsKey(address)) lookupContact(address)
        return nameCache[address]?.takeIf { it != noName }
    }

    /** content:// URI of the contact's thumbnail photo, if they have one. */
    fun contactPhoto(address: String): String? {
        if (!has(Manifest.permission.READ_CONTACTS)) return null
        if (address.any { it.isLetter() }) return null
        if (!photoCache.containsKey(address)) lookupContact(address)
        return photoCache[address]?.takeIf { it != noName }
    }

    private fun canonicalAddresses(): Map<Long, String> =
        cr.query(Uri.parse("content://mms-sms/canonical-addresses"), arrayOf("_id", "address"), null, null, null)
            .mapAll { it.getLong(0) to (it.getString(1) ?: "") }.toMap()

    private suspend fun isBlocked(address: String, body: String?): Boolean {
        val dao = db.meta()
        if (normalizeAddress(address) in dao.blockedAddresses().toSet()) return true
        if (body == null) return false
        return dao.blockedKeywordList().any { body.contains(it, ignoreCase = true) }
    }

    // ------------------------------------------------------------ reading

    suspend fun conversations(): List<Conversation> = withContext(Dispatchers.IO) {
        if (!has(Manifest.permission.READ_SMS)) return@withContext emptyList()
        val addresses = canonicalAddresses()
        val unread = cr.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.THREAD_ID), "${Telephony.Sms.READ} = 0", null, null,
        ).mapAll { it.getLong(0) }.groupingBy { it }.eachCount()
        val overrides = db.meta().overrides().associateBy { it.threadId }
        val blockedAddr = db.meta().blockedAddresses().toSet()
        val keywords = db.meta().blockedKeywordList()

        val threadsUri = Telephony.Threads.CONTENT_URI.buildUpon().appendQueryParameter("simple", "true").build()
        val projection = arrayOf(
            Telephony.Threads._ID, Telephony.Threads.DATE, Telephony.Threads.RECIPIENT_IDS,
            Telephony.Threads.SNIPPET, Telephony.Threads.MESSAGE_COUNT,
        )
        // Chats from business senders without a TRAI suffix are sorted by their last 5 messages, not just the newest.
        val recentCats: Map<Long, List<MessageClassifier.Category>> = run {
            val ids = cr.query(threadsUri, arrayOf(Telephony.Threads._ID, Telephony.Threads.RECIPIENT_IDS), null, null, null).mapAll { c ->
                val addr = c.str(Telephony.Threads.RECIPIENT_IDS).orEmpty().split(" ").firstNotNullOfOrNull { it.toLongOrNull()?.let(addresses::get) }
                    ?: return@mapAll null
                val snd = MessageClassifier.parseSender(addr)
                c.long(Telephony.Threads._ID).takeIf {
                    snd.type == MessageClassifier.SenderType.BUSINESS && snd.suffix == MessageClassifier.TraiSuffix.NONE && !snd.isRcs
                }
            }.filterNotNull()
            runCatching {
                ids.chunked(500).flatMap { db.meta().indexThreadCategories(it) }
                    .groupBy({ it.threadId }, { runCatching { MessageClassifier.Category.valueOf(it.category) }.getOrDefault(MessageClassifier.Category.OTHER) })
                    .mapValues { it.value.take(5) }
            }.getOrDefault(emptyMap())
        }
        cr.query(threadsUri, projection, null, null, "${Telephony.Threads.DATE} DESC").mapAll { c ->
            val threadId = c.long(Telephony.Threads._ID)
            val recipientIds = c.str(Telephony.Threads.RECIPIENT_IDS).orEmpty().split(" ").mapNotNull { it.toLongOrNull() }
            val address = recipientIds.mapNotNull { addresses[it] }.joinToString(", ").ifEmpty { "Unknown" }
            val snippet = c.str(Telephony.Threads.SNIPPET).orEmpty()
            val count = c.int(Telephony.Threads.MESSAGE_COUNT)
            if (count == 0) return@mapAll null
            val sender = MessageClassifier.parseSender(address.substringBefore(","))
            val result = MessageClassifier.classify(sender, snippet)
            val ov = overrides[threadId]
            val name = if (sender.type == MessageClassifier.SenderType.PERSONAL) contactName(address) else businessName(address, sender)
            // Unknown phone numbers that send OTPs or bank alerts (not people you know) go to Transactions.
            val autoTab = MessageClassifier.tabFor(sender, snippet, recentCats[threadId].orEmpty()).let { t ->
                if (t == Tab.PERSONAL && name == null && result.category in setOf(
                        MessageClassifier.Category.OTP, MessageClassifier.Category.TRANSACTION, MessageClassifier.Category.BILL,
                    )
                ) Tab.TRANSACTIONS else t
            }
            val tab = ov?.tab?.let { runCatching { Tab.valueOf(it) }.getOrNull() } ?: autoTab
            val blocked = normalizeAddress(address) in blockedAddr ||
                keywords.any { snippet.contains(it, ignoreCase = true) }
            Conversation(
                threadId = threadId,
                address = address,
                name = name,
                photo = if (name != null && sender.type == MessageClassifier.SenderType.PERSONAL) contactPhoto(address) else null,
                scam = if (scamOn && !isNotSpam(address)) {
                    val isContact = name != null && sender.type == MessageClassifier.SenderType.PERSONAL
                    scamFor(threadId, "${c.long(Telephony.Threads.DATE)}|$isContact|${snippet.hashCode()}") { ScamDetector.check(sender, snippet, isContact) }
                } else null,
                snippet = snippet.ifEmpty { "Media message" },
                date = c.long(Telephony.Threads.DATE),
                unread = unread[threadId] ?: 0,
                tab = tab,
                sender = sender,
                result = result,
                blocked = blocked,
                pinned = ov?.pinned == true,
                archived = ov?.archived == true,
            )
        }.filterNotNull()
    }

    suspend fun messages(threadId: Long): List<Message> = withContext(Dispatchers.IO) {
        val sms = cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
                Telephony.Sms.TYPE, Telephony.Sms.STATUS, Telephony.Sms.SUBSCRIPTION_ID,
            ),
            "${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()), "${Telephony.Sms.DATE} ASC",
        ).mapAll { c ->
            val address = c.str(Telephony.Sms.ADDRESS).orEmpty()
            val body = c.str(Telephony.Sms.BODY).orEmpty()
            val type = c.int(Telephony.Sms.TYPE)
            val incoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
            val status = when {
                incoming -> MsgStatus.RECEIVED
                type == Telephony.Sms.MESSAGE_TYPE_FAILED -> MsgStatus.FAILED
                type == Telephony.Sms.MESSAGE_TYPE_OUTBOX || type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> MsgStatus.SENDING
                c.int(Telephony.Sms.STATUS) == Telephony.Sms.STATUS_COMPLETE -> MsgStatus.DELIVERED
                else -> MsgStatus.SENT
            }
            val sender = MessageClassifier.parseSender(address)
            Message(
                id = c.long(Telephony.Sms._ID), threadId = threadId, address = address, body = body,
                date = c.long(Telephony.Sms.DATE), incoming = incoming, status = status,
                subId = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID).let { i -> if (i < 0 || c.isNull(i)) -1 else c.getInt(i) },
                result = MessageClassifier.classify(sender, body),
                scam = if (incoming && scamOn && !isNotSpam(address)) ScamDetector.check(sender, body, isContact = contactName(address) != null) else null,
            )
        }
        (sms + mmsMessages(threadId)).sortedBy { it.date }
    }

    private fun mmsMessages(threadId: Long): List<Message> =
        cr.query(
            Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX, Telephony.Mms.SUBSCRIPTION_ID),
            "${Telephony.Mms.THREAD_ID} = ?", arrayOf(threadId.toString()), null,
        ).mapAll { c ->
            val id = c.long(Telephony.Mms._ID)
            val texts = mutableListOf<String>()
            val images = mutableListOf<Uri>()
            cr.query(Uri.parse("content://mms/part"), arrayOf("_id", "ct", "text"), "mid = ?", arrayOf(id.toString()), null)
                ?.use { p ->
                    while (p.moveToNext()) {
                        val ct = p.str("ct").orEmpty()
                        if (ct == "text/plain") {
                            p.str("text")?.let { t -> texts.add(t) }
                        } else if (ct.startsWith("image/")) {
                            images.add(Uri.parse("content://mms/part/${p.long("_id")}"))
                        }
                    }
                }
            val body = texts.joinToString("\n")
            Message(
                id = -id, threadId = threadId, address = "", body = body,
                date = c.long(Telephony.Mms.DATE) * 1000, // MMS dates are in seconds
                incoming = c.int(Telephony.Mms.MESSAGE_BOX) == Telephony.Mms.MESSAGE_BOX_INBOX,
                status = MsgStatus.SENT, result = Result(MessageClassifier.Category.OTHER),
                isMms = true, imageUris = images,
                subId = c.getColumnIndex(Telephony.Mms.SUBSCRIPTION_ID).let { i -> if (i < 0 || c.isNull(i)) -1 else c.getInt(i) },
            )
        }

    /** OTP messages, newest first. Default: the last 6 months, so older OTPs show in the OTPs tab too. */
    // ------------------------------------------------------------ message index
    // Each inbox SMS is classified once and the result kept in Sift's own database.
    // Bump INDEX_RULES whenever the classifier/extractor rules change: old results are rebuilt once.

    private val indexLock = kotlinx.coroutines.sync.Mutex()
    private val indexPrefs get() = context.getSharedPreferences("sift_state", Context.MODE_PRIVATE)

    /** Brings the index up to date: new messages are classified, deleted ones dropped. */
    suspend fun syncIndex() = withContext(Dispatchers.IO) {
        if (!has(Manifest.permission.READ_SMS)) return@withContext
        indexLock.withLock {
            val dao = db.meta()
            if (indexPrefs.getInt("indexRules", 0) != INDEX_RULES) {
                dao.indexClear()
                indexPrefs.edit().putInt("indexRules", INDEX_RULES).apply()
            }
            val horizon = System.currentTimeMillis() - INDEX_DAYS * 86_400_000L
            val maxId = dao.indexMaxId() ?: 0L
            val batch = ArrayList<MsgIndex>(256)
            cr.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms._ID} > ? AND ${Telephony.Sms.DATE} > ?", arrayOf(maxId.toString(), horizon.toString()), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    batch += indexRow(c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getLong(4))
                    if (batch.size >= 256) { dao.indexInsert(batch); batch.clear() }
                }
            }
            if (batch.isNotEmpty()) dao.indexInsert(batch)
            // Drop rows for messages that were deleted (or moved to the Bin).
            val live = HashSet<Long>()
            cr.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID), null, null, null)
                ?.use { c -> while (c.moveToNext()) live += c.getLong(0) }
            val gone = dao.indexIds().filter { it !in live }
            gone.chunked(500).forEach { dao.indexDelete(it) }
        }
    }

    private fun indexRow(id: Long, threadId: Long, address: String, body: String, date: Long): MsgIndex {
        val sender = MessageClassifier.parseSender(address)
        val r = MessageClassifier.classify(sender, body)
        val business = sender.type == MessageClassifier.SenderType.BUSINESS
        val cat = r.category
        val fin = business && cat != MessageClassifier.Category.OTP && (
            cat == MessageClassifier.Category.TRANSACTION || cat == MessageClassifier.Category.BILL || FIN_HINT.containsMatchIn(body)
            )
        val isOtp = cat == MessageClassifier.Category.OTP && r.otp != null
        val money = r.money?.takeIf { business && cat == MessageClassifier.Category.TRANSACTION }
            ?.takeIf { Extractors.transaction(body)?.cardPay != true }
        return MsgIndex(
            smsId = id, threadId = threadId, date = date, address = address, category = cat.name,
            otp = if (isOtp) r.otp else null, otpBody = if (isOtp) body else null, fin = fin,
            amount = money?.amount?.replace(",", "")?.toDoubleOrNull(), currency = money?.currency ?: "INR",
            direction = money?.direction?.name,
        )
    }

    suspend fun recentOtps(hours: Int = 24 * 180, limit: Int = 400): List<OtpItem> = withContext(Dispatchers.IO) {
        if (!has(Manifest.permission.READ_SMS)) return@withContext emptyList()
        syncIndex()
        val since = System.currentTimeMillis() - hours * 3_600_000L
        db.meta().indexOtps(since, limit).map { m ->
            val sender = MessageClassifier.parseSender(m.address)
            OtpItem(
                messageId = m.smsId, threadId = m.threadId, address = m.address,
                title = sender.header ?: contactName(m.address) ?: m.address,
                otp = m.otp!!, body = m.otpBody.orEmpty(), date = m.date,
            )
        }
    }

    /** Approximate debits/credits this calendar month, parsed from bank/UPI SMS. */
    suspend fun monthSummary(): MoneySummary = withContext(Dispatchers.IO) {
        if (!has(Manifest.permission.READ_SMS)) return@withContext MoneySummary(0.0, 0.0, 0)
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        var spent = 0.0
        var received = 0.0
        var count = 0
        syncIndex()
        for (m in db.meta().indexTxnsSince(cal.timeInMillis)) {
            if (m.currency != "INR") continue
            val amt = m.amount ?: continue
            when (m.direction) {
                "DEBIT" -> { spent += amt; count++ }
                "CREDIT" -> { received += amt; count++ }
            }
        }
        MoneySummary(spent, received, count)
    }

    /** Accounts, cards and transactions parsed from bank/UPI SMS of the last [days] days. */
    suspend fun finance(days: Int = 130): FinanceOverview = withContext(Dispatchers.IO) {
        if (!has(Manifest.permission.READ_SMS)) return@withContext FinanceOverview(0.0, 0.0, 0.0, emptyList(), emptyList())
        val monthStart = java.time.LocalDate.now().withDayOfMonth(1)
        val zone = java.time.ZoneId.systemDefault()
        val thisMonth = monthStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val lastMonth = monthStart.minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val since = System.currentTimeMillis() - days * 86_400_000L
        val accounts = LinkedHashMap<String, Account>()
        val txns = ArrayList<Txn>()
        val statements = LinkedHashMap<String, CardBill>() // newest statement per card
        val cardPayments = ArrayList<CardPaymentSeen>()
        val mandates = ArrayList<Subscription>()
        val since60 = System.currentTimeMillis() - 60 * 86_400_000L
        var spent = 0.0
        var received = 0.0
        var lastSpent = 0.0
        val beneficiaryTxns = ArrayList<Txn>()
        fun addToTotals(t: Txn) {
            val isSpend = Categories.countsAsSpending(t.category)
            val date = t.date
            when {
                !t.isInr || t.cardPay -> {}
                date >= thisMonth && t.debit && !isSpend -> {}
                date >= lastMonth && date < thisMonth && t.debit && !isSpend -> {}
                date >= thisMonth && t.debit -> spent += t.amount
                date >= thisMonth -> received += t.amount
                date >= lastMonth && t.debit -> lastSpent += t.amount
            }
        }
        // Only messages the index marked as money-related are read again; everything else is skipped.
        syncIndex()
        val finIds = db.meta().indexFinIds(since)
        val cursors = finIds.chunked(800).mapNotNull { ids ->
            cr.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms._ID} IN (${ids.joinToString(",")})", null, "${Telephony.Sms.DATE} DESC",
            )
        }
        // Merge the chunks newest-first (statements rely on seeing the newest one first).
        val rows = ArrayList<FinRow>(finIds.size)
        for (cur in cursors) cur.use { c -> while (c.moveToNext()) rows += FinRow(c.getLong(0), c.getLong(1), c.getString(2).orEmpty(), c.getString(3).orEmpty(), c.getLong(4)) }
        rows.sortByDescending { it.date }
        FinCursor(rows).let { c ->
            while (c.moveToNext()) {
                val address = c.getString(2).orEmpty()
                val sender = MessageClassifier.parseSender(address)
                if (sender.type != MessageClassifier.SenderType.BUSINESS) continue
                val body = c.getString(3).orEmpty()
                val category = MessageClassifier.classify(sender, body).category
                val date = c.getLong(4)
                val threadId = c.getLong(1)
                // One name per bank family: SBYONO, SBIPSG and SBIINB are all "SBI".
                val bank = FinanceRules.family(sender.header) ?: address
                if (category != MessageClassifier.Category.OTP && category != MessageClassifier.Category.PROMOTION) {
                    Extractors.cardPayment(body)?.let { (tail, amt) -> cardPayments += CardPaymentSeen(bank, tail, date, amt) }
                    if (date > since60) Extractors.cardStatement(body)?.let { st ->
                        val key = "$bank|${st.tail ?: "-"}"
                        if (key !in statements) statements[key] = CardBill(
                            c.getLong(0), threadId, bank, st.tail, st.totalDue, st.minDue, st.due?.toEpochDay(), date,
                            paid = false, paidFromSms = false,
                        )
                    }
                }
                // Autopay / e-mandate notice: money that WILL be debited. Not a transaction yet.
                if (category != MessageClassifier.Category.OTP) {
                    val day = java.time.Instant.ofEpochMilli(date).atZone(zone).toLocalDate()
                    val m = Extractors.mandate(body, day)
                    if (m != null) {
                        mandates += Subscription(
                            m.merchant ?: bank, m.amount, date, (m.date ?: day).toEpochDay(), true, threadId, c.getLong(0),
                        )
                        continue
                    }
                }
                if (category != MessageClassifier.Category.TRANSACTION) continue
                // Refund "initiated" / "will be credited": not money in the account yet.
                if (MessageClassifier.PENDING_MONEY.containsMatchIn(body) && Extractors.transaction(body)?.debit == false) continue
                val t = Extractors.transaction(body)
                val tail: String?
                val isCard: Boolean
                val balance: Double?
                val isLimit: Boolean
                if (t != null) {
                    tail = t.accountTail; isCard = t.isCard; balance = t.balance; isLimit = t.balanceIsLimit
                    val mode = Extractors.paymentMode(body)
                    val cat = if (FinanceRules.isOutgoingTransfer(body)) Categories.TRANSFER else Categories.of(t.merchant, body, mode, t.debit)
                    val txn = Txn(c.getLong(0), threadId, date, bank, tail, isCard, t.amount, t.debit, t.merchant, mode, cat, t.currency, t.cardPay)
                    // "NEFT … credited to Beneficiary": the bank usually also sends "A/c … debited". Count it once.
                    if (FinanceRules.isOutgoingTransfer(body)) beneficiaryTxns += txn
                    else { txns += txn; addToTotals(txn) }
                } else {
                    val b = Extractors.balanceOnly(body) ?: continue
                    tail = b.first; isCard = false; balance = b.second; isLimit = false
                }
                // Telecom, billers, government and loyalty programmes are never accounts.
                if (!FinanceRules.canBeAccount(sender.header, tail)) continue
                val key = "$bank|${tail ?: "-"}"
                val existing = accounts[key]
                val credit = isCard && (isLimit || CREDIT_CARD.containsMatchIn(body))
                val wallet = FinanceRules.kind(sender.header) == FinanceRules.Kind.WALLET
                if (existing == null) {
                    accounts[key] = Account(key, bank, tail, isCard, balance, isLimit, if (balance != null) date else 0L, date, threadId, credit, wallet)
                } else {
                    var e = existing
                    if (e.balance == null && balance != null) e = e.copy(balance = balance, isLimit = isLimit, balanceAt = date)
                    if (credit && !e.isCredit) e = e.copy(isCredit = true)
                    if (e !== existing) accounts[key] = e
                }
            }
        }
        val markedPaid = context.getSharedPreferences("sift_state", Context.MODE_PRIVATE)
            .getStringSet("paidStatements", emptySet()).orEmpty()
        val cards = statements.values.map { st ->
            // Add up every payment to this card (same bank + last 4 digits) since the statement.
            val pays = cardPayments.filter { p -> p.bank == st.bank && p.date > st.statementAt && (p.tail == null || st.tail == null || p.tail == st.tail) }
            val sum = pays.sumOf { it.amount ?: 0.0 }
            val full = pays.isNotEmpty() && (
                st.totalDue == null || sum + 0.5 >= st.totalDue || pays.any { it.amount == null }
                )
            st.copy(paid = full || st.smsId.toString() in markedPaid, paidFromSms = full, paidAmount = sum)
        }.sortedWith(compareBy<CardBill> { it.paid }.thenBy { it.dueEpochDay ?: Long.MAX_VALUE })
        // Outgoing transfer confirmations count only when no matching debit (same amount, within a day) was seen.
        for (b in beneficiaryTxns) {
            val dup = txns.any { t -> t.debit && t.isInr && kotlin.math.abs(t.amount - b.amount) < 0.5 && kotlin.math.abs(t.date - b.date) <= 86_400_000L }
            if (!dup) { txns += b; addToTotals(b) }
        }
        txns.sortByDescending { it.date }
        // Credit cards known only from statements still get a row.
        cards.forEach { st ->
            val key = "${st.bank}|${st.tail ?: "-"}"
            val a = accounts[key]
            if (a == null) accounts[key] = Account(key, st.bank, st.tail, true, null, false, 0L, st.statementAt, st.threadId, isCredit = true)
            else if (!a.isCredit) accounts[key] = a.copy(isCard = true, isCredit = true)
        }
        // The same account seen through different senders or without its number: one row.
        val merge = FinanceRules.mergeKeys(accounts.values.map { FinanceRules.AcctRef(it.key, it.bank, it.tail, it.isCredit) })
        for ((from, to) in merge) {
            val a = accounts.remove(from) ?: continue
            val b = accounts[to] ?: continue
            val newer = if (a.balanceAt > b.balanceAt) a else b
            accounts[to] = b.copy(
                balance = newer.balance ?: b.balance ?: a.balance, isLimit = if (newer.balance != null) newer.isLimit else b.isLimit,
                balanceAt = maxOf(a.balanceAt, b.balanceAt), lastActivity = maxOf(a.lastActivity, b.lastActivity),
                threadId = if (a.lastActivity > b.lastActivity) a.threadId else b.threadId,
                isCard = a.isCard || b.isCard, isWallet = a.isWallet || b.isWallet,
            )
        }
        val tailOf = merge.mapValues { (_, to) -> accounts[to]?.tail }
        val mergedTxns = txns.map { t ->
            val k = "${t.bank}|${t.tail ?: "-"}"
            if (k in merge) t.copy(tail = tailOf[k]) else t
        }
        val mergedCards = cards.map { st ->
            val k = "${st.bank}|${st.tail ?: "-"}"
            if (k in merge) st.copy(tail = tailOf[k]) else st
        }
        FinanceOverview(spent, received, lastSpent, accounts.values.toList(), mergedTxns, mergedCards, subscriptions(mandates, mergedTxns))
    }

    /** Recurring payments: autopay notices plus subscription debits, one row per merchant. */
    private fun subscriptions(mandates: List<Subscription>, txns: List<Txn>): List<Subscription> {
        fun key(s: String) = s.lowercase().replace(RX_SMSREPOSITORY_0, "").removeSuffix("india").take(14)
        val today = java.time.LocalDate.now()
        val zone = java.time.ZoneId.systemDefault()
        val fromDebits = txns.filter { it.debit && it.isInr && it.category == Categories.SUBS && it.merchant != null }.map { t ->
            val d = java.time.Instant.ofEpochMilli(t.date).atZone(zone).toLocalDate()
            Subscription(t.merchant!!, t.amount, t.date, d.toEpochDay(), false, t.threadId, t.smsId)
        }
        val named = (mandates + fromDebits).map { it.copy(merchant = FinanceRules.serviceName(it.merchant)) }
        return named.groupBy { key(it.merchant) }.filterKeys { it.isNotEmpty() }.values.map { list ->
            val latest = list.maxBy { it.lastDate }
            // Charge dates: a mandate notice's execution date, or the day a subscription was debited.
            val chargeDays = list.map { s ->
                if (s.viaMandate) java.time.LocalDate.ofEpochDay(s.nextEpochDay)
                else java.time.Instant.ofEpochMilli(s.lastDate).atZone(zone).toLocalDate()
            }
            val r = FinanceRules.recurrence(chargeDays, today)
            latest.copy(
                nextEpochDay = (r.next ?: r.last).toEpochDay(), viaMandate = list.any { it.viaMandate },
                merchant = list.firstOrNull { it.viaMandate }?.merchant ?: latest.merchant,
                periodDays = r.periodDays, hasNext = r.next != null,
            )
        }.sortedWith(compareBy<Subscription> { !it.hasNext }.thenBy { if (it.hasNext) it.nextEpochDay else -it.nextEpochDay })
    }

    /** Search message text, sender numbers/IDs and contact names. Newest first. */
    suspend fun search(query: String): List<SearchHit> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val q = query.trim()
        // Contacts whose name matches → their numbers (last 10 digits) also count as a match.
        val contactNumbers = if (q.any { it.isLetter() }) {
            searchContacts(q).map { it.number.filter(Char::isDigit).takeLast(10) }.filter { it.length >= 6 }.distinct().take(20)
        } else emptyList()
        val where = StringBuilder("${Telephony.Sms.BODY} LIKE ? OR ${Telephony.Sms.ADDRESS} LIKE ?")
        val args = mutableListOf("%$q%", "%$q%")
        contactNumbers.forEach { where.append(" OR ${Telephony.Sms.ADDRESS} LIKE ?"); args += "%$it" }
        cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE),
            where.toString(), args.toTypedArray(), "${Telephony.Sms.DATE} DESC",
        ).mapAll { c ->
            val address = c.str(Telephony.Sms.ADDRESS).orEmpty()
            val body = c.str(Telephony.Sms.BODY).orEmpty()
            val sender = MessageClassifier.parseSender(address)
            Message(
                id = c.long(Telephony.Sms._ID), threadId = c.long(Telephony.Sms.THREAD_ID), address = address,
                body = body, date = c.long(Telephony.Sms.DATE),
                incoming = c.int(Telephony.Sms.TYPE) == Telephony.Sms.MESSAGE_TYPE_INBOX,
                status = MsgStatus.SENT,
                result = MessageClassifier.classify(sender, body),
            )
        }.take(300).map { m ->
            val name = contactName(m.address)
            SearchHit(m, name ?: m.address, if (name != null) contactPhoto(m.address) else null)
        }
    }

    suspend fun searchContacts(q: String): List<ContactHit> = withContext(Dispatchers.IO) {
        if (q.isBlank() || !has(Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
        cr.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ),
            null, null, null,
        ).mapAll { ContactHit(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getString(2)) }
            .distinctBy { it.number.filter(Char::isDigit).takeLast(10) }
            .take(20)
    }

    fun threadIdFor(address: String): Long = Telephony.Threads.getOrCreateThreadId(context, address)

    suspend fun addressOf(threadId: Long): String? = withContext(Dispatchers.IO) {
        cr.query(
            Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS),
            "${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()), "${Telephony.Sms.DATE} DESC",
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
            ?: threadRecipients(threadId)
            ?: conversations().firstOrNull { it.threadId == threadId }?.address
    }

    /** Number(s) of a chat straight from its thread record: works for a new, still-empty chat. */
    private fun threadRecipients(threadId: Long): String? = runCatching {
        val ids = cr.query(
            Uri.parse("content://mms-sms/conversations?simple=true"), arrayOf("recipient_ids"),
            "_id = ?", arrayOf(threadId.toString()), null,
        )?.use { if (it.moveToFirst()) it.getString(0) else null } ?: return null
        val map = canonicalAddresses()
        ids.split(' ').mapNotNull { it.toLongOrNull()?.let(map::get) }.joinToString(",").ifBlank { null }
    }.getOrNull()

    // ------------------------------------------------------------ writing (default SMS app only)

    suspend fun markRead(threadId: Long) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
        runCatching {
            cr.update(Telephony.Sms.CONTENT_URI, v, "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0", arrayOf(threadId.toString()))
            val mv = ContentValues().apply { put(Telephony.Mms.READ, 1); put(Telephony.Mms.SEEN, 1) }
            cr.update(Telephony.Mms.CONTENT_URI, mv, "${Telephony.Mms.THREAD_ID} = ? AND ${Telephony.Mms.READ} = 0", arrayOf(threadId.toString()))
        }
    }

    /**
     * "Mark as unread": only the latest received SMS of each chat becomes unread, so the chat shows "1" and the tab
     * dot comes back. SEEN stays 1, so no notification is shown again.
     */
    suspend fun markUnread(threadIds: Collection<Long>) = withContext(Dispatchers.IO) {
        threadIds.distinct().forEach { tid ->
            runCatching {
                val id = cr.query(
                    Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms._ID),
                    "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.TYPE} = ${Telephony.Sms.MESSAGE_TYPE_INBOX}",
                    arrayOf(tid.toString()), "${Telephony.Sms.DATE} DESC",
                )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: return@runCatching
                val v = ContentValues().apply { put(Telephony.Sms.READ, 0) }
                cr.update(Telephony.Sms.CONTENT_URI, v, "${Telephony.Sms._ID} = ?", arrayOf(id.toString()))
            }
        }
    }

    /**
     * One bulk update per 500 chats instead of one per chat: the provider fires a single change, so the list
     * doesn't refresh half-way and show a count that's only partly cleared.
     */
    suspend fun markAllRead(threadIds: Collection<Long>) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put(Telephony.Sms.READ, 1); put(Telephony.Sms.SEEN, 1) }
        val mv = ContentValues().apply { put(Telephony.Mms.READ, 1); put(Telephony.Mms.SEEN, 1) }
        threadIds.distinct().chunked(500).forEach { chunk ->
            val ids = chunk.joinToString(",") // Longs only, safe to inline
            runCatching { cr.update(Telephony.Sms.CONTENT_URI, v, "${Telephony.Sms.THREAD_ID} IN ($ids) AND ${Telephony.Sms.READ} = 0", null) }
            runCatching { cr.update(Telephony.Mms.CONTENT_URI, mv, "${Telephony.Mms.THREAD_ID} IN ($ids) AND ${Telephony.Mms.READ} = 0", null) }
        }
    }

    /** Moves every SMS of a chat to the bin, then deletes the chat (MMS in it are deleted permanently). */
    suspend fun deleteThread(threadId: Long) = withContext(Dispatchers.IO) {
        moveToBin("${Telephony.Sms.THREAD_ID} = ?", arrayOf(threadId.toString()), "t-" + java.util.UUID.randomUUID(), wholeChat = true)
        runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Threads.CONTENT_URI, threadId), null, null) }
    }

    /** Moves one SMS to the bin (MMS, which have negative ids, are deleted permanently). */
    suspend fun deleteMessage(id: Long, toBin: Boolean = true) = withContext(Dispatchers.IO) {
        if (id < 0 || !toBin) {
            if (id > 0) { runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), null, null) }; return@withContext }
            runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, -id), null, null) }
            db.meta().unstar(id)
            return@withContext
        }
        moveToBin("${Telephony.Sms._ID} = ?", arrayOf(id.toString()), "m-" + java.util.UUID.randomUUID(), wholeChat = false)
        runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), null, null) }
    }

    /** Moves several SMS to the bin as one batch (MMS are deleted permanently). Returns the batch id for Undo. */
    suspend fun deleteMessages(ids: Collection<Long>): String? = withContext(Dispatchers.IO) {
        ids.filter { it < 0 }.forEach { deleteMessage(it, toBin = false) }
        val sms = ids.filter { it > 0 }
        if (sms.isEmpty()) return@withContext null
        val batch = "m-" + java.util.UUID.randomUUID()
        sms.chunked(500).forEach { chunk ->
            moveToBin("${Telephony.Sms._ID} IN (${chunk.joinToString(",")})", emptyArray(), batch, wholeChat = false)
        }
        sms.forEach { id -> runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), null, null) } }
        batch
    }

    private suspend fun moveToBin(where: String, args: Array<String>, batch: String, wholeChat: Boolean) {
        val starred = db.meta().starredIdsOnce().toSet()
        val now = System.currentTimeMillis()
        val items = cr.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(
                Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
                Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.SUBSCRIPTION_ID,
            ),
            where, args, null,
        ).mapAll { c ->
            val id = c.long(Telephony.Sms._ID)
            BinMessage(
                origId = id, threadId = c.long(Telephony.Sms.THREAD_ID), address = c.str(Telephony.Sms.ADDRESS).orEmpty(),
                body = c.str(Telephony.Sms.BODY).orEmpty(), date = c.long(Telephony.Sms.DATE), dateSent = c.long(Telephony.Sms.DATE_SENT),
                type = c.int(Telephony.Sms.TYPE), read = c.int(Telephony.Sms.READ),
                subId = c.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID).let { if (it < 0 || c.isNull(it)) -1 else c.getInt(it) },
                starred = id in starred, deletedAt = now, batch = batch, wholeChat = wholeChat,
            )
        }
        if (items.isEmpty()) return
        db.meta().binInsert(items)
        items.filter { it.starred }.forEach { db.meta().unstar(it.origId) }
    }

    fun bin() = db.meta().bin()

    /** Puts messages back into the phone's SMS store with their original time, star and reminder. Returns how many. */
    suspend fun restoreFromBin(batches: Collection<String>): Int = withContext(Dispatchers.IO) {
        val items = db.meta().binBatches(batches.toList())
        var restored = 0
        for (m in items) {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, m.address)
                put(Telephony.Sms.BODY, m.body)
                put(Telephony.Sms.DATE, m.date)
                put(Telephony.Sms.DATE_SENT, m.dateSent)
                put(Telephony.Sms.TYPE, if (m.type == 0) Telephony.Sms.MESSAGE_TYPE_INBOX else m.type)
                put(Telephony.Sms.READ, m.read)
                put(Telephony.Sms.SEEN, 1)
                if (m.subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, m.subId)
            }
            val uri = runCatching { cr.insert(Telephony.Sms.CONTENT_URI, v) }.getOrNull() ?: continue
            restored++
            val newId = ContentUris.parseId(uri)
            // Some phones (e.g. Vivo) stamp restored messages with the current time: put the original back.
            val stored = cr.query(uri, arrayOf(Telephony.Sms.DATE), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else null }
            if (stored != null && stored != m.date) {
                runCatching {
                    cr.update(uri, ContentValues().apply {
                        put(Telephony.Sms.DATE, m.date)
                        put(Telephony.Sms.DATE_SENT, m.dateSent)
                    }, null, null)
                }
            }
            val threadId = cr.query(uri, arrayOf(Telephony.Sms.THREAD_ID), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: m.threadId
            if (threadId != m.threadId) carryOverride(m.threadId, threadId)
            db.meta().moveReminder(m.origId, newId, threadId)
            if (m.starred) db.meta().star(StarredMessage(newId, threadId, m.address, m.body, m.date))
        }
        db.meta().binDeleteBatches(batches.toList())
        restored
    }

    /**
     * A whole deleted chat comes back from Bin under a new thread id. Keep the user's "Move to" tab and pin
     * from the old chat, unless the new chat already has its own choice.
     */
    private suspend fun carryOverride(oldThreadId: Long, newThreadId: Long) {
        val old = db.meta().override(oldThreadId) ?: return
        if (old.tab == null && !old.pinned) return
        val cur = db.meta().override(newThreadId) ?: ThreadOverride(newThreadId)
        db.meta().setOverride(cur.copy(tab = cur.tab ?: old.tab, pinned = cur.pinned || old.pinned))
    }

    suspend fun deleteFromBin(batches: Collection<String>) = withContext(Dispatchers.IO) { db.meta().binDeleteBatches(batches.toList()) }
    suspend fun emptyBin() = withContext(Dispatchers.IO) { db.meta().binEmpty() }
    suspend fun purgeBin(): Int = withContext(Dispatchers.IO) {
        db.meta().binPurge(System.currentTimeMillis() - BIN_DAYS * 24L * 3_600_000L)
    }

    /** Stores an incoming SMS. Returns (uri, threadId). */
    suspend fun insertIncoming(address: String, body: String, sentAt: Long, subId: Int): Pair<Uri, Long>? =
        withContext(Dispatchers.IO) {
            val v = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.DATE_SENT, sentAt)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
                put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
                if (subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
            }
            val uri = cr.insert(Telephony.Sms.Inbox.CONTENT_URI, v) ?: return@withContext null
            val threadId = cr.query(uri, arrayOf(Telephony.Sms.THREAD_ID), null, null, null)
                ?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: threadIdFor(address)
            uri to threadId
        }

    suspend fun shouldBlock(address: String, body: String) = isBlocked(address, body)

    /** Blocks in Sift and, for phone numbers, in the phone's own block list (calls + SMS) when [phoneLevel]. */
    suspend fun blockSender(address: String, phoneLevel: Boolean) = withContext(Dispatchers.IO) {
        db.meta().block(BlockedSender(normalizeAddress(address)))
        if (phoneLevel && isPhoneNumber(address)) runCatching {
            if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                cr.insert(
                    android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, address) },
                )
            }
        }
    }

    suspend fun unblockSender(address: String) = withContext(Dispatchers.IO) {
        db.meta().unblock(normalizeAddress(address)); db.meta().unblock(address)
        if (isPhoneNumber(address)) runCatching {
            if (android.provider.BlockedNumberContract.canCurrentUserBlockNumbers(context)) {
                android.provider.BlockedNumberContract.unblock(context, address)
                val ten = address.filter(Char::isDigit).takeLast(10)
                if (ten.length == 10) {
                    android.provider.BlockedNumberContract.unblock(context, ten)
                    android.provider.BlockedNumberContract.unblock(context, "+91$ten")
                }
            }
        }
    }

    private fun isPhoneNumber(address: String) = address.none { it.isLetter() } && address.count { it.isDigit() } >= 6

    /** Moves promotional SMS older than [days] days to Bin as one "Auto-cleaned promotions" item. Starred ones stay. */
    private val KEEP_ON_PROMO_CLEANUP = setOf(MessageClassifier.Category.TRANSACTION, MessageClassifier.Category.BILL, MessageClassifier.Category.OTP)

    suspend fun cleanPromotions(days: Int): Int = withContext(Dispatchers.IO) {
        if (days <= 0 || !has(Manifest.permission.READ_SMS)) return@withContext 0
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        val starred = db.meta().starredIdsOnce().toSet()
        val overrides = db.meta().overrides().associateBy { it.threadId }
        val ids = cr.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
            "${Telephony.Sms.DATE} < ?", arrayOf(cutoff.toString()), null,
        ).mapAll { c ->
            val id = c.long(Telephony.Sms._ID)
            if (id in starred) return@mapAll null
            val sender = MessageClassifier.parseSender(c.str(Telephony.Sms.ADDRESS).orEmpty())
            if (sender.type != MessageClassifier.SenderType.BUSINESS) return@mapAll null
            val body = c.str(Telephony.Sms.BODY).orEmpty()
            val tab = overrides[c.long(Telephony.Sms.THREAD_ID)]?.tab?.let { runCatching { MessageClassifier.Tab.valueOf(it) }.getOrNull() }
                ?: MessageClassifier.tabFor(sender, body)
            if (tab != MessageClassifier.Tab.PROMOTIONS) return@mapAll null
            // A chat the user moved to Promotions can still carry bank alerts, bills and OTPs: never auto-bin those (Finance reads them).
            val category = MessageClassifier.classify(sender, body).category
            if (category in KEEP_ON_PROMO_CLEANUP) null else id
        }.filterNotNull()
        if (ids.isEmpty()) return@withContext 0
        val batch = "p-" + java.util.UUID.randomUUID()
        ids.chunked(400).forEach { chunk ->
            val inList = chunk.joinToString(",")
            moveToBin("${Telephony.Sms._ID} IN ($inList)", emptyArray(), batch, wholeChat = false)
            runCatching { cr.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms._ID} IN ($inList)", null) }
        }
        ids.size
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun sims(): List<SimInfo> {
        if (!has(Manifest.permission.READ_PHONE_STATE)) return emptyList()
        return runCatching {
            val sm = context.getSystemService(SubscriptionManager::class.java)
            sm.activeSubscriptionInfoList.orEmpty().map {
                val name = it.displayName?.toString()?.trim().orEmpty()
                    .ifEmpty { it.carrierName?.toString()?.trim().orEmpty() }
                    .ifEmpty { "SIM" }
                SimInfo(it.subscriptionId, it.simSlotIndex, name)
            }
        }.getOrDefault(emptyList())
    }

    @Suppress("DEPRECATION")
    private fun smsManager(subId: Int?): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subId != null && subId >= 0) base.createForSubscriptionId(subId) else base
        } else {
            if (subId != null && subId >= 0) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }

    /** Sends an SMS and records it in the Sent box; status is updated by [SmsStatusReceiver]. */
    suspend fun send(address: String, body: String, subId: Int? = null): Uri? = withContext(Dispatchers.IO) {
        val v = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_OUTBOX)
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING)
            if (subId != null && subId >= 0) put(Telephony.Sms.SUBSCRIPTION_ID, subId)
        }
        val uri = cr.insert(Telephony.Sms.Outbox.CONTENT_URI, v) ?: return@withContext null
        val manager = smsManager(subId)
        val parts = manager.divideMessage(body)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val sent = ArrayList<PendingIntent>()
        val delivered = ArrayList<PendingIntent?>()
        parts.indices.forEach { i ->
            val si = Intent(context, SmsStatusReceiver::class.java)
                .setAction(SmsStatusReceiver.ACTION_SENT).setData(uri)
                .putExtra(SmsStatusReceiver.EXTRA_PART, i).putExtra(SmsStatusReceiver.EXTRA_PARTS, parts.size)
            sent += PendingIntent.getBroadcast(context, i, si, flags)
            delivered += if (i == parts.lastIndex) PendingIntent.getBroadcast(
                context, 1000 + i,
                Intent(context, SmsStatusReceiver::class.java).setAction(SmsStatusReceiver.ACTION_DELIVERED).setData(uri),
                flags,
            ) else null
        }
        try {
            if (parts.size == 1) manager.sendTextMessage(address, null, body, sent[0], delivered[0])
            else manager.sendMultipartTextMessage(address, null, parts, sent, delivered)
        } catch (e: Exception) {
            markSendResult(uri, success = false)
        }
        uri
    }

    fun markSendResult(uri: Uri, success: Boolean) {
        val v = ContentValues().apply {
            put(Telephony.Sms.TYPE, if (success) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED)
            if (!success) put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_FAILED)
        }
        runCatching { cr.update(uri, v, null, null) }
    }

    fun markDelivered(uri: Uri) {
        val v = ContentValues().apply { put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_COMPLETE) }
        runCatching { cr.update(uri, v, null, null) }
    }

    fun currentType(uri: Uri): Int? =
        cr.query(uri, arrayOf(Telephony.Sms.TYPE), null, null, null)?.use { if (it.moveToFirst()) it.getInt(0) else null }

    /** Deletes OTP messages older than [retentionHours]. Starred messages are kept. */
    suspend fun deleteOldOtps(retentionHours: Int): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionHours * 3_600_000L
        val windowStart = cutoff - 30L * 24 * 3_600_000L // only scan the last month for speed
        val starred = db.meta().starredIdsOnce().toSet()
        val ids = cr.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY),
            "${Telephony.Sms.DATE} < ? AND ${Telephony.Sms.DATE} > ?", arrayOf(cutoff.toString(), windowStart.toString()), null,
        ).mapAll { c ->
            val id = c.long(Telephony.Sms._ID)
            val r = MessageClassifier.classify(
                MessageClassifier.parseSender(c.str(Telephony.Sms.ADDRESS).orEmpty()), c.str(Telephony.Sms.BODY).orEmpty(),
            )
            if (r.category == MessageClassifier.Category.OTP && id !in starred) id else null
        }.filterNotNull()
        ids.sumOf { id -> runCatching { cr.delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id), null, null) }.getOrDefault(0) }
    }
}

// Compiled once (were rebuilt on every call).
private val RX_SMSREPOSITORY_0 = Regex("[^a-z]")

/** One cached value per id, recomputed only when its key (e.g. latest message date + text) changes. Thread-safe. */
class KeyedCache<I : Any, V> {
    private val map = ConcurrentHashMap<I, Pair<String, V>>()
    fun get(id: I, key: String, compute: () -> V): V {
        map[id]?.let { (k, v) -> if (k == key) return v }
        return compute().also { map[id] = key to it }
    }
}
