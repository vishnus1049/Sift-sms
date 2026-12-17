package app.sift.sms

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Telephony

/**
 * Whether Sift is the default SMS app right now. Google Play policy: SMS permissions may only be used while
 * Sift is the default handler, so everything that reads, sends or notifies from SMS checks this first.
 */
object SmsRole {
    fun isDefault(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        else Telephony.Sms.getDefaultSmsPackage(context) == context.packageName

    private fun state(context: Context) = context.getSharedPreferences("sift_state", Context.MODE_PRIVATE)

    /** True once Sift has been the default SMS app at least once (so later it shows "paused", not the welcome page). */
    fun setupDone(context: Context): Boolean = state(context).getBoolean("setup_done", false)
    fun markSetupDone(context: Context) = state(context).edit().putBoolean("setup_done", true).apply()

    /** The one-time "Sift is paused" notice: shown once per switch away, reset when Sift is default again. */
    fun pausedNoticeShown(context: Context): Boolean = state(context).getBoolean("paused_notice", false)
    fun setPausedNoticeShown(context: Context, shown: Boolean) = state(context).edit().putBoolean("paused_notice", shown).apply()
}
