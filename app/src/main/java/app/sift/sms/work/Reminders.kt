package app.sift.sms.work

import android.Manifest
import android.content.Context
import android.provider.Telephony
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.sift.sms.classify.Extractors
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.data.Reminder
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** Turns bill and travel SMS into reminders and schedules their notifications. */
object Reminders {

    private fun titleFor(address: String, header: String?, kind: String, info: Extractors.TravelInfo?): String = when (kind) {
        "TRAIN" -> "Train ${info?.number.orEmpty()}".trim()
        "FLIGHT" -> "Flight ${info?.number.orEmpty()}".trim()
        "BUS" -> "Bus journey"
        else -> header?.let { prettyHeader(it) } ?: address
    }

    fun prettyHeader(h: String): String = Extractors.prettyHeader(h)

    /** Extracts a reminder from one SMS (if any), stores it and schedules notifications. */
    suspend fun process(
        context: Context, smsId: Long, threadId: Long, address: String, body: String, receivedAt: Long,
        today: LocalDate = LocalDate.now(),
    ): Reminder? {
        val sender = MessageClassifier.parseSender(address)
        if (sender.type != MessageClassifier.SenderType.BUSINESS) return null
        val result = MessageClassifier.classify(sender, body)
        val dao = context.sift.db.meta()
        if (result.category == Category.OTP) return null

        // Orders & shipments
        Extractors.delivery(body, sender.header, today)?.takeIf { result.category != Category.PROMOTION }?.let { d ->
            val merchant = d.merchant ?: sender.header?.let { prettyHeader(it) } ?: address
            if (d.status == Extractors.DeliveryStatus.DELIVERED || d.status == Extractors.DeliveryStatus.CANCELLED ||
                d.status == Extractors.DeliveryStatus.RETURNED
            ) {
                dao.closeDeliveries(address, d.orderId)
                return null
            }
            val eta = d.eta ?: return null
            if (eta.isBefore(today)) return null
            if (d.orderId != null && dao.countOrder(d.orderId) > 0) {
                dao.closeDeliveries(address, d.orderId) // newer update replaces the older card
            } else if (d.orderId == null && dao.countSame("DELIVERY", address, eta.toEpochDay()) > 0) return null
            val r = Reminder(
                smsId, threadId, address, "DELIVERY", "$merchant delivery",
                null, d.status.label, eta.toEpochDay(), null, d.orderId, null, d.item, null, receivedAt, false,
            )
            if (dao.insertReminder(r) == -1L) return null
            schedule(context, r)
            return r
        }

        // Prepaid validity
        Extractors.recharge(body, sender.header, today)?.let { rc ->
            val expiry = rc.expiry ?: return null
            if (expiry.isBefore(today)) return null
            if (dao.countSame("RECHARGE", address, expiry.toEpochDay()) > 0) return null
            val r = Reminder(
                smsId, threadId, address, "RECHARGE", "${rc.operator ?: sender.header?.let { prettyHeader(it) } ?: "Mobile"} recharge",
                rc.amount, null, expiry.toEpochDay(), null, null, null, null, null, receivedAt, false,
            )
            if (dao.insertReminder(r) == -1L) return null
            schedule(context, r)
            return r
        }

        val reminder: Reminder = when (result.category) {
            Category.BILL -> {
                val b = Extractors.bill(body, today) ?: return null
                val due = b.due ?: return null
                if (due.isBefore(today)) return null
                if (dao.countSame("BILL", address, due.toEpochDay()) > 0) return null
                Reminder(
                    smsId, threadId, address, "BILL", titleFor(address, sender.header, "BILL", null),
                    b.amount, b.minDue, due.toEpochDay(), null, null, null, null, null, receivedAt, false,
                )
            }
            Category.TRAVEL, Category.OTHER, Category.TRANSACTION -> {
                val t = Extractors.travel(body, today) ?: return null
                val date = t.date ?: return null
                if (date.isBefore(today)) return null
                if (t.pnr != null && dao.countPnr(t.pnr, date.toEpochDay()) > 0) return null
                Reminder(
                    smsId, threadId, address, t.kind.name, titleFor(address, sender.header, t.kind.name, t),
                    null, null, date.toEpochDay(), t.pnr, t.number, t.time, t.route, t.seat, receivedAt, false,
                )
            }
            else -> return null
        }
        if (dao.insertReminder(reminder) == -1L) return null
        schedule(context, reminder)
        return reminder
    }

    /** Scans recent inbox once (first run / daily) so existing bills and trips show up. */
    suspend fun backfill(context: Context, days: Int = 60): Boolean = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return@withContext false
        val since = System.currentTimeMillis() - days * 86_400_000L
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} > ?", arrayOf(since.toString()), "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val address = c.getString(2) ?: continue
                if (MessageClassifier.parseSender(address).type != MessageClassifier.SenderType.BUSINESS) continue
                runCatching { process(context, c.getLong(0), c.getLong(1), address, c.getString(3).orEmpty(), c.getLong(4)) }
            }
        }
        true
    }

    private fun at(day: LocalDate, time: LocalTime): Long =
        LocalDateTime.of(day, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun parseTime(t: String?): LocalTime? = t?.let {
        runCatching { val (h, m) = it.split(":").map(String::toInt); LocalTime.of(h, m) }.getOrNull()
    }

    fun schedule(context: Context, r: Reminder) {
        val day = r.dueEpochDay?.let(LocalDate::ofEpochDay) ?: return
        val now = System.currentTimeMillis()
        val triggers = if (r.isBill || r.isRecharge) listOf(
            at(day.minusDays(2), LocalTime.of(9, 0)) to "early",
            at(day, LocalTime.of(9, 0)) to "due",
        ) else if (r.isCustom) listOf(
            at(day, parseTime(r.time) ?: LocalTime.of(9, 0)) to "due",
        ) else if (r.isDelivery) listOf(
            at(day, LocalTime.of(8, 30)) to "day",
        ) else {
            val dep = parseTime(r.time)
            listOfNotNull(
                at(day.minusDays(1), LocalTime.of(19, 0)) to "eve",
                dep?.let { at(day, it).minus(3 * 3_600_000L) to "soon" } ?: (at(day, LocalTime.of(7, 0)) to "day"),
            )
        }
        val wm = WorkManager.getInstance(context)
        triggers.forEachIndexed { i, (time, stage) ->
            val delay = time - now
            if (delay <= 0) return@forEachIndexed
            val req = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("smsId" to r.smsId, "stage" to stage))
                .addTag("reminder-${r.smsId}")
                .build()
            wm.enqueueUniqueWork("reminder-${r.smsId}-$i", ExistingWorkPolicy.REPLACE, req)
        }
    }

    fun cancel(context: Context, smsId: Long) {
        WorkManager.getInstance(context).cancelAllWorkByTag("reminder-$smsId")
    }

    fun daysUntil(epochDay: Long, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(epochDay))

    fun whenText(epochDay: Long): String = when (val d = daysUntil(epochDay)) {
        0L -> "today"
        1L -> "tomorrow"
        -1L -> "yesterday"
        in 2..6 -> "in $d days"
        else -> if (d < 0) "${-d} days ago" else "on ${Extractors.pretty(LocalDate.ofEpochDay(epochDay))}"
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val smsId = inputData.getLong("smsId", -1)
        val r = applicationContext.sift.db.meta().reminder(smsId) ?: return Result.success()
        if (r.done) return Result.success()
        val day = r.dueEpochDay ?: return Result.success()
        val title: String
        val text: String
        if (r.isCustom) {
            title = r.title
            text = listOfNotNull(r.time?.let { "Today at $it" } ?: "Today", r.route).joinToString(" · ")
        } else if (r.isRecharge) {
            title = "${r.title} due ${Reminders.whenText(day)}"
            text = "Validity ends ${Reminders.whenText(day)}" + (r.amount?.let { " · last plan ₹$it" } ?: "")
        } else if (r.isDelivery) {
            title = "${r.title} ${if (Reminders.daysUntil(day) == 0L) "arriving today" else Reminders.whenText(day)}"
            text = listOfNotNull(r.route, r.number?.let { "Order $it" }).joinToString(" · ").ifEmpty { "Tap to view the message" }
        } else if (r.isBill) {
            title = "${r.title} bill due ${Reminders.whenText(day)}"
            text = listOfNotNull(r.amount?.let { "₹$it" }, r.minDue?.let { "min ₹$it" }).joinToString(" · ").ifEmpty { "Tap to view the message" }
        } else {
            title = "${r.title} ${Reminders.whenText(day)}" + (r.time?.let { " at $it" } ?: "")
            text = listOfNotNull(r.route, r.seat?.let { "Seat $it" }, r.pnr?.let { "PNR $it" }).joinToString(" · ")
        }
        Notifier.showReminder(applicationContext, r, title, text)
        return Result.success()
    }
}
