package app.sift.sms.classify

/**
 * On-device scam / phishing heuristics for Indian SMS.
 *
 * Real banks, telcos and government send from registered headers (e.g. "AX-HDFCBK-S").
 * Fraud usually comes from ordinary 10-digit numbers, with urgency + a link or a call-back request.
 * Pure Kotlin so it is unit-tested on the JVM.
 */
object ScamDetector {

    data class Risk(val score: Int, val reason: String)

    private val LINK = Regex(
        """(https?://\S+|www\.\S+|\b(?:bit\.ly|tinyurl\.com|cutt\.ly|rb\.gy|is\.gd|t\.ly|shorturl\.at|wa\.me|t\.me|tiny\.cc|ow\.ly)/\S*|\b[a-z0-9-]+\.(?:xyz|top|club|online|site|live|icu|buzz|click|link|info|in|com|net|org)/\S*)""",
        RegexOption.IGNORE_CASE,
    )
    private val SHORTENER = Regex("""\b(bit\.ly|tinyurl\.com|cutt\.ly|rb\.gy|is\.gd|t\.ly|shorturl\.at|tiny\.cc|ow\.ly|goo\.gl|s\.id|v\.gd|s\.gy|surl\.li|qr\.ae)/""", RegexOption.IGNORE_CASE)

    /** Mobile networks prefix suspected spam, e.g. "Jio Alert : SPAM", "Airtel: Suspected Spam". */
    private val CARRIER_FLAG = Regex(
        """^\W*(jio|airtel|vi|vodafone|idea|bsnl)\b[^\n]{0,15}?\b(alert|warning)?\s*[:\-]\s*(suspected\s+)?(spam|fraud|scam)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val URL_HOST = Regex("""(?:https?://)?((?:[a-z0-9-]+\.)+[a-z]{2,})(?:/|\b)""", RegexOption.IGNORE_CASE)
    private val OFFICIAL_WORDS = Regex("""parivahan|echallan|challan|incometax|uidai|aadhaar|npci|epfo|gov|kseb|indiapost|sbi|hdfc|icici|axis|kotak|paytm|phonepe|fastag|nhai|irctc""", RegexOption.IGNORE_CASE)
    private val OFFICIAL_SUFFIX = listOf(".gov.in", ".nic.in", ".sbi", ".bank.in", ".hdfcbank.com", ".icicibank.com", ".axisbank.com", ".kotak.com", ".paytm.com", ".phonepe.com", ".irctc.co.in", ".npci.org.in", ".uidai.gov.in")

    private fun isOfficial(host: String) = OFFICIAL_SUFFIX.any { host == it.drop(1) || host.endsWith(it) }

    /** Every link points at a real government/bank domain (e.g. a friend sharing echallan.parivahan.gov.in). */
    private fun onlyOfficialLinks(body: String): Boolean {
        val hosts = URL_HOST.findAll(body).map { it.groupValues[1].lowercase() }.filter { it.contains('.') && !it.matches(RX_SCAMDETECTOR_0) }.toList()
        return hosts.isNotEmpty() && hosts.all(::isOfficial)
    }

    /** A link whose domain borrows a government/bank name but isn't on its real domain. */
    private fun fakeOfficialLink(body: String): Boolean = URL_HOST.findAll(body).any { m ->
        val host = m.groupValues[1].lowercase()
        OFFICIAL_WORDS.containsMatchIn(host) && OFFICIAL_SUFFIX.none { host == it.drop(1) || host.endsWith(it) }
    }
    private val APK = Regex("""\.apk\b""", RegexOption.IGNORE_CASE)

    private data class Pattern(val rx: Regex, val weight: Int, val reason: String)

    private val PATTERNS = listOf(
        Pattern(Regex("""\b(kyc|pan|aadhaa?r)\b.{0,40}\b(update|expire|expired|pending|suspend|block|verify|link)""", RegexOption.IGNORE_CASE), 3, "Asks you to update KYC/PAN"),
        Pattern(Regex("""\b(account|a/c|card|sim|wallet|upi)\b.{0,30}\b(block(ed)?|suspend(ed)?|deactivat(ed|e)|frozen|closed|disabled)\b""", RegexOption.IGNORE_CASE), 3, "Says your account will be blocked"),
        Pattern(Regex("""\b(electricity|power|light|current|kseb)\b.{0,50}\b(disconnect|cut|discontinu)""", RegexOption.IGNORE_CASE), 3, "Threatens an electricity cut"),
        Pattern(Regex("""\b(won|winner|lottery|lucky draw|prize|jackpot|congratulations).{0,60}\b(rs|inr|₹|claim|reward|cash)""", RegexOption.IGNORE_CASE), 3, "Prize or lottery claim"),
        Pattern(Regex("""\b(parcel|courier|package|shipment)\b.{0,50}\b(held|hold|pending|customs|undeliver|address)""", RegexOption.IGNORE_CASE), 2, "Fake parcel/courier problem"),
        Pattern(Regex("""\b(part[- ]?time|work from home|daily (income|earn)|earn rs|earn ₹|per day|youtube like|task|telegram)\b.{0,60}\b(rs|₹|inr|earn|income|salary)""", RegexOption.IGNORE_CASE), 3, "Part-time job / task scam"),
        Pattern(Regex("""\b(refund|cashback|reward points?|redeem)\b.{0,50}\b(click|link|claim|expire|today)""", RegexOption.IGNORE_CASE), 2, "Fake refund or reward"),
        Pattern(Regex("""\b(share|send|tell)\b.{0,20}\b(otp|pin|cvv|password)\b""", RegexOption.IGNORE_CASE), 3, "Asks for your OTP or PIN"),
        Pattern(Regex("""\b(loan|credit)\b.{0,40}\b(approved|sanctioned|pre-?approved)\b.{0,60}\b(click|link|apply|download)""", RegexOption.IGNORE_CASE), 2, "Instant loan offer with link"),
        Pattern(Regex("""\b(call|contact|whatsapp)\b.{0,25}(\+?91[\s-]?)?[6-9]\d{9}\b""", RegexOption.IGNORE_CASE), 1, "Asks you to call a mobile number"),
        Pattern(Regex("""\b(urgent|immediately|within 24 ?hours?|today itself|last warning|final notice|tonight)\b""", RegexOption.IGNORE_CASE), 1, "Creates urgency"),
        Pattern(Regex("""\b(customs|cbi|police|cyber cell|narcotics|court|arrest)\b""", RegexOption.IGNORE_CASE), 2, "Fake police/official threat"),
        Pattern(
            Regex(
                """\b(traffic|e-?chall+an|chall+an|rto|parivahan|fastag|v[ae]h[ie]?c(?:le|al)|red light|over-?speed(?:ing)?|no parking|e-?fine|govt\.? notice)\b.{0,90}\b(e?fine[d]?|penalty|pay|chall+an|view|pending|due|blacklist|issued)""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            ),
            3, "Fake traffic fine / e-challan",
        ),
        Pattern(Regex("""\b[A-Z]{2}[\s-]?\d{1,2}[\s-]?[A-Z]{1,3}[\s-]?\d{3,4}\b"""), 1, "Mentions a vehicle number"),
        Pattern(Regex("""\b(income tax|it refund|tax refund|gst refund)\b.{0,60}\b(refund|approved|claim|link|click|verify)""", RegexOption.IGNORE_CASE), 3, "Fake tax refund"),
        Pattern(Regex("""\b(reward points?|yono|credit points?|loyalty points?)\b.{0,60}\b(expir|redeem|today|claim)""", RegexOption.IGNORE_CASE), 3, "Fake expiring reward points"),
        Pattern(Regex("""\b(gas|lpg|indane|bharat gas|hp gas)\b.{0,60}\b(disconnect|block|kyc|subsidy)""", RegexOption.IGNORE_CASE), 3, "Fake gas connection notice"),
    )

    /**
     * Returns a risk if the message looks like a scam. [isContact] suppresses warnings for saved contacts.
     * Registered business senders (TRAI headers) are trusted unless they push an .apk download.
     */
    fun check(sender: MessageClassifier.SenderInfo, body: String, isContact: Boolean = false): Risk? {
        if (isContact) return null
        val hasLink = LINK.containsMatchIn(body)
        if (APK.containsMatchIn(body)) return Risk(5, "Asks you to install an app file (.apk)")
        if (CARRIER_FLAG.containsMatchIn(body)) return Risk(6, "Your mobile network marked this as spam")
        if (sender.type == MessageClassifier.SenderType.BUSINESS) return null
        if (hasLink && onlyOfficialLinks(body)) return null

        // Shortened links from a personal number hide where they really go.
        var score = if (hasLink) 2 else 0
        if (SHORTENER.containsMatchIn(body)) score += 1
        var reason: String? = null
        var best = 0
        if (fakeOfficialLink(body)) { score += 3; best = 3; reason = "Link imitates a government or bank website" }
        for (p in PATTERNS) {
            if (p.rx.containsMatchIn(body)) {
                score += p.weight
                if (p.weight > best) { best = p.weight; reason = p.reason }
            }
        }
        if (score < 4) return null
        val why = reason ?: if (hasLink) "Unknown number sending a link" else "Looks suspicious"
        return Risk(score, why + if (hasLink && reason != null) " and has a link" else "")
    }
}

// Compiled once (were rebuilt on every call).
private val RX_SCAMDETECTOR_0 = Regex("""[\d.]+""")
