package app.sift.sms.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.sift.sms.data.ScheduledSms
import app.sift.sms.sift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Sends scheduled SMS at their time using AlarmManager (works in Doze; survives reboot via [ScheduledSmsReceiver]). */
object Scheduler {
    const val ACTION_SEND = "app.sift.sms.SEND_SCHEDULED"
    const val EXTRA_ID = "id"

    private fun pending(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, (id % Int.MAX_VALUE).toInt(),
        Intent(context, ScheduledSmsReceiver::class.java).setAction(ACTION_SEND).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun arm(context: Context, s: ScheduledSms) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context, s.id)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.sendAt, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.sendAt, pi)
    }

    fun disarm(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, id))
    }

    /** True if Android lets Sift send at the exact minute (otherwise it may be a few minutes late). */
    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    suspend fun add(context: Context, s: ScheduledSms): Long {
        val id = context.sift.db.meta().schedule(s)
        arm(context, s.copy(id = id))
        return id
    }

    suspend fun cancel(context: Context, id: Long) {
        disarm(context, id)
        context.sift.db.meta().unschedule(id)
    }

    suspend fun sendNow(context: Context, id: Long) {
        // Paused (another app is the default SMS app): keep it in the list; it's re-armed when Sift is default again.
        if (!app.sift.sms.SmsRole.isDefault(context)) return
        val db = context.sift.db.meta()
        val s = db.scheduled(id) ?: return
        disarm(context, id)
        db.unschedule(id)
        context.sift.repo.send(s.address, s.body, s.subId.takeIf { it >= 0 })
    }

    /** After a reboot or app update, alarms are gone: arm them again (overdue ones go out now). */
    suspend fun rearmAll(context: Context, maxLateMs: Long? = null) {
        val now = System.currentTimeMillis()
        context.sift.db.meta().allScheduled().forEach { s ->
            when {
                s.sendAt > now -> arm(context, s)
                // After a pause, a message that's much later than planned isn't sent on its own: it stays listed.
                maxLateMs != null && now - s.sendAt > maxLateMs -> {}
                else -> sendNow(context, s.id)
            }
        }
    }
}

class ScheduledSmsReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    Scheduler.ACTION_SEND -> Scheduler.sendNow(context, intent.getLongExtra(Scheduler.EXTRA_ID, -1))
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                    AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> Scheduler.rearmAll(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
