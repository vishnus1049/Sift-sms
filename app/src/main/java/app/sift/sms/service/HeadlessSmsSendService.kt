package app.sift.sms.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import app.sift.sms.sift
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** "Respond via message" when rejecting a call. Required for the default SMS role. */
class HeadlessSmsSendService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val recipients = intent?.data?.schemeSpecificPart?.split(",", ";")?.map { it.trim() }?.filter { it.isNotEmpty() }
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (recipients.isNullOrEmpty() || text.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        scope.launch {
            recipients.forEach { sift.repo.send(it, text) }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
