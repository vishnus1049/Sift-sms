package app.sift.sms.classify

/**
 * How long an OTP is valid, read from the SMS ("expires in 5 minutes", "valid for 10 mins",
 * "valid for 30 seconds"). Used for the OTP card countdown and to clear the notification early.
 */
object OtpValidity {
    const val DEFAULT_MIN = 10
    private const val MAX_MIN = 30

    private val RX = Regex(
        """\b(?:expir\w*|valid\w*)\b[^.\d]{0,30}?(\d{1,3})\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Minutes stated in the message (seconds round up to 1), or null if it doesn't say. */
    fun minutes(body: String): Int? {
        val m = RX.find(body) ?: return null
        val n = m.groupValues[1].toInt()
        if (n <= 0) return null
        val unit = m.groupValues[2].lowercase()
        return when {
            unit.startsWith("s") -> 1
            unit.startsWith("h") -> n * 60
            else -> n
        }
    }

    /** Countdown window for the OTP card: the stated time (1–30 min), else 10 min. */
    fun windowMs(body: String): Long = ((minutes(body) ?: DEFAULT_MIN).coerceIn(1, MAX_MIN)) * 60_000L
}
