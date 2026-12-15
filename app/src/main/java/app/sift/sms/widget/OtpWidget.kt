package app.sift.sms.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.widget.RemoteViews
import android.widget.Toast
import app.sift.sms.R
import app.sift.sms.notify.Notifier
import app.sift.sms.sift
import app.sift.sms.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Home-screen widget: the latest OTP (last 24 h) in big digits with a Copy button. */
class OtpWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch { try { render(context) } finally { pending.finish() } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_COPY) {
            val otp = intent.getStringExtra(EXTRA_OTP) ?: return
            Notifier.copyToClipboard(context, "OTP", otp)
            Toast.makeText(context, "Copied $otp", Toast.LENGTH_SHORT).show()
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        private const val ACTION_COPY = "app.sift.sms.WIDGET_COPY"
        private const val EXTRA_OTP = "otp"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Call after a new OTP arrives (or is deleted) so the widget shows it straight away. */
        fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, OtpWidget::class.java))
            if (ids.isEmpty()) return
            scope.launch { runCatching { render(context) } }
        }

        private suspend fun render(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, OtpWidget::class.java))
            if (ids.isEmpty()) return
            val otp = runCatching { context.sift.repo.recentOtps(24).firstOrNull() }.getOrNull()
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val views = RemoteViews(context.packageName, R.layout.widget_otp)
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (otp == null) {
                views.setTextViewText(R.id.widget_title, "Latest OTP")
                views.setTextViewText(R.id.widget_code, "No OTP")
                views.setTextViewText(R.id.widget_time, "Nothing in the last 24 hours")
                views.setViewVisibility(R.id.widget_copy, android.view.View.GONE)
            } else {
                open.setAction(MainActivity.ACTION_OPEN_THREAD).putExtra(MainActivity.EXTRA_THREAD_ID, otp.threadId)
                views.setTextViewText(R.id.widget_title, otp.title)
                views.setTextViewText(R.id.widget_code, otp.otp.chunked(if (otp.otp.length == 6) 3 else 4).joinToString(" "))
                views.setTextViewText(
                    R.id.widget_time,
                    DateUtils.getRelativeTimeSpanString(otp.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
                )
                views.setViewVisibility(R.id.widget_copy, android.view.View.VISIBLE)
                val copy = Intent(context, OtpWidget::class.java).setAction(ACTION_COPY).putExtra(EXTRA_OTP, otp.otp)
                views.setOnClickPendingIntent(R.id.widget_copy, PendingIntent.getBroadcast(context, 7001, copy, flags))
            }
            views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 7002, open, flags))
            manager.updateAppWidget(ids, views)
        }
    }
}
