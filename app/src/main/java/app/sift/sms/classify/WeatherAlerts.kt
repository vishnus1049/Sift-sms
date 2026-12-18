package app.sift.sms.classify

/**
 * Weather / disaster warnings from government (-G) senders such as NDMA / KSDMA / IMD ("thunderstorm and wind in
 * the next 3 hours"). Needs a -G sender and at least two weather words (English or Malayalam).
 */
object WeatherAlerts {
    /** After this the card says "Older alert" so an old warning doesn't look current. */
    const val FRESH_MS = 6 * 3_600_000L

    private val WORDS = listOf(
        Regex("""\b(?:IMD|KSDMA|NDMA|SDMA)\b"""),
        Regex("""\b(?:rain(?:fall)?|thunder(?:storm)?s?|lightning|cyclone|flood(?:s|ing)?|landslides?|heavy\s+rain|gusty\s+winds?|kmph)\b""", RegexOption.IGNORE_CASE),
        Regex("മഴ"),          // rain
        Regex("ഇടിമിന്ന"),    // lightning
        Regex("കാറ്റ"),       // wind
        Regex("ചുഴലി"),       // cyclone
        Regex("വെള്ളപ്പൊക്ക"), // flood
        Regex("ഉരുൾപൊട്ട"),   // landslide
    )

    fun isAlert(sender: MessageClassifier.SenderInfo, body: String): Boolean =
        sender.suffix == MessageClassifier.TraiSuffix.GOVERNMENT && WORDS.count { it.containsMatchIn(body) } >= 2

    fun isFresh(sentAt: Long, now: Long = System.currentTimeMillis()): Boolean = now - sentAt in 0 until FRESH_MS
}
