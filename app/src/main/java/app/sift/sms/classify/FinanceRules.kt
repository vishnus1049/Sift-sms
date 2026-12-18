package app.sift.sms.classify

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Finance rules that need knowledge about who sent an SMS (bank, card issuer, wallet, telecom, biller…)
 * and which wording means money really moved. Pure Kotlin, unit-tested.
 */
object FinanceRules {

    enum class Kind { BANK, CARD, WALLET, NON_ACCOUNT, UNKNOWN }

    private data class Family(val name: String, val kind: Kind)

    /** TRAI header (without operator prefix / suffix) → bank family. Several headers can share one family. */
    private val FAMILIES: Map<String, Family> = buildMap {
        fun add(name: String, kind: Kind, vararg headers: String) = headers.forEach { h -> this[h] = Family(name, kind) }
        add("HDFC Bank", Kind.BANK, "HDFCBK", "HDFCBN", "HDFCSM")
        add("ICICI Bank", Kind.BANK, "ICICIB", "ICICIT", "ICICIO", "ICICBK")
        add("SBI", Kind.BANK, "SBIINB", "SBIUPI", "ATMSBI", "SBYONO", "SBIPSG", "SBIBNK", "CBSSBI", "SBIOTP", "SBINEF", "SBIDGT")
        add("Axis Bank", Kind.BANK, "AXISBK", "AXISIN", "AXISBN")
        add("Kotak Bank", Kind.BANK, "KOTAKB", "KOTAKM")
        add("IDFC First", Kind.BANK, "IDFCFB", "IDFCBK")
        add("Federal Bank", Kind.BANK, "FEDBNK", "FEDFIB", "FEDBKM")
        add("South Indian Bank", Kind.BANK, "SIBSMS", "SIBLTD", "SIBANK")
        add("Canara Bank", Kind.BANK, "CANBNK", "CANARA", "CNRBNK")
        add("PNB", Kind.BANK, "PNBSMS", "PNBBNK")
        add("Bank of India", Kind.BANK, "BOIIND", "BOIBNK")
        add("Bank of Baroda", Kind.BANK, "BOBTXN", "BOBSMS", "BOBCRD")
        add("Union Bank", Kind.BANK, "UNIONB", "UBISMS")
        add("Indian Bank", Kind.BANK, "INDBNK")
        add("Yes Bank", Kind.BANK, "YESBNK")
        add("IndusInd Bank", Kind.BANK, "INDUSB", "INDUSL")
        add("AU Bank", Kind.BANK, "AUBANK")
        add("CSB Bank", Kind.BANK, "CSBBNK")
        add("KVB", Kind.BANK, "KVBANK")
        add("ESAF Bank", Kind.BANK, "ESAFBK")
        add("DBS Bank", Kind.BANK, "DBSBNK")
        add("IPPB", Kind.BANK, "IPPBNK")
        add("Airtel Payments Bank", Kind.BANK, "AIRBNK", "AIRPAY")
        add("Jio Payments", Kind.BANK, "JIOPBK")
        add("Paytm", Kind.WALLET, "PAYTMB", "PAYTMW")
        add("SBI Card", Kind.CARD, "SBICRD", "SBICGV", "MYSBIC", "SBICPN")
        add("Amex", Kind.CARD, "AMEXIN")
        add("OneCard", Kind.CARD, "ONECRD")
        add("Amazon Pay", Kind.WALLET, "QCAMZN", "AMZPAY", "AMAZPY")
        add("MobiKwik", Kind.WALLET, "MOBIKW")
        add("PhonePe", Kind.WALLET, "PHONPE")
        // Never accounts: telecom, utilities, government, merchants, loyalty and cashback programmes.
        add("Airtel", Kind.NON_ACCOUNT, "AIRTEL", "AIRBIL", "AIRINF", "AIRWBK", "AIRDOT", "AIROAM")
        add("Jio", Kind.NON_ACCOUNT, "JIOINF", "JIOSVC", "JIOMRT", "JIOCPN", "JIOTHG", "JTHING")
        add("Vi", Kind.NON_ACCOUNT, "VIINFO", "VICARE", "VIBILL")
        add("BSNL", Kind.NON_ACCOUNT, "BSNLIN", "CTOPUP", "BSNLEB", "EKMKTG")
        add("Parivahan", Kind.NON_ACCOUNT, "VAAHAN", "PARIVN", "VAHAN")
        add("Kerala Water Authority", Kind.NON_ACCOUNT, "KWAPAY", "KWAKER")
        add("KSEB", Kind.NON_ACCOUNT, "KSEBOK", "KSEBLT")
        add("Indian Oil", Kind.NON_ACCOUNT, "IOCMKT", "IOCLTD", "INDOIL")
        add("CashKaro", Kind.NON_ACCOUNT, "CSHKRO")
        add("CRED", Kind.NON_ACCOUNT, "CREDIN", "CREDCL")
        add("TRAI", Kind.NON_ACCOUNT, "TRAIND")
    }

    /** Display name of the bank family for a sender header, e.g. "SBYONO" → "SBI". */
    /** Billers whose sender IDs don't read well as names. */
    private val BILLERS = mapOf(
        "KFONLT" to "KFON", "KFONIN" to "KFON", "KSEBLT" to "KSEB", "KSEBSC" to "KSEB", "KSEBIN" to "KSEB",
        "AIRBIL" to "Airtel", "AIRTEL" to "Airtel", "JIOPAY" to "Jio", "JIOINF" to "Jio", "BSNLKL" to "BSNL", "BSNLIN" to "BSNL",
        // Government
        "NDMAEW" to "Disaster alerts (NDMA)", "TRAIND" to "TRAI",
        // Grouped with a telecom for Finance, but a different brand in the chat list.
        "JIOMRT" to "JioMart", "JIOTHG" to "JioThings", "JTHING" to "JioThings",
    )

    /** A readable name for a known bank / card / wallet / biller sender ID, else null (never a guess). */
    fun knownName(header: String?): String? {
        val h = header?.uppercase() ?: return null
        return BILLERS[h] ?: FAMILIES[h]?.name
    }

    fun family(header: String?): String? {
        if (header == null) return null
        return FAMILIES[header.uppercase()]?.name ?: Extractors.prettyHeader(header)
    }

    fun kind(header: String?): Kind {
        if (header == null) return Kind.UNKNOWN
        FAMILIES[header.uppercase()]?.let { return it.kind }
        // Local self-government bodies ("IKMLSG"), RTO/transport, utilities.
        if (NON_ACCOUNT_HEADER.containsMatchIn(header)) return Kind.NON_ACCOUNT
        return Kind.UNKNOWN
    }

    private val NON_ACCOUNT_HEADER = Regex("""LSG$|LSGD$|^GOV|RTO|MVD|KSRTC|IRCTC|^EPFO""", RegexOption.IGNORE_CASE)

    fun isBankLike(header: String?) = kind(header).let { it == Kind.BANK || it == Kind.CARD || it == Kind.WALLET }

    /**
     * May this sender appear under Accounts? Known banks, card issuers and wallets: yes. Telecom, billers, government,
     * loyalty: never. Unknown senders only when the SMS names an account or card number.
     */
    fun canBeAccount(header: String?, tail: String?): Boolean = when (kind(header)) {
        Kind.BANK, Kind.CARD, Kind.WALLET -> true
        Kind.NON_ACCOUNT -> false
        Kind.UNKNOWN -> tail != null
    }

    // ------------------------------------------------------------------ wording

    /** "If not received", "not yet received", "yet to be received": never a credit. Replaced with spaces (indices kept). */
    private val NEGATED_RECEIPT = Regex(
        """\b(?:if\s+)?(?:not|never)\s+(?:yet\s+)?(?:been\s+)?received\b|\byet\s+to\s+(?:be\s+)?receive[d]?\b|\bnot\s+receive[d]?\b""",
        RegexOption.IGNORE_CASE,
    )

    fun maskNegated(text: String): String = NEGATED_RECEIPT.replace(text) { " ".repeat(it.value.length) }

    /** Operator recharge confirmation (not the bank's debit): "Recharge with Rs.147 … main balance … Validity". */
    private val TELECOM_RECHARGE = Regex(
        """\brecharge\s*(?:of|with|for|:)?\s*(?:rs\.?|inr|₹)|\brecharge\s*(?:is\s*|was\s*|has\s*been\s*)?success|\btalk\s*-?\s*time\b|\bmain\s*bal(?:ance)?\b""",
        RegexOption.IGNORE_CASE,
    )
    private val BANK_CONTEXT = Regex("""\b(?:a/?c|acct|account|card|upi|vpa|neft|imps|rtgs|debited\s*from)\b""", RegexOption.IGNORE_CASE)

    fun isTelecomRecharge(text: String): Boolean = TELECOM_RECHARGE.containsMatchIn(text) && !BANK_CONTEXT.containsMatchIn(text)

    /** Bill / statement notices: something is due, no money has moved yet. */
    private val STATEMENT_NOTICE = Regex(
        // "Statement" alone (ICICI) or "E-statement" (SBI); "Total of Rs X or minimum of Rs Y is due by …".
        """\b(?:e-?\s*)?statement\b|\btotal\s*(?:amt|amount)\.?\s*due\b|\bmin(?:imum)?\.?\s*(?:amt|amount)\.?\s*due\b|\bpayable\s*by\b|\bamount\s*due\s*of\b|\bminimum\s*(?:of\s*)?(?:rs\.?|inr|₹)\s*[\d,.]+\s*(?:is\s*)?due\b|\bis\s*due\s*(?:by|on)\b|\bdue\s*(?:by|on|date)\s*[:\-]|\bpayable\s*amount\b|\bamount\s*(?:to\s*be\s*paid|payable)\b|\bbill\s*(?:summary|has\s*been\s*generated|is\s*generated)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val REAL_ACTION = Regex(
        """\b(?:credited|debited|spent|withdrawn|deducted)\b|\bpayment\b.{0,60}?\b(?:received|credited|successful)\b|\breceived\s*(?:a\s*)?payment\b""",
        RegexOption.IGNORE_CASE,
    )

    fun isStatementNotice(text: String): Boolean {
        val t = maskNegated(text)
        return STATEMENT_NOTICE.containsMatchIn(t) && !REAL_ACTION.containsMatchIn(t)
    }

    /** "Your payment of Rs 100 for … has been received. Receipt No: …" — a receipt, not income. */
    private val PAYMENT_RECEIPT = Regex(
        """\bpayment\s*of\s*(?:rs\.?|inr|₹)\s*[\d,]+(?:\.\d{1,2})?\b.{0,80}?\b(?:has\s*been\s*|is\s*|was\s*)?received\b|\breceipt\s*(?:no|number|#)\b|\bthank\s*you\s*for\s*(?:the\s*|your\s*)?payment\b""",
        RegexOption.IGNORE_CASE,
    )

    /** A receipt from a non-bank (government body, school, utility, shop). Bank card-payment receipts don't count. */
    fun isNonBankReceipt(header: String?, text: String): Boolean =
        !isBankLike(header) && PAYMENT_RECEIPT.containsMatchIn(text) && !CARD_OR_OWN_ACCOUNT.containsMatchIn(text)

    /** Card-payment receipts and "received in your account" are real money events, not receipts. */
    private val CARD_OR_OWN_ACCOUNT = Regex("""\bcredit\s*card\b|\b(?:in|to|into)\s*your\s*(?:a/?c|acct|account|wallet)\b""", RegexOption.IGNORE_CASE)

    /** "… credited to Beneficiary AC NO. XX9649 at IDFB0080675": money you SENT. */
    private val BENEFICIARY = Regex(
        """\bcredited\s*to\s*(?:the\s*)?beneficiary\b|\bbeneficiary\s*(?:a/?c|ac|account)\b|\btransferred\s*to\s*(?:the\s*)?beneficiary\b""",
        RegexOption.IGNORE_CASE,
    )

    fun isOutgoingTransfer(text: String): Boolean = BENEFICIARY.containsMatchIn(text)

    private val BENEFICIARY_TAIL = Regex("""beneficiary\s*(?:a/?c|ac|account)\s*(?:no\.?)?\s*[:\-]?\s*[xX*.]*\s*(\d{3,6})""", RegexOption.IGNORE_CASE)
    private val OWN_TAIL = Regex("""\b(?:from|your)\s*(?:a/?c|ac|acct|account)\s*(?:no\.?)?\s*[:\-]?\s*[xX*.]+\s*(\d{3,6})\b""", RegexOption.IGNORE_CASE)
    private val IFSC = Regex("""\b([A-Z]{4})0[A-Z0-9]{6}\b""")

    private val IFSC_BANKS = mapOf(
        "IDFB" to "IDFC First", "SBIN" to "SBI", "HDFC" to "HDFC Bank", "ICIC" to "ICICI Bank", "UTIB" to "Axis Bank",
        "SIBL" to "South Indian Bank", "CNRB" to "Canara Bank", "FDRL" to "Federal Bank", "KKBK" to "Kotak Bank",
        "PUNB" to "PNB", "BARB" to "Bank of Baroda", "UBIN" to "Union Bank", "IDIB" to "Indian Bank", "YESB" to "Yes Bank",
        "INDB" to "IndusInd Bank", "AUBL" to "AU Bank", "CSBK" to "CSB Bank", "KVBL" to "KVB", "ESMF" to "ESAF Bank",
        "BKID" to "Bank of India", "IPOS" to "IPPB", "AIRP" to "Airtel Payments Bank", "PYTM" to "Paytm Payments Bank",
        "KLGB" to "Kerala Gramin Bank", "DBSS" to "DBS Bank", "JIOP" to "Jio Payments",
    )

    fun ifscBank(code: String): String? = IFSC_BANKS[code.take(4).uppercase()]

    /** The user's own account in an outgoing-transfer SMS ("from A/c XX1473"), never the beneficiary's. */
    fun ownTailInTransfer(text: String): String? = OWN_TAIL.find(text)?.groupValues?.get(1)?.takeLast(4)

    /** "IDFC First ••9649" from the beneficiary details, or null. */
    fun beneficiaryLabel(text: String): String? {
        val tail = BENEFICIARY_TAIL.find(text)?.groupValues?.get(1)?.takeLast(4)
        val bank = IFSC.find(text)?.groupValues?.get(1)?.let(::ifscBank)
        return when {
            bank != null && tail != null -> "$bank ••$tail"
            bank != null -> bank
            tail != null -> "A/c ••$tail"
            else -> null
        }
    }

    // ------------------------------------------------------------------ accounts

    data class AcctRef(val key: String, val family: String, val tail: String?, val credit: Boolean)

    /**
     * Which accounts are the same one seen through different senders. Returns oldKey → surviving key.
     * - Same family and the last digits match (one tail ends with the other, 2+ digits): one account.
     * - An entry without a number joins the only numbered account of the same family and type.
     */
    fun mergeKeys(refs: List<AcctRef>): Map<String, String> {
        val out = HashMap<String, String>()
        refs.groupBy { it.family }.forEach { (_, group) ->
            val numbered = group.filter { it.tail != null }.sortedByDescending { it.tail!!.length }
            val canon = ArrayList<AcctRef>()
            for (r in numbered) {
                val t = r.tail!!
                val target = canon.firstOrNull { c -> c.credit == r.credit && t.length >= 2 && c.tail!!.endsWith(t) }
                if (target == null) canon += r else out[r.key] = target.key
            }
            group.filter { it.tail == null }.forEach { r ->
                val same = canon.filter { it.credit == r.credit }
                if (same.size == 1) out[r.key] = same[0].key
            }
        }
        return out
    }

    // ------------------------------------------------------------------ subscriptions

    private val SERVICE_NAMES = listOf(
        Regex("""\bzee\s*5\b|\bzee\s*entertain|\bzeeentertain""", RegexOption.IGNORE_CASE) to "ZEE5",
        Regex("""\bgoogle\s*play\b""", RegexOption.IGNORE_CASE) to "Google Play",
        Regex("""\bgoogle\s*one\b""", RegexOption.IGNORE_CASE) to "Google One",
        Regex("""\byoutube\b""", RegexOption.IGNORE_CASE) to "YouTube Premium",
        Regex("""\bspotify\b""", RegexOption.IGNORE_CASE) to "Spotify",
        Regex("""\bnetflix\b""", RegexOption.IGNORE_CASE) to "Netflix",
        Regex("""\b(?:jio\s*)?hotstar\b""", RegexOption.IGNORE_CASE) to "JioHotstar",
        Regex("""\bamazon\s*prime\b|\bprime\s*video\b""", RegexOption.IGNORE_CASE) to "Amazon Prime",
        Regex("""\bsony\s*liv\b|\bsonyliv\b""", RegexOption.IGNORE_CASE) to "SonyLIV",
        Regex("""\bapple\s*(?:\.com|media|services)\b|\bicloud\b""", RegexOption.IGNORE_CASE) to "Apple",
        Regex("""\bmicrosoft\b""", RegexOption.IGNORE_CASE) to "Microsoft",
        Regex("""\bopenai\b|\bchatgpt\b""", RegexOption.IGNORE_CASE) to "ChatGPT",
    )

    /** "Autopay for Google Play" → "Google Play"; "ZEE ENTERTAINMENT ENTERPRISES LIMIT" → "ZEE5". */
    fun serviceName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("""^(?:auto\s*-?\s*pay|e-?\s*mandate|mandate|subscription|standing\s*instruction)\s+(?:for|of|to)\s+""", RegexOption.IGNORE_CASE), "")
        SERVICE_NAMES.firstOrNull { it.first.containsMatchIn(cleaned) }?.let { return it.second }
        return cleaned
    }

    /** True for names that are just the word "Autopay" etc. (not a merchant). */
    fun isGenericMandateWord(name: String) =
        Regex("""^(?:auto\s*-?\s*pay|e-?\s*mandate|mandate|subscription|standing\s*instruction|recurring\s*payment)$""", RegexOption.IGNORE_CASE).matches(name.trim())

    /** How often a recurring payment repeats, from the dates it was (or will be) charged. */
    data class Recurrence(val periodDays: Int?, val next: LocalDate?, val last: LocalDate)

    /**
     * - Two or more charge dates: the typical gap decides monthly / quarterly / yearly / weekly. If a whole expected
     *   cycle passed with no new notice (banks must send one before every e-mandate debit), it's no longer recurring.
     * - One date in the future (from a pre-debit notice): that date, repeat unknown.
     * - One date in the past: repeat unknown, no guessed next date.
     */
    fun recurrence(dates: List<LocalDate>, today: LocalDate): Recurrence {
        require(dates.isNotEmpty())
        // Several notices for the same debit (pre-debit + executed) count once.
        val days = dates.sorted().fold(ArrayList<LocalDate>()) { acc, d ->
            if (acc.isEmpty() || ChronoUnit.DAYS.between(acc.last(), d) > 5) acc += d
            acc
        }
        val last = days.last()
        if (days.size >= 2) {
            val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }.sorted()
            val g = gaps[gaps.size / 2]
            val period = when (g) {
                in 6..8 -> 7
                in 25..35 -> 30
                in 80..100 -> 91
                in 170..195 -> 182
                in 330..400 -> 365
                else -> null
            }
            if (period != null) {
                val stepMonths = when (period) { 30 -> 1L; 91 -> 3L; 182 -> 6L; 365 -> 12L; else -> 0L }
                fun step(d: LocalDate) = if (stepMonths > 0) d.plusMonths(stepMonths) else d.plusDays(period.toLong())
                var next = step(last)
                if (last.isAfter(today.minusDays(1))) next = last
                // A missed cycle (no notice ~2 weeks after it was due) means it stopped or changed.
                if (!last.isAfter(today.minusDays(1)) && next.isBefore(today.minusDays(15))) return Recurrence(null, null, last)
                while (next.isBefore(today.minusDays(1))) next = step(next)
                return Recurrence(period, next, last)
            }
            return Recurrence(null, if (last.isAfter(today.minusDays(1))) last else null, last)
        }
        return Recurrence(null, if (last.isAfter(today.minusDays(1))) last else null, last)
    }

    /** Monthly-equivalent amount, or null when the repeat is unknown. */
    fun perMonth(amount: Double, periodDays: Int?): Double? = when (periodDays) {
        null -> null
        30 -> amount
        365 -> amount / 12
        182 -> amount / 6
        91 -> amount / 3
        else -> amount * 30.4 / periodDays
    }
}
