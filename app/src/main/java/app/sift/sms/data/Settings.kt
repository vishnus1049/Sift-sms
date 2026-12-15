package app.sift.sms.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

val DEFAULT_QUICK_REPLIES = listOf("OK", "Thanks!", "On my way", "Call you later", "Busy now, will text soon", "Yes", "No")

data class Prefs(
    val otpAutoDelete: Boolean = false,
    val otpRetentionHours: Int = 24,
    val otpAutoCopy: Boolean = false,
    val silentPromotions: Boolean = true,
    val hideBlocked: Boolean = true,
    /** "SYSTEM" = Material You wallpaper colours, otherwise an AppIcon theme name (MIDNIGHT, TEAL…). */
    val theme: String = "MIDNIGHT",
    /** SYSTEM, LIGHT or DARK. */
    val darkMode: String = "SYSTEM",
    /** Subscription id used to send; -1 = phone's default SMS SIM. */
    val defaultSubId: Int = -1,
    val swipeTabs: Boolean = true,
    /** "ACTIONS" = swipe a chat right to mark read / left to archive; "TABS" = swipe to change tab. */
    val swipeMode: String = "ACTIONS",
    val hideOtpOnLock: Boolean = true,
    /** Action for swiping a chat to the left / right: READ, ARCHIVE, MOVE, DELETE, NONE. */
    val swipeLeft: String = "READ",
    val swipeRight: String = "MOVE",
    val financeLock: Boolean = false,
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
    val density: String = "DEFAULT",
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
        silentPromotions = sp.getBoolean("silentPromotions", true),
        hideBlocked = sp.getBoolean("hideBlocked", true),
        theme = sp.getString("theme", "MIDNIGHT") ?: "MIDNIGHT",
        darkMode = sp.getString("darkMode", "SYSTEM") ?: "SYSTEM",
        defaultSubId = sp.getInt("defaultSubId", -1),
        swipeTabs = sp.getBoolean("swipeTabs", true),
        swipeMode = sp.getString("swipeMode", "ACTIONS") ?: "ACTIONS",
        hideOtpOnLock = sp.getBoolean("hideOtpOnLock", true),
        swipeLeft = sp.getString("swipeLeft", "READ") ?: "READ",
        swipeRight = sp.getString("swipeRight", "MOVE") ?: "MOVE",
        financeLock = sp.getBoolean("financeLock", false),
        quickReplies = sp.getBoolean("quickReplies", true),
        quickReplyList = sp.getString("quickReplyList", null)?.split("\n")?.filter { it.isNotBlank() } ?: DEFAULT_QUICK_REPLIES,
        appLock = sp.getBoolean("appLock", false),
        phoneBlock = sp.getBoolean("phoneBlock", true),
        promoCleanDays = sp.getInt("promoCleanDays", 0),
        showBalance = sp.getBoolean("showBalance", false),
        density = sp.getString("density", "DEFAULT") ?: "DEFAULT",
    )

    fun update(block: (Prefs) -> Prefs) {
        val p = block(_state.value)
        sp.edit()
            .putBoolean("otpAutoDelete", p.otpAutoDelete)
            .putInt("otpRetentionHours", p.otpRetentionHours)
            .putBoolean("otpAutoCopy", p.otpAutoCopy)
            .putBoolean("silentPromotions", p.silentPromotions)
            .putBoolean("hideBlocked", p.hideBlocked)
            .putString("theme", p.theme)
            .putString("darkMode", p.darkMode)
            .putInt("defaultSubId", p.defaultSubId)
            .putBoolean("swipeTabs", p.swipeTabs)
            .putString("swipeMode", p.swipeMode)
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
            .apply()
        _state.value = p
    }
}
