package app.sift.sms

import android.app.Application
import android.content.Context
import app.sift.sms.data.LocalDb
import app.sift.sms.data.Settings
import app.sift.sms.data.SmsRepository
import app.sift.sms.notify.Notifier
import app.sift.sms.work.OtpCleanupWorker

class SiftApp : Application() {
    lateinit var db: LocalDb private set
    lateinit var settings: Settings private set
    lateinit var repo: SmsRepository private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        db = LocalDb.create(this)
        settings = Settings(this)
        repo = SmsRepository(this, db)
        Notifier.createChannels(this)
        app.sift.sms.data.ChatState.init(this)
        OtpCleanupWorker.schedule(this, settings.current.otpAutoDelete)
        app.sift.sms.work.BinPurgeWorker.schedule(this)
    }
}

val Context.sift: SiftApp get() = applicationContext as SiftApp
