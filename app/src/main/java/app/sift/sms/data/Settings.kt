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

/** Saved quick replies ("\n"-joined). Nothing saved, or still the original 7 → the current defaults. */
fun upgradeQuickReplies(saved: String?): List<String> =
    saved?.split("\n")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() && it != OLD_QUICK_REPLIES } ?: DEFAULT_QUICK_REPLIES

/** Most recently used first; never-used replies keep their saved order (stable sort). */
fun orderByRecent(list: List<String>, lastUsed: Map<String, Long>): List<String> = list.sortedByDescending { lastUsed[it] ?: 0L }

/**
 * Theme key to use: themeV2 if saved, else the pre-1.9.3 key mapped once. Then themes removed later are moved to
 * their closest match. Unknown keys fall back to Midnight.
 */
fun resolveTheme(v2: String?, legacy: String?): String {
    val key = v2 ?: when (legacy) {
        "ROSE" -> "LAVENDER" // "Rose Quartz" was violet
        "ROSY" -> "ROSE"
        "APRICOT", "SUNSET" -> "PEACH"
        "TEAL" -> "MINT"
        "GRAPHITE" -> "MONO"
        null -> "MIDNIGHT"
        else -> legacy
    }
    val moved = when (key) {
        // Removed in 1.9.8 (icons stay): Sky → Ocean, Snow → Midnight, Slate → Mono.
        "SKY" -> "OCEAN"; "SNOW" -> "MIDNIGHT"; "SLATE" -> "MONO"
        // Removed in 1.10.0: Teal → Cyan, Magenta / Plum → Rose, Ruby → Red.
        "TEAL" -> "CYAN"; "MAGENTA", "PLUM" -> "ROSE"; "RUBY" -> "RED"
        else -> key
    }
    return if (moved in THEME_KEYS) moved else "MIDNIGHT"
}

/** Every theme the app offers. Keep in step with THEME_LABELS (a unit test checks this). */
val THEME_KEYS = setOf(
    "SYSTEM", "MIDNIGHT", "OCEAN", "CYAN", "GREEN", "MINT", "GOLD", "PEACH", "RED", "ROSE", "LAVENDER", "LATTE",
    "ONYX", "MONO", "BW", "WIRE",
)

/** Quick replies the user taps most recently come first. Stored on the phone only. */
object QuickReplyUse {
    private fun sp(c: android.content.Context) = c.getSharedPreferences("quick_reply_use", android.content.Context.MODE_PRIVATE)
    fun record(c: android.content.Context, reply: String) = sp(c).edit().putLong(reply, System.currentTimeMillis()).apply()
    fun ordered(c: android.content.Context, list: List<String>): List<String> =
        orderByRecent(list, sp(c).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap())
}

data class Prefs(
    val otpAutoDelete: Boolean = false,
    val otpRetentionHours: Int = 24,
    val otpAutoCopy: Boolean = false,
    /** Minutes before an OTP notification clears itself (0 = never). Only the notification; the SMS stays. */
    val otpNotifClearMin: Int = 5,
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

    private fun read() = Prefs(
        otpAutoDelete = sp.getBoolean("otpAutoDelete", false),
        otpRetentionHours = sp.getInt("otpRetentionHours", 24),
        otpAutoCopy = sp.getBoolean("otpAutoCopy", false),
        otpNotifClearMin = sp.getInt("otpNotifClearMin", 5),
        silentPromotions = sp.getBoolean("silentPromotions", true),
        hideBlocked = sp.getBoolean("hideBlocked", true),
        theme = resolveTheme(sp.getString("themeV2", null), sp.getString("theme", null)),
        darkMode = sp.getString("darkMode", "SYSTEM") ?: "SYSTEM",
        defaultSubId = sp.getInt("defaultSubId", -1),
        swipeTabs = sp.getBoolean("swipeTabs", true),
        swipeMode = sp.getString("swipeModeV2", "TABS") ?: "TABS", // V2: on by default for everyone
        hideOtpOnLock = sp.getBoolean("hideOtpOnLock", true),
        swipeLeft = sp.getString("swipeLeft", "READ") ?: "READ",
        swipeRight = sp.getString("swipeRight", "MOVE") ?: "MOVE",
        financeLock = sp.getBoolean("financeLock", true),
        quickReplies = sp.getBoolean("quickReplies", true),
        quickReplyList = upgradeQuickReplies(sp.getString("quickReplyList", null)),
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
            .putInt("otpNotifClearMin", p.otpNotifClearMin)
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
