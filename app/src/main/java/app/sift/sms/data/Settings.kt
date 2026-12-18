package app.sift.sms.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

val DEFAULT_QUICK_REPLIES = listOf(
    "OK", "Thanks!", "Yes", "No", "Sure", "On my way", "Reached", "Call you later", "In a meeting, will call back",
    "Driving, will call back", "Busy now, will text soon", "Will check and let you know",
)
/** The original 7; a saved list identical to this is upgraded to the new defaults once. */
private val OLD_QUICK_REPLIES = listOf("OK", "Thanks!", "On my way", "Call you later", "Busy now, will text soon", "Yes", "No")

/** Quick replies the user taps most recently come first. Stored on the phone only. */
object QuickReplyUse {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("quick_reply_use", android.content.Context.MODE_PRIVATE)
    fun record(c: android.content.Context, reply: String) = sp(c).edit().putLong(reply, System.currentTimeMillis()).apply()
    fun ordered(c: android.content.Context, list: List<String>): List<String> {
        val used = sp(c).all
        return list.sortedByDescending { (used[it] as? Long) ?: 0L } // stable: unused keep the saved order
    }
}

data class Prefs(
    val otpAutoDelete: Boolean = false,
    val otpRetentionHours: Int = 24,
    val otpAutoCopy: Boolean = false,
    val silentPromotions: Boolean = true,
    val hideBlocked: Boolean = true,
    /** "SYSTEM" = Material You wallpaper colours, otherwise an AppIcon name (MIDNIGHT, OCEAN…). */
    val theme: String = "MIDNIGHT",
    /** SYSTEM, LIGHT or DARK. */
    val darkMode: String = "SYSTEM",
    /** Subscription id used to send; -1 = phone's default SMS SIM. */
    val defaultSubId: Int = -1,
    val swipeTabs: Boolean = true,
    /** "ACTIONS" = swipe a chat right to mark read / left to archive; "TABS" = swipe to change tab. */
    val swipeMode: String = "TABS",
    val hideOtpOnLock: Boolean = true,
    /** Action for swiping a chat to the left / right: READ, ARCHIVE, MOVE, DELETE, NONE. */
    val swipeLeft: String = "READ",
    val swipeRight: String = "MOVE",
    val financeLock: Boolean = true,
    val quickReplies: Boolean = true,
    val quickReplyList: List<String> = DEFAULT_QUICK_REPLIES,
    /** Ask for fingerprint / screen lock every time Sift is opened. */
    val appLock: Boolean = false,
    /** Also add blocked numbers to the phone's own block list (blocks their calls and SMS everywhere). */
    val phoneBlock: Boolean = true,
    /** Move promotional SMS older than this many days to Bin; 0 = off. */
    val promoCleanDays: Int = 0,
    /** Finance: show real balances instead of ***** . */
    val showBalance: Boolean = false,
    /** Chat list density: COMPACT, COZY or DEFAULT. */
    val density: String = "COMPACT",
    /** Seconds Sift may stay in the background before App lock / Finance lock asks again. */
    val lockDelaySec: Int = 0,
    /** FLAG_SECURE: no screenshots, blank preview in recent apps. */
    val secureScreen: Boolean = false,
    /** Notifications on the lock screen: OTP = hide OTP codes, ALL = hide every message, OFF = show everything. */
    val lockScreenHide: String = "OTP",
    /** Scam warnings, disabled links and the APK guard. */
    val scamGuard: Boolean = true,
    /** High-risk scams from unknown numbers go straight to Spam without a notification. */
    val autoBlockScams: Boolean = false,
)

class Settings(context: Context) {
    private val sp = context.getSharedPreferences("sift_prefs", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<Prefs> = _state.asStateFlow()
    val current: Prefs get() = _state.value

    private fun migrateTheme(old: String?): String = when (old) {
        "ROSE" -> "LAVENDER"   // "Rose Quartz" was violet
        "ROSY" -> "ROSE"
        "APRICOT", "SUNSET" -> "PEACH"
        "TEAL" -> "MINT"
        "GRAPHITE" -> "MONO"
        null -> "MIDNIGHT"
        else -> old
    }

    private fun read() = Prefs(
        otpAutoDelete = sp.getBoolean("otpAutoDelete", false),
        otpRetentionHours = sp.getInt("otpRetentionHours", 24),
        otpAutoCopy = sp.getBoolean("otpAutoCopy", false),
        silentPromotions = sp.getBoolean("silentPromotions", true),
        hideBlocked = sp.getBoolean("hideBlocked", true),
        // themeV2 (1.9.3): themes now match the app icons. Old keys are mapped once; ROSE used to be purple.
        theme = (sp.getString("themeV2", null) ?: migrateTheme(sp.getString("theme", "MIDNIGHT"))).let {
            // Removed in 1.9.8 as near-duplicates (their icons stay): Sky → Ocean, Snow → Midnight, Slate → Mono.
            // Removed in 1.10.0: Teal → Cyan, Magenta / Plum → Rose, Ruby → Red.
            when (it) {
                "SKY" -> "OCEAN"; "SNOW" -> "MIDNIGHT"; "SLATE" -> "MONO"
                "TEAL" -> "CYAN"; "MAGENTA", "PLUM" -> "ROSE"; "RUBY" -> "RED"
                else -> it
            }
        },
        darkMode = sp.getString("darkMode", "SYSTEM") ?: "SYSTEM",
        defaultSubId = sp.getInt("defaultSubId", -1),
        swipeTabs = sp.getBoolean("swipeTabs", true),
        swipeMode = sp.getString("swipeModeV2", "TABS") ?: "TABS", // V2: on by default for everyone
        hideOtpOnLock = sp.getBoolean("hideOtpOnLock", true),
        swipeLeft = sp.getString("swipeLeft", "READ") ?: "READ",
        swipeRight = sp.getString("swipeRight", "MOVE") ?: "MOVE",
        financeLock = sp.getBoolean("financeLock", true),
        quickReplies = sp.getBoolean("quickReplies", true),
        quickReplyList = sp.getString("quickReplyList", null)?.split("\n")?.filter { it.isNotBlank() }
            ?.takeIf { it != OLD_QUICK_REPLIES } ?: DEFAULT_QUICK_REPLIES,
        appLock = sp.getBoolean("appLock", false),
        phoneBlock = sp.getBoolean("phoneBlock", true),
        promoCleanDays = sp.getInt("promoCleanDays", 0),
        showBalance = sp.getBoolean("showBalance", false),
        density = sp.getString("density", "COMPACT") ?: "COMPACT",
        lockDelaySec = sp.getInt("lockDelaySec", 0),
        secureScreen = sp.getBoolean("secureScreen", false),
        lockScreenHide = sp.getString("lockScreenHide", null) ?: if (sp.getBoolean("hideOtpOnLock", true)) "OTP" else "OFF",
        scamGuard = sp.getBoolean("scamGuard", true),
        autoBlockScams = sp.getBoolean("autoBlockScams", false),
    ).let { it.copy(hideOtpOnLock = it.lockScreenHide != "OFF") }

    fun update(block: (Prefs) -> Prefs) {
        val p = block(_state.value).let { it.copy(hideOtpOnLock = it.lockScreenHide != "OFF") }
        sp.edit()
            .putBoolean("otpAutoDelete", p.otpAutoDelete)
            .putInt("otpRetentionHours", p.otpRetentionHours)
            .putBoolean("otpAutoCopy", p.otpAutoCopy)
            .putBoolean("silentPromotions", p.silentPromotions)
            .putBoolean("hideBlocked", p.hideBlocked)
            .putString("themeV2", p.theme)
            .putString("darkMode", p.darkMode)
            .putInt("defaultSubId", p.defaultSubId)
            .putBoolean("swipeTabs", p.swipeTabs)
            .putString("swipeModeV2", p.swipeMode)
            .putBoolean("hideOtpOnLock", p.hideOtpOnLock)
            .putString("swipeLeft", p.swipeLeft)
            .putString("swipeRight", p.swipeRight)
            .putBoolean("financeLock", p.financeLock)
            .putBoolean("quickReplies", p.quickReplies)
            .putString("quickReplyList", p.quickReplyList.joinToString("\n"))
            .putBoolean("appLock", p.appLock)
            .putBoolean("phoneBlock", p.phoneBlock)
            .putInt("promoCleanDays", p.promoCleanDays)
            .putBoolean("showBalance", p.showBalance)
            .putString("density", p.density)
            .putInt("lockDelaySec", p.lockDelaySec)
            .putBoolean("secureScreen", p.secureScreen)
            .putString("lockScreenHide", p.lockScreenHide)
            .putBoolean("scamGuard", p.scamGuard)
            .putBoolean("autoBlockScams", p.autoBlockScams)
            .apply()
        _state.value = p
    }
}
