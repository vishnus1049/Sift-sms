package app.sift.sms.mms

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Incoming MMS flow:
 *  WAP_PUSH_DELIVER (M-Notification.ind) → SmsManager.downloadMultimediaMessage →
 *  [MmsDownloadedReceiver] parses M-Retrieve.conf → writes it into the system MMS store → notifies.
 */
object MmsDownloader {
    const val ACTION_DOWNLOADED = "app.sift.sms.MMS_DOWNLOADED"
    const val ACTION_RETRY = "app.sift.sms.MMS_RETRY"
    private const val EXTRA_FILE = "file"
    private const val EXTRA_LOCATION = "location"
    private const val EXTRA_TX = "tx"
    private const val EXTRA_FROM = "from"
    private const val EXTRA_SUB = "sub"
    const val AUTHORITY_SUFFIX = ".mmsfiles"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Suppress("DEPRECATION")
    private fun smsManager(context: Context, subId: Int): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val base = context.getSystemService(SmsManager::class.java)
            if (subId >= 0) base.createForSubscriptionId(subId) else base
        } else {
            if (subId >= 0) SmsManager.getSmsManagerForSubscriptionId(subId) else SmsManager.getDefault()
        }

    /** The telephony process writes/reads the PDU file through this URI. */
    private fun grant(context: Context, uri: Uri) {
        runCatching {
            context.grantUriPermission(
                "com.android.phone", uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun onWapPush(context: Context, intent: Intent) {
        val data = intent.getByteArrayExtra("data") ?: return
        val subId = intent.getIntExtra("subscription", intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1))
        val pdu = runCatching { MmsPdu.parse(data) }.getOrNull() ?: return
        if (pdu.messageType != MmsPdu.TYPE_NOTIFICATION_IND) return
        val location = pdu.contentLocation ?: return
        download(context, location, pdu.transactionId.orEmpty(), pdu.from.orEmpty(), subId)
    }

    fun download(context: Context, location: String, transactionId: String, from: String, subId: Int) {
        val dir = File(context.cacheDir, "mms").apply { mkdirs() }
        val file = File(dir, "dl-${System.currentTimeMillis()}.pdu")
        file.createNewFile()
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        grant(context, uri)
        val done = Intent(context, MmsDownloadedReceiver::class.java)
            .setAction(ACTION_DOWNLOADED)
            .putExtra(EXTRA_FILE, file.absolutePath)
            .putExtra(EXTRA_LOCATION, location)
            .putExtra(EXTRA_TX, transactionId)
            .putExtra(EXTRA_FROM, from)
            .putExtra(EXTRA_SUB, subId)
        val pi = PendingIntent.getBroadcast(
            context, file.name.hashCode(), done,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        try {
            smsManager(context, subId).downloadMultimediaMessage(context, location, uri, null, pi)
        } catch (e: Exception) {
            file.delete()
            notifyFailed(context, location, transactionId, from, subId)
        }
    }

    private fun notifyFailed(context: Context, location: String, tx: String, from: String, subId: Int) {
        val retry = PendingIntent.getBroadcast(
            context, location.hashCode(),
            Intent(context, MmsDownloadedReceiver::class.java).setAction(ACTION_RETRY)
                .putExtra(EXTRA_LOCATION, location).putExtra(EXTRA_TX, tx).putExtra(EXTRA_FROM, from).putExtra(EXTRA_SUB, subId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        Notifier.showMmsFailed(context, location.hashCode(), from, retry)
    }

    internal fun onResult(context: Context, intent: Intent, resultCode: Int, finished: () -> Unit) {
        try { handleResult(context, intent, resultCode, finished) } catch (e: Exception) { finished() }
    }

    private fun handleResult(context: Context, intent: Intent, resultCode: Int, finished: () -> Unit) {
        val location = intent.getStringExtra(EXTRA_LOCATION) ?: return finished()
        val tx = intent.getStringExtra(EXTRA_TX).orEmpty()
        val from = intent.getStringExtra(EXTRA_FROM).orEmpty()
        val subId = intent.getIntExtra(EXTRA_SUB, -1)
        if (intent.action == ACTION_RETRY) {
            Notifier.cancelId(context, location.hashCode())
            download(context, location, tx, from, subId)
            return finished()
        }
        val file = File(intent.getStringExtra(EXTRA_FILE) ?: return finished())
        if (resultCode != Activity.RESULT_OK || !file.exists() || file.length() == 0L) {
            file.delete()
            notifyFailed(context, location, tx, from, subId)
            return finished()
        }
        scope.launch {
            try {
                val pdu = MmsPdu.parse(file.readBytes())
                val (threadId, body) = persist(context, pdu, subId, fallbackFrom = from)
                acknowledge(context, pdu.transactionId ?: tx, subId)
                val sender = MessageClassifier.parseSender(pdu.from ?: from)
                val title = sender.header ?: context.sift.repo.contactName(pdu.from ?: from) ?: (pdu.from ?: from)
                val tab = MessageClassifier.tabFor(sender, body)
                Notifier.showIncoming(
                    context, threadId, pdu.from ?: from, title, body, tab,
                    MessageClassifier.Result(MessageClassifier.Category.PERSONAL),
                    context.sift.settings.current.silentPromotions,
                )
            } catch (e: Exception) {
                notifyFailed(context, location, tx, from, subId)
            } finally {
                file.delete()
                finished()
            }
        }
    }

    /** Tells the carrier the message was retrieved (M-NotifyResp.ind). Best effort. */
    private fun acknowledge(context: Context, tx: String, subId: Int) {
        if (tx.isEmpty()) return
        runCatching {
            val dir = File(context.cacheDir, "mms").apply { mkdirs() }
            val f = File(dir, "ack-${System.currentTimeMillis()}.pdu").apply { writeBytes(MmsPdu.notifyResp(tx)) }
            val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, f)
            grant(context, uri)
            smsManager(context, subId).sendMultimediaMessage(context, uri, null, null, null)
        }
    }

    /** Writes a retrieved MMS into the Android MMS store. Returns (threadId, preview text). */
    private fun persist(context: Context, pdu: MmsPdu.Pdu, subId: Int, fallbackFrom: String): Pair<Long, String> {
        val cr = context.contentResolver
        val from = pdu.from?.takeIf { it.isNotBlank() } ?: fallbackFrom
        val threadId = Telephony.Threads.getOrCreateThreadId(context, from)
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(Telephony.Mms.THREAD_ID, threadId)
            put(Telephony.Mms.DATE, now / 1000)
            put(Telephony.Mms.DATE_SENT, pdu.dateSeconds ?: (now / 1000))
            put(Telephony.Mms.MESSAGE_BOX, Telephony.Mms.MESSAGE_BOX_INBOX)
            put(Telephony.Mms.READ, 0)
            put(Telephony.Mms.SEEN, 0)
            put(Telephony.Mms.MESSAGE_TYPE, MmsPdu.TYPE_RETRIEVE_CONF)
            put(Telephony.Mms.MMS_VERSION, pdu.version ?: 0x12)
            put(Telephony.Mms.CONTENT_TYPE, pdu.contentType ?: "application/vnd.wap.multipart.related")
            pdu.subject?.let { put(Telephony.Mms.SUBJECT, it); put(Telephony.Mms.SUBJECT_CHARSET, 106) }
            pdu.messageId?.let { put(Telephony.Mms.MESSAGE_ID, it) }
            pdu.transactionId?.let { put(Telephony.Mms.TRANSACTION_ID, it) }
            pdu.messageSize?.let { put(Telephony.Mms.MESSAGE_SIZE, it) }
            if (subId >= 0) put(Telephony.Mms.SUBSCRIPTION_ID, subId)
        }
        val msgUri = cr.insert(Telephony.Mms.Inbox.CONTENT_URI, values) ?: error("MMS insert failed")
        val msgId = msgUri.lastPathSegment ?: error("No MMS id")

        fun addr(address: String, type: Int) = cr.insert(
            Uri.parse("content://mms/$msgId/addr"),
            ContentValues().apply {
                put(Telephony.Mms.Addr.ADDRESS, address)
                put(Telephony.Mms.Addr.TYPE, type)
                put(Telephony.Mms.Addr.CHARSET, 106)
            },
        )
        addr(from, 137) // PduHeaders.FROM
        pdu.to.forEach { addr(it, 151) } // PduHeaders.TO
        pdu.cc.forEach { addr(it, 130) } // PduHeaders.CC

        val texts = mutableListOf<String>()
        var images = 0
        pdu.parts.forEachIndexed { i, part ->
            val pv = ContentValues().apply {
                put(Telephony.Mms.Part.MSG_ID, msgId)
                put(Telephony.Mms.Part.SEQ, i)
                put(Telephony.Mms.Part.CONTENT_TYPE, part.contentType)
                part.name?.let { put(Telephony.Mms.Part.NAME, it); put(Telephony.Mms.Part.CONTENT_LOCATION, it) }
                part.contentId?.let { put(Telephony.Mms.Part.CONTENT_ID, "<$it>") }
                if (part.isText || part.contentType == "application/smil") {
                    put(Telephony.Mms.Part.CHARSET, 106)
                    put(Telephony.Mms.Part.TEXT, part.text())
                }
            }
            val partUri = cr.insert(Uri.parse("content://mms/$msgId/part"), pv) ?: return@forEachIndexed
            if (part.isText) {
                texts += part.text()
            } else if (part.contentType != "application/smil") {
                cr.openOutputStream(partUri)?.use { it.write(part.data) }
                if (part.contentType.startsWith("image/")) images++
            }
        }
        val preview = buildString {
            pdu.subject?.takeIf { it.isNotBlank() }?.let { append(it).append(": ") }
            append(texts.joinToString(" ").trim())
            if (images > 0) { if (isNotEmpty()) append(" "); append(if (images == 1) "📷 Photo" else "📷 $images photos") }
        }.ifBlank { "Multimedia message" }
        return threadId to preview
    }
}

/** Receives the download result (and the Retry action from the failure notification). */
class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        MmsDownloader.onResult(context, intent, resultCode) { pending.finish() }
    }
}
