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

    private val KNOWN = mapOf(
        "HDFCBK" to "HDFC Bank", "ICICIB" to "ICICI Bank", "ICICIT" to "ICICI Bank", "SBIINB" to "SBI", "SBICRD" to "SBI Card",
        "AXISBK" to "Axis Bank", "KOTAKB" to "Kotak Bank", "AIRTEL" to "Airtel", "JIOINF" to "Jio", "VIINFO" to "Vi",
        "KSEBOK" to "KSEB", "KSEBLT" to "KSEB", "BSNLIN" to "BSNL", "IDFCFB" to "IDFC First", "BAJAJF" to "Bajaj Finance",
        "ACTFBR" to "ACT Fibernet", "TATAPL" to "Tata Play", "IRCTCI" to "IRCTC",
    )

    fun prettyHeader(h: String): String = KNOWN[h.uppercase()] ?: h.lowercase().replaceFirstChar { it.uppercase() }

    /** Extracts a reminder from one SMS (if any), stores it and schedules notifications. */
    suspend fun process(
        context: Context, smsId: Long, threadId: Long, address: String, body: String, receivedAt: Long,
        today: LocalDate = LocalDate.now(),
    ): Reminder? {
        val sender = MessageClassifier.parseSender(address)
        if (sender.type != MessageClassifier.SenderType.BUSINESS) return null
        val result = MessageClassifier.classify(sender, body)
        val dao = context.sift.db.meta()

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
        val triggers = if (r.isBill) listOf(
            at(day.minusDays(2), LocalTime.of(9, 0)) to "early",
            at(day, LocalTime.of(9, 0)) to "due",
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
        if (r.isBill) {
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
