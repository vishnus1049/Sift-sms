package app.sift.sms.receiver

import app.sift.sms.data.ChatState
import app.sift.sms.widget.OtpWidget
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.widget.Toast
import androidx.core.app.RemoteInput
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.ScamDetector
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import app.sift.sms.ui.MainActivity
import app.sift.sms.work.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Runs [block] off the main thread while keeping the broadcast alive. */
private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try { block() } finally { pending.finish() }
    }
}

/** Incoming SMS (only delivered to the default SMS app). */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return
        val address = parts[0].displayOriginatingAddress ?: parts[0].originatingAddress ?: return
        val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody.orEmpty() }
        val sentAt = parts[0].timestampMillis
        val subId = intent.getIntExtra("subscription", intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", -1))

        runAsync {
            val app = context.sift
            val (uri, threadId) = app.repo.insertIncoming(address, body, sentAt, subId) ?: return@runAsync
            if (app.repo.shouldBlock(address, body)) return@runAsync // stored silently in Spam
            val smsId = uri.lastPathSegment?.toLongOrNull()
            smsId?.let { id ->
                runCatching { Reminders.process(context, id, threadId, address, body, System.currentTimeMillis()) }
            }

            val sender = MessageClassifier.parseSender(address)
            val result = MessageClassifier.classify(sender, body)
            val tab = app.db.meta().override(threadId)?.tab
                ?.let { runCatching { MessageClassifier.Tab.valueOf(it) }.getOrNull() }
                ?: MessageClassifier.tabFor(sender, body)
            val title = app.repo.businessName(address, sender)?.takeIf { sender.type == MessageClassifier.SenderType.BUSINESS }
                ?: sender.header ?: app.repo.contactName(address) ?: address
            val prefs = app.settings.current

            val scam = if (!prefs.scamGuard) null else ScamDetector.check(sender, body, isContact = app.repo.contactName(address) != null)
            // Auto-block: clear, high-risk scams from unknown numbers go straight to Spam without a notification.
            if (scam != null && prefs.autoBlockScams && scam.score >= 6 && app.repo.contactName(address) == null) {
                app.repo.blockSender(address, phoneLevel = false)
                return@runAsync
            }
            // A new message brings an archived chat back to the inbox.
            app.db.meta().override(threadId)?.takeIf { it.archived }?.let { app.db.meta().setOverride(it.copy(archived = false)) }
            val otp = result.otp
            if (otp != null && prefs.otpAutoCopy && scam == null) {
                Handler(Looper.getMainLooper()).post { Notifier.copyToClipboard(context, "OTP", otp) }
            }
            if (otp != null) OtpWidget.refresh(context)
            if (ChatState.isMuted(threadId)) return@runAsync // muted chat: stored, no notification
            Notifier.showIncoming(context, threadId, address, title, body, tab, result, prefs.silentPromotions, smsId, scam, prefs.hideOtpOnLock, prefs.lockScreenHide == "ALL")
        }
    }
}

/** Incoming MMS notification (M-Notification.ind) → download in the background. */
class MmsWapPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        app.sift.sms.mms.MmsDownloader.onWapPush(context, intent)
    }
}

/** Sent / delivered callbacks for outgoing SMS. */
class SmsStatusReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_SENT = "app.sift.sms.SENT"
        const val ACTION_DELIVERED = "app.sift.sms.DELIVERED"
        const val EXTRA_PART = "part"
        const val EXTRA_PARTS = "parts"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val uri = intent.data ?: return
        val repo = context.sift.repo
        val ok = resultCode == Activity.RESULT_OK
        when (intent.action) {
            ACTION_SENT -> {
                val part = intent.getIntExtra(EXTRA_PART, 0)
                val parts = intent.getIntExtra(EXTRA_PARTS, 1)
                if (!ok) repo.markSendResult(uri, success = false)
                else if (part == parts - 1 && repo.currentType(uri) != Telephony.Sms.MESSAGE_TYPE_FAILED) {
                    repo.markSendResult(uri, success = true)
                }
            }
            ACTION_DELIVERED -> if (ok) repo.markDelivered(uri)
        }
    }
}

/** Notification buttons: Copy OTP, Mark read, inline Reply. */
class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_COPY_OTP = "app.sift.sms.COPY_OTP"
        const val ACTION_MARK_READ = "app.sift.sms.MARK_READ"
        const val ACTION_REPLY = "app.sift.sms.REPLY"
        const val ACTION_MARK_DONE = "app.sift.sms.MARK_DONE"
        const val ACTION_DELETE_SMS = "app.sift.sms.DELETE_SMS"
        const val ACTION_BLOCK = "app.sift.sms.BLOCK"
        const val EXTRA_SMS_ID = "sms_id"
        const val EXTRA_DEADLINE = "deadline"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_OTP = "otp"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val threadId = intent.getLongExtra(MainActivity.EXTRA_THREAD_ID, -1)
        val repo = context.sift.repo
        when (intent.action) {
            ACTION_COPY_OTP -> {
                val otp = intent.getStringExtra(EXTRA_OTP) ?: return
                Notifier.copyToClipboard(context, "OTP", otp)
                // Keep the notification but swap Copy for Dismiss; swiping still clears it.
                Notifier.showOtpCopied(
                    context, threadId,
                    intent.getStringExtra(EXTRA_ADDRESS).orEmpty(),
                    intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    intent.getStringExtra(EXTRA_BODY).orEmpty(),
                    otp,
                    intent.getLongExtra(EXTRA_SMS_ID, -1L).takeIf { it > 0 },
                    deadline = intent.getLongExtra(EXTRA_DEADLINE, 0L), // keep counting down from the original time
                )
            }
            ACTION_MARK_READ -> {
                Notifier.cancel(context, threadId)
                runAsync { repo.markRead(threadId) }
            }
            ACTION_BLOCK -> {
                val address = intent.getStringExtra(EXTRA_ADDRESS) ?: return
                Notifier.cancel(context, threadId)
                runAsync {
                    repo.blockSender(address, context.sift.settings.current.phoneBlock)
                    repo.markRead(threadId)
                }
                Toast.makeText(context, "Sender blocked", Toast.LENGTH_SHORT).show()
            }
            ACTION_DELETE_SMS -> {
                val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1)
                Notifier.cancel(context, threadId)
                if (smsId > 0) runAsync { repo.deleteMessage(smsId) }
                Toast.makeText(context, "Moved to Bin", Toast.LENGTH_SHORT).show()
            }
            ACTION_MARK_DONE -> {
                val smsId = intent.getLongExtra(EXTRA_SMS_ID, -1)
                androidx.core.app.NotificationManagerCompat.from(context).cancel(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0))
                app.sift.sms.work.Reminders.cancel(context, smsId)
                runAsync { context.sift.db.meta().setDone(smsId, true) }
            }
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()
                val address = intent.getStringExtra(EXTRA_ADDRESS)
                if (text.isNullOrBlank() || address == null) return
                runAsync {
                    repo.send(address, text)
                    repo.markRead(threadId)
                    Notifier.cancel(context, threadId)
                }
            }
        }
    }
}
