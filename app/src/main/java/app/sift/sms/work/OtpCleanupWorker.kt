package app.sift.sms.work

import app.sift.sms.SmsRole
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sift.sms.sift
import java.util.concurrent.TimeUnit

/** Periodically deletes expired OTP messages (opt-in). */
class OtpCleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.sift
        val prefs = app.settings.current
        if (!prefs.otpAutoDelete) return Result.success()
        if (!SmsRole.isDefault(applicationContext)) return Result.success() // paused
        app.repo.deleteOldOtps(prefs.otpRetentionHours)
        return Result.success()
    }

    companion object {
        private const val NAME = "otp-cleanup"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<OtpCleanupWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
