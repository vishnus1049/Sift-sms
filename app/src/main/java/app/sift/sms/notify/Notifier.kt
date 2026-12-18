package app.sift.sms.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.widget.RemoteViews
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.sift.sms.R
import app.sift.sms.classify.Extractors
import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.classify.MessageClassifier.Result
import app.sift.sms.classify.MessageClassifier.Tab
import app.sift.sms.data.Reminder
import app.sift.sms.receiver.NotificationActionReceiver
import app.sift.sms.ui.MainActivity
import app.sift.sms.sift

object Notifier {
    const val CH_PERSONAL = "personal"
    const val CH_OTP = "otp"
    const val CH_TXN = "transactions"
    const val CH_PROMO = "promotions"
    const val CH_SYSTEM = "system"
    const val CH_REMINDER = "reminders"
    const val KEY_REPLY = "reply_text"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(CH_PERSONAL, "Personal messages", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CH_OTP, "OTPs", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CH_TXN, "Transactions & bills", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CH_PROMO, "Promotions", NotificationManager.IMPORTANCE_MIN),
            NotificationChannel(CH_SYSTEM, "App status", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CH_REMINDER, "Bill & trip reminders", NotificationManager.IMPORTANCE_HIGH),
        ).forEach(nm::createNotificationChannel)
    }

    private fun canNotify(context: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openThreadIntent(context: Context, threadId: Long, messageId: Long? = null): PendingIntent =
        PendingIntent.getActivity(
            context, threadId.toInt(),
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_THREAD)
                .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
                .apply { messageId?.let { putExtra(MainActivity.EXTRA_MESSAGE_ID, it) } }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun action(context: Context, action: String, threadId: Long, extras: Intent.() -> Unit = {}, mutable: Boolean = false): PendingIntent {
        val i = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .putExtra(MainActivity.EXTRA_THREAD_ID, threadId)
            .apply(extras)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getBroadcast(context, (threadId.toInt() * 10) + action.hashCode() % 10, i, flags)
    }

    fun showIncoming(
        context: Context,
        threadId: Long,
        address: String,
        title: String,
        body: String,
        tab: Tab,
        result: Result,
        silentPromotions: Boolean,
        smsId: Long? = null,
        scam: app.sift.sms.classify.ScamDetector.Risk? = null,
        hideOtpOnLock: Boolean = true,
        hideAllOnLock: Boolean = false,
    ) {
        if (!canNotify(context)) return
        val channel = when {
            result.category == Category.OTP -> CH_OTP
            tab == Tab.PERSONAL -> CH_PERSONAL
            // Money alerts keep the Transactions channel even in a chat moved to Promotions (card debits must not go silent).
            tab == Tab.PROMOTIONS && result.category != Category.TRANSACTION -> CH_PROMO
            else -> CH_TXN
        }
        if (channel == CH_PROMO && silentPromotions) return

        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openThreadIntent(context, threadId, smsId))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setWhen(System.currentTimeMillis())
            .addAction(0, "Mark read", action(context, NotificationActionReceiver.ACTION_MARK_READ, threadId))

        if (result.otp != null) {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(context).notify(threadId.toInt(), buildOtp(
                context, threadId, address, title, body, result.otp, smsId, copied = false, hideOnLock = hideOtpOnLock,
                deadline = otpDeadline(context.sift.settings.current.otpNotifClearMin, System.currentTimeMillis(), app.sift.sms.classify.OtpValidity.minutes(body)),
            ))
            return
        }
        if (scam == null && tab != Tab.PERSONAL) {
            Extractors.mandate(body)?.let { m ->
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(context).notify(threadId.toInt(), buildMandate(context, threadId, title, body, m, smsId, hideAllOnLock))
                return
            }
        }
        if (scam == null && tab != Tab.PERSONAL && result.category != Category.PROMOTION) {
            val header = app.sift.sms.classify.MessageClassifier.parseSender(address).header
            Extractors.delivery(body, header)?.let { d ->
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(context).notify(threadId.toInt(), buildDelivery(context, threadId, title, body, d, smsId, hideAllOnLock))
                return
            }
        }
        if (scam == null && tab != Tab.PERSONAL && result.category == Category.TRANSACTION) {
            Extractors.transaction(body)?.let { t ->
                val bank = Extractors.prettyHeader(title)
                val isPending = result.money?.direction == app.sift.sms.classify.MessageClassifier.Direction.PENDING
                val amount = (if (isPending) "↻ " else if (t.debit) "− " else "+ ") + Extractors.formatAmount(t.amount, t.currency)
                val mode = Extractors.paymentMode(body)
                val heading = SpannableStringBuilder().apply {
                    append(amount, ForegroundColorSpan(if (isPending) 0xFF1E88E5.toInt() else if (t.debit) 0xFFE5533D.toInt() else 0xFF2E9E5B.toInt()), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    mode?.let { append("  $it") }
                }
                val line = buildString {
                    append(if (t.debit) "From " else "To ")
                    append(bank)
                    t.accountTail?.let { append(if (t.isCard) " card ••$it" else " ••$it") }
                    t.merchant?.let { append(if (t.debit) " → $it" else " ← $it") }
                    t.balance?.let { append(if (t.balanceIsLimit) " · Limit ${inr(it)}" else " · Bal ${inr(it)}") }
                }
                b.setContentTitle(heading)
                b.setContentText(line)
                b.setSubText(bank)
                // Samsung / Android 12+ drop colour spans in the standard title, so draw it ourselves.
                // Refund "initiated" / "will be credited": blue, no + sign — it's information, not money received yet.
                val pending = result.money?.direction == app.sift.sms.classify.MessageClassifier.Direction.PENDING
                val cardPay = t.cardPay
                val color = when { pending || cardPay -> 0xFF1E88E5.toInt(); t.debit -> 0xFFE5533D.toInt(); else -> 0xFF2E9E5B.toInt() }
                val shortBank = bank.removeSuffix(" Bank")
                val acct = shortBank + (t.accountTail?.let { " XX$it" } ?: "")
                val who = t.merchant ?: (bank + (t.accountTail?.let { if (t.isCard) " Card XX$it" else " A/c XX$it" } ?: ""))
                val amountText = (if (cardPay) "✓ " else if (pending) "" else if (t.debit) "- " else "+ ") + Extractors.formatAmount(t.amount, t.currency).replace("₹", "₹ ")
                val sub = (if (t.debit) "From " else "To ") + acct +
                    (mode?.let { " · $it" } ?: "") +
                    (t.balance?.let { if (t.balanceIsLimit) " · Limit ${inr(it)}" else " · Bal ${inr(it)}" } ?: "")
                fun views(expanded: Boolean) = RemoteViews(context.packageName, R.layout.notif_txn).apply {
                    setTextViewText(R.id.tx_amount, amountText)
                    setTextColor(R.id.tx_amount, color)
                    setTextViewText(
                        R.id.tx_title,
                        when {
                            cardPay -> "paid · $shortBank Credit Card" + (t.accountTail?.let { " XX$it" } ?: "")
                            pending -> if (RX_NOTIFIER_0.containsMatchIn(body)) "Refund initiated" else "Credit in process"
                            t.debit || t.merchant != null -> who
                            else -> "$who 🎉"
                        },
                    )
                    if (pending) setTextViewText(R.id.tx_sub, "From ${Extractors.prettyHeader(title)} · not credited yet")
                    setTextViewText(
                        R.id.tx_sub,
                        if (cardPay) "Card bill payment" + (if (RX_BBPS.containsMatchIn(body)) " · via BBPS" else mode?.let { " · via $it" } ?: "")
                        else sub,
                    )
                    if (expanded) {
                        setTextViewText(R.id.tx_body, body)
                        setViewVisibility(R.id.tx_body, android.view.View.VISIBLE)
                    }
                }
                b.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                b.setCustomContentView(views(false))
                b.setCustomHeadsUpContentView(views(false))
                b.setCustomBigContentView(views(true))
            }
        }
        if (scam != null) {
            b.setContentTitle("⚠ Possible scam · $title")
            b.setContentText("${scam.reason}. Don't click links or share OTPs.")
            b.setStyle(NotificationCompat.BigTextStyle().bigText("${scam.reason}. Don't click links or share OTPs.\n\n$body"))
            b.addAction(0, "Block", action(context, NotificationActionReceiver.ACTION_BLOCK, threadId, { putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address) }))
        }
        if (tab == Tab.PERSONAL && result.otp == null) {
            val remoteInput = RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build()
            val reply = NotificationCompat.Action.Builder(
                0, "Reply",
                action(context, NotificationActionReceiver.ACTION_REPLY, threadId, { putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address) }, mutable = true),
            ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()
            b.addAction(reply)
        }
        b.lockPrivacy(context, hideAllOnLock)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(threadId.toInt(), b.build())
    }

    /** "Hide on lock screen: All messages": the lock screen shows only "Sift SMS · New message". */
    private fun NotificationCompat.Builder.lockPrivacy(context: Context, hide: Boolean): NotificationCompat.Builder {
        if (!hide) return this
        setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        setPublicVersion(
            NotificationCompat.Builder(context, CH_PERSONAL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Sift SMS")
                .setContentText("New message · unlock to read")
                .build(),
        )
        return this
    }

    /** Autopay / e-mandate notice: blue amount, "Mandate (recurring payment)", merchant · date · bank. */
    private fun buildMandate(
        context: Context, threadId: Long, title: String, body: String, m: Extractors.MandateInfo, smsId: Long?, hideAll: Boolean = false,
    ): android.app.Notification {
        val blue = 0xFF1E88E5.toInt()
        val bank = Extractors.prettyHeader(title).removeSuffix(" Bank")
        val whenText = m.date?.let { java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH).format(it) }
        val sub = listOfNotNull(
            m.merchant,
            whenText?.let { "on $it" },
            if (m.viaUpi) "UPI via $bank" else "from $bank" + (m.accountTail?.let { " XX$it" } ?: ""),
        ).joinToString(" · ")
        fun views(expanded: Boolean) = RemoteViews(context.packageName, R.layout.notif_txn).apply {
            setTextViewText(R.id.tx_amount, inr(m.amount).replace("₹", "₹ "))
            setTextColor(R.id.tx_amount, blue)
            setTextViewText(R.id.tx_title, "Mandate (recurring payment)")
            setTextViewText(R.id.tx_sub, sub)
            if (expanded) {
                setTextViewText(R.id.tx_body, body)
                setViewVisibility(R.id.tx_body, android.view.View.VISIBLE)
            }
        }
        val heading = SpannableStringBuilder().apply {
            append("↻ " + inr(m.amount), ForegroundColorSpan(blue), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("  Autopay")
        }
        return NotificationCompat.Builder(context, CH_TXN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(heading)
            .setContentText(sub)
            .setSubText(Extractors.prettyHeader(title))
            .setContentIntent(openThreadIntent(context, threadId, smsId))
            .setAutoCancel(true)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views(false))
            .setCustomHeadsUpContentView(views(false))
            .setCustomBigContentView(views(true))
            .addAction(0, "Mark read", action(context, NotificationActionReceiver.ACTION_MARK_READ, threadId))
            .lockPrivacy(context, hideAll)
            .build()
    }

    private val LINK = Regex("""(https?://\S+|\b(?:[a-z0-9-]+\.)+(?:in|com|co|me|ly|io|app|to|gl)/\S+)""", RegexOption.IGNORE_CASE)

    /** Shipment update like SMS Organizer: "Delivered 📦 FN1157…" / "AJIO order" with a TRACK button. */
    private fun buildDelivery(
        context: Context, threadId: Long, title: String, body: String, d: Extractors.DeliveryInfo, smsId: Long?, hideAll: Boolean = false,
    ): android.app.Notification {
        val merchant = d.merchant ?: Extractors.prettyHeader(title)
        val statusColor = when (d.status) {
            Extractors.DeliveryStatus.DELIVERED -> 0xFF2E9E5B.toInt()
            Extractors.DeliveryStatus.CANCELLED, Extractors.DeliveryStatus.RETURNED -> 0xFFE5533D.toInt()
            Extractors.DeliveryStatus.OUT_FOR_DELIVERY -> 0xFFF08C00.toInt()
            else -> context.getColor(R.color.notif_accent)
        }
        val sub = listOfNotNull(
            "$merchant order",
            d.item,
            d.eta?.let { if (d.status != Extractors.DeliveryStatus.DELIVERED) "arriving " + app.sift.sms.work.Reminders.whenText(it.toEpochDay()) else null },
        ).joinToString(" · ")
        val link = LINK.find(body)?.value?.trimEnd('.', ',', ')')?.let { if (it.startsWith("http", true)) it else "https://$it" }
        val open = openThreadIntent(context, threadId, smsId)
        val track = link?.let {
            PendingIntent.getActivity(
                context, (threadId.toInt() * 10) + 7,
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val views = RemoteViews(context.packageName, R.layout.notif_delivery).apply {
            setTextViewText(R.id.dl_status, d.status.label)
            setTextColor(R.id.dl_status, statusColor)
            setTextViewText(R.id.dl_order, d.orderId ?: "")
            setTextViewText(R.id.dl_sub, sub)
            setTextViewText(R.id.dl_button, if (track != null) "TRACK" else "VIEW")
            setOnClickPendingIntent(R.id.dl_button, track ?: open)
        }
        val heading = SpannableStringBuilder().apply {
            append(d.status.label, ForegroundColorSpan(statusColor), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            d.orderId?.let { append(" · $it") }
        }
        val b = NotificationCompat.Builder(context, CH_TXN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(heading)
            .setContentText(sub)
            .setSubText(merchant)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(views)
            .setCustomHeadsUpContentView(views)
            .setCustomBigContentView(
                RemoteViews(context.packageName, R.layout.notif_otp_expanded).apply {
                    setTextViewText(R.id.exp_title, heading)
                    setTextViewText(R.id.exp_body, body)
                },
            )
            .addAction(0, "Mark read", action(context, NotificationActionReceiver.ACTION_MARK_READ, threadId))
        if (track != null) b.addAction(0, "Track", track)
        b.lockPrivacy(context, hideAll)
        return b.build()
    }

    /**
     * OTP notification. Collapsed: big code with Copy and Delete. After the first Copy it is re-posted
     * silently with Copy replaced by Dismiss; swiping it away still works.
     */
    private fun buildOtp(
        context: Context, threadId: Long, address: String, title: String, body: String,
        otp: String, smsId: Long?, copied: Boolean, hideOnLock: Boolean = true, deadline: Long = 0L,
    ): android.app.Notification {
        val copy = action(context, NotificationActionReceiver.ACTION_COPY_OTP, threadId, {
            putExtra(NotificationActionReceiver.EXTRA_DEADLINE, deadline)
            putExtra(NotificationActionReceiver.EXTRA_OTP, otp)
            putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
            putExtra(NotificationActionReceiver.EXTRA_TITLE, title)
            putExtra(NotificationActionReceiver.EXTRA_BODY, body)
            putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId ?: -1L)
        })
        val dismiss = action(context, NotificationActionReceiver.ACTION_MARK_READ, threadId)
        val collapsed = RemoteViews(context.packageName, R.layout.notif_otp_collapsed).apply {
            setTextViewText(R.id.otp_code, otp)
            setTextViewText(R.id.otp_from, if (copied) "Copied · OTP from $title" else "OTP from $title")
            if (copied) {
                setImageViewResource(R.id.otp_copy_icon, R.drawable.ic_notif_close)
                setTextViewText(R.id.otp_copy_label, "Dismiss")
                setOnClickPendingIntent(R.id.otp_copy, dismiss)
            } else {
                setOnClickPendingIntent(R.id.otp_copy, copy)
            }
            if (smsId != null && smsId > 0) {
                setOnClickPendingIntent(
                    R.id.otp_delete,
                    action(context, NotificationActionReceiver.ACTION_DELETE_SMS, threadId, { putExtra(NotificationActionReceiver.EXTRA_SMS_ID, smsId) }),
                )
            } else {
                setViewVisibility(R.id.otp_delete, android.view.View.GONE)
            }
        }
        val left = deadline - System.currentTimeMillis()
        if (deadline > 0L && left > 0L) collapsed.apply {
            setViewVisibility(R.id.otp_timer, android.view.View.VISIBLE)
            setChronometer(R.id.otp_timer, android.os.SystemClock.elapsedRealtime() + left, "%s", true)
            setChronometerCountDown(R.id.otp_timer, true)
        }
        val expanded = RemoteViews(context.packageName, R.layout.notif_otp_expanded).apply {
            setTextViewText(R.id.exp_title, "OTP $otp · $title")
            setTextViewText(R.id.exp_body, body)
        }
        val b = NotificationCompat.Builder(context, CH_OTP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("OTP $otp · $title")
            .setContentText(body)
            .setContentIntent(openThreadIntent(context, threadId, smsId))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setOnlyAlertOnce(true)
            .setSilent(copied)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setCustomHeadsUpContentView(collapsed)
        // Clears itself at the deadline; Android shows a live countdown in the header (no updates from us).
        if (deadline > 0L && left > 0L) {
            b.setTimeoutAfter(left).setWhen(deadline).setShowWhen(true).setUsesChronometer(true)
            if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(true)
        } else if (deadline == 0L) {
            b.setTimeoutAfter(OTP_MAX_MS) // "Never" still tidies up after a day
        }
        if (hideOnLock) {
            // Lock screen shows only "OTP from X"; the code appears after unlocking.
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            b.setPublicVersion(
                NotificationCompat.Builder(context, CH_OTP)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle("OTP from $title")
                    .setContentText("Unlock to see the code")
                    .build(),
            )
        }
        if (copied) {
            b.addAction(0, "Mark read", dismiss).addAction(0, "Dismiss", dismiss)
        } else {
            b.addAction(0, "Mark read", dismiss).addAction(0, "Copy $otp", copy)
        }
        return b.build()
    }

    /** Re-posts the OTP notification in its "copied" state (Copy → Dismiss). */
    private const val OTP_MAX_MS = 24 * 3_600_000L

    /** When an OTP notification posted at [now] should clear itself; 0 = never. */
    /** Clears after the user's setting, or sooner if the SMS says the code expires sooner. "Never" (0) stays never. */
    fun otpDeadline(minutes: Int, now: Long, validMin: Int? = null): Long =
        if (minutes <= 0) 0L else now + minOf(minutes, validMin ?: minutes).coerceAtLeast(1) * 60_000L

    fun showOtpCopied(context: Context, threadId: Long, address: String, title: String, body: String, otp: String, smsId: Long?, deadline: Long = 0L) {
        if (!canNotify(context)) return
        if (deadline > 0L && deadline <= System.currentTimeMillis()) { cancel(context, threadId); return } // already expired
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(
            threadId.toInt(),
            buildOtp(context, threadId, address, title, body, otp, smsId, copied = true, hideOnLock = context.sift.settings.current.hideOtpOnLock, deadline = deadline),
        )
    }

    private fun inr(v: Double): String =
        java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en", "IN")).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }.format(v)

    fun showReminder(context: Context, r: Reminder, title: String, text: String, publicTitle: String? = null) {
        if (!canNotify(context)) return
        val id = (r.smsId % Int.MAX_VALUE).toInt() + 50_000
        val done = PendingIntent.getBroadcast(
            context, id,
            Intent(context, NotificationActionReceiver::class.java)
                .setAction(NotificationActionReceiver.ACTION_MARK_DONE)
                .putExtra(NotificationActionReceiver.EXTRA_SMS_ID, r.smsId)
                .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, CH_REMINDER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openThreadIntent(context, r.threadId, r.smsId))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, if (r.isBill) "Mark paid" else if (r.isRecharge) "Recharged" else "Done", done)
        if (publicTitle != null) {
            b.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            b.setPublicVersion(
                NotificationCompat.Builder(context, CH_REMINDER).setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(publicTitle).setCategory(NotificationCompat.CATEGORY_REMINDER).build(),
            )
        }
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, b.build())
    }

    private const val PAUSED_ID = 90_001

    /** Shown once when another app becomes the default SMS app. Contains no message data. */
    fun showPaused(context: Context) {
        if (!canNotify(context)) return
        val open = PendingIntent.getActivity(
            context, PAUSED_ID,
            Intent(context, app.sift.sms.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(context, CH_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sift is paused")
            .setContentText("Another app is your default SMS app. Tap to set Sift as default again.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Another app is your default SMS app, so Sift stopped reading messages and sending reminders. Nothing is lost. Tap to set Sift as default again."))
            .setContentIntent(open)
            .setAutoCancel(true)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(PAUSED_ID, b.build())
    }

    fun cancelPaused(context: Context) = NotificationManagerCompat.from(context).cancel(PAUSED_ID)

    fun showMmsFailed(context: Context, id: Int, from: String, retry: PendingIntent) {
        if (!canNotify(context)) return
        val b = NotificationCompat.Builder(context, CH_PERSONAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Couldn't download MMS")
            .setContentText(if (from.isNotBlank()) "From $from. Turn on mobile data and tap Retry." else "Turn on mobile data and tap Retry.")
            .setAutoCancel(true)
            .addAction(0, "Retry", retry)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, b.build())
    }

    fun cancelId(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    fun cancel(context: Context, threadId: Long) = NotificationManagerCompat.from(context).cancel(threadId.toInt())

    fun showSimple(context: Context, id: Int, title: String, text: String) {
        if (!canNotify(context)) return
        val b = NotificationCompat.Builder(context, CH_SYSTEM)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text).setAutoCancel(true)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, b.build())
    }

    /** Copies an OTP; flagged sensitive so Android 13+ hides it in the clipboard preview. */
    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        cm.setPrimaryClip(clip)
    }
}

// Compiled once (were rebuilt on every call).
private val RX_NOTIFIER_0 = Regex("refund", RegexOption.IGNORE_CASE)
private val RX_BBPS = Regex("""bharat\s*bill|\bbbps\b""", RegexOption.IGNORE_CASE)
