package app.sift.sms.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import app.sift.sms.SmsRole
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import app.sift.sms.work.Reminders
import app.sift.sms.work.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Android tells Sift when it stops or starts being the default SMS app. Stopping: Sift pauses (Play policy: no
 * SMS use while another app is default) and shows one notice. Starting again: reminders and scheduled messages resume.
 */
class DefaultSmsChangedReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED) return
        val pending = goAsync()
        scope.launch {
            try {
                val nowDefault = SmsRole.isDefault(context)
                if (!nowDefault) {
                    if (SmsRole.setupDone(context) && !SmsRole.pausedNoticeShown(context)) {
                        Notifier.showPaused(context)
                        SmsRole.setPausedNoticeShown(context, true)
                    }
                } else {
                    SmsRole.markSetupDone(context)
                    SmsRole.setPausedNoticeShown(context, false)
                    Notifier.cancelPaused(context)
                    // Reminder alerts that were due while paused were skipped; schedule the ones still ahead.
                    context.sift.db.meta().openReminders().forEach { Reminders.schedule(context, it) }
                    // Scheduled messages: send ones that are at most an hour late; older ones wait in the list for you.
                    Scheduler.rearmAll(context, maxLateMs = 3_600_000L)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
