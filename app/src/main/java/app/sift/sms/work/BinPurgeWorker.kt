package app.sift.sms.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sift.sms.sift
import java.util.concurrent.TimeUnit

/** Daily housekeeping: auto-clean old promotions into Bin, and permanently delete Bin items older than 30 days. */
class BinPurgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.sift
        runCatching { app.repo.cleanPromotions(app.settings.current.promoCleanDays) }
        app.repo.purgeBin()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<BinPurgeWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("bin-purge", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
