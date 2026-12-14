package app.sift.sms.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Prefs(
    val otpAutoDelete: Boolean = false,
    val otpRetentionHours: Int = 24,
    val otpAutoCopy: Boolean = false,
    val silentPromotions: Boolean = true,
    val hideBlocked: Boolean = true,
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
    )

    fun update(block: (Prefs) -> Prefs) {
        val p = block(_state.value)
        sp.edit()
            .putBoolean("otpAutoDelete", p.otpAutoDelete)
            .putInt("otpRetentionHours", p.otpRetentionHours)
            .putBoolean("otpAutoCopy", p.otpAutoCopy)
            .putBoolean("silentPromotions", p.silentPromotions)
            .putBoolean("hideBlocked", p.hideBlocked)
            .apply()
        _state.value = p
    }
}
