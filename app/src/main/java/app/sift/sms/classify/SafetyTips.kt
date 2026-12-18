package app.sift.sms.classify

/**
 * "Safety tip" label for fraud-awareness advice from a bank or government sender ("Never share your OTP…",
 * "beware of digital arrest", "report to 1930"). Scammers copy this wording, so the label needs ALL of:
 *  1. a trusted sender: a bank / card / wallet Sift knows by ID, or a government (-G) header — never a phone number,
 *     an unknown ID or RCS;
 *  2. at least two advisory phrases (English or Malayalam);
 *  3. no money, no OTP code, no scam flag and no link (except the official cybercrime / Sanchar Saathi sites).
 */
object SafetyTips {
    private val PHRASES = listOf(
        Regex("""\b(?:never|don'?t|do\s+not)\s+(?:ever\s+)?(?:share|disclose|reveal)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bbeware\b""", RegexOption.IGNORE_CASE),
        Regex("""\bfraud""", RegexOption.IGNORE_CASE),
        Regex("""\bscam""", RegexOption.IGNORE_CASE),
        Regex("""\bdigital\s+arrest\b""", RegexOption.IGNORE_CASE),
        Regex("""\b1930\b"""),
        Regex("""cybercrime\.gov\.in""", RegexOption.IGNORE_CASE),
        Regex("""\bstay\s+alert\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:bank|police|government)\s+(?:officials?|staff|employees?)\b""", RegexOption.IGNORE_CASE),
        Regex("തട്ടിപ്പ"),    // fraud (stem: തട്ടിപ്പ്, തട്ടിപ്പാണ്…)
        Regex("പങ്കിടരുത്"),  // don't share
        Regex("ശ്രദ്ധിക്കുക"), // beware
        Regex("""\bspam\b""", RegexOption.IGNORE_CASE),
        Regex("സ്പാം"),        // spam
        Regex("""\bDND\b"""),
    )
    /** Government (-G) senders may link to official .gov.in sites (e.g. link.trai.gov.in). */
    private val GOV_LINK = Regex("""(?:https?://)?(?:[a-z0-9-]+\.)*gov\.in\S*""", RegexOption.IGNORE_CASE)
    private val OFFICIAL_SITES = Regex("""(?:https?://)?(?:www\.)?(?:cybercrime\.gov\.in|sancharsaathi\.gov\.in)\S*""", RegexOption.IGNORE_CASE)
    private val LINK = Regex("""https?://|www\.|\b[a-z0-9-]+\.(?:in|com|co|ly|me|io|net|org|link)/""", RegexOption.IGNORE_CASE)

    fun isTip(sender: MessageClassifier.SenderInfo, body: String, result: MessageClassifier.Result, scam: ScamDetector.Risk?): Boolean {
        if (sender.type != MessageClassifier.SenderType.BUSINESS || sender.isRcs) return false
        val trusted = FinanceRules.knownName(sender.header) != null || sender.suffix == MessageClassifier.TraiSuffix.GOVERNMENT
        if (!trusted) return false
        if (scam != null || result.money != null || result.otp != null) return false
        if (result.category == MessageClassifier.Category.TRANSACTION || result.category == MessageClassifier.Category.BILL ||
            result.category == MessageClassifier.Category.OTP
        ) return false
        val gov = sender.suffix == MessageClassifier.TraiSuffix.GOVERNMENT
        val rest = (if (gov) GOV_LINK else OFFICIAL_SITES).replace(body, "")
        if (LINK.containsMatchIn(rest)) return false
        return PHRASES.count { it.containsMatchIn(body) } >= 2
    }
}
