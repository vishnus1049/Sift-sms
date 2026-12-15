package app.sift.sms.classify

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Structured data pulled out of bill and travel SMS. Pure Kotlin + java.time (API 26+),
 * unit-tested on the JVM.
 */
object Extractors {

    // ------------------------------------------------------------------ dates

    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "sept" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private const val MON = """(jan|feb|mar|apr|may|jun|jul|aug|sept?|oct|nov|dec)[a-z]*"""

    private data class DateHit(val date: LocalDate, val start: Int, val end: Int)

    private val NUMERIC = Regex("""(?<!\d)(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})(?!\d)""")
    private val ISO = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)""")
    private val DAY_MON_YEAR = Regex("""(?<!\d)(\d{1,2})(?:st|nd|rd|th)?[\s\-/.,]*$MON[\s\-/.,']*(\d{4}|\d{2})?(?![\d:])""", RegexOption.IGNORE_CASE)
    private val MON_DAY_YEAR = Regex("""\b$MON[\s\-.]+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s*(\d{4}))?(?!\d)""", RegexOption.IGNORE_CASE)

    private fun year(y: String?, month: Int, day: Int, today: LocalDate): Int? {
        if (y.isNullOrEmpty()) {
            // No year: assume the next occurrence within the coming ~10 months.
            val thisYear = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
            return if (thisYear.isBefore(today.minusDays(60))) today.year + 1 else today.year
        }
        val n = y.toInt()
        return if (y.length == 2) 2000 + n else n
    }

    private fun build(y: Int?, m: Int, d: Int): LocalDate? =
        if (y == null) null else runCatching { LocalDate.of(y, m, d) }.getOrNull()

    private fun allDates(text: String, today: LocalDate): List<DateHit> {
        val out = mutableListOf<DateHit>()
        ISO.findAll(text).forEach { m ->
            build(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
                ?.let { out += DateHit(it, m.range.first, m.range.last) }
        }
        NUMERIC.findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            if (out.any { m.range.first in it.start..it.end }) return@forEach
            build(year(m.groupValues[3], mo, d, today), mo, d)?.let { out += DateHit(it, m.range.first, m.range.last) }
        }
        DAY_MON_YEAR.findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt()
            val mo = MONTHS[m.groupValues[2].lowercase().take(4).let { if (it == "sept") it else it.take(3) }] ?: return@forEach
            build(year(m.groupValues[3], mo, d, today), mo, d)?.let { out += DateHit(it, m.range.first, m.range.last) }
        }
        MON_DAY_YEAR.findAll(text).forEach { m ->
            if (out.any { m.range.first in it.start..it.end || it.start in m.range }) return@forEach
            val mo = MONTHS[m.groupValues[1].lowercase().take(4).let { if (it == "sept") it else it.take(3) }] ?: return@forEach
            val d = m.groupValues[2].toInt()
            build(year(m.groupValues[3], mo, d, today), mo, d)?.let { out += DateHit(it, m.range.first, m.range.last) }
        }
        return out.sortedBy { it.start }
    }

    private val DUE_KEY = Regex(
        """(due\s*(?:date|on|by|dt)?|pay(?:ment)?\s*by|payable\s*by|last\s*date|before|expir(?:es|y|ing)?\s*(?:on|date)?|valid\s*till|renew\s*by|validity\s*ends?)""",
        RegexOption.IGNORE_CASE,
    )

    /** Due / expiry date: the date closest after a "due/expires/pay by" phrase. */
    fun dueDate(text: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val dates = allDates(text, today)
        if (dates.isEmpty()) return null
        val keys = DUE_KEY.findAll(text).map { it.range.last }.toList()
        if (keys.isEmpty()) return null
        return dates.minByOrNull { d -> keys.filter { it <= d.start }.minOfOrNull { d.start - it } ?: Int.MAX_VALUE }
            ?.takeIf { d -> keys.any { it <= d.start && d.start - it <= 40 } }
            ?.date
    }

    // ------------------------------------------------------------------ bills

    data class BillInfo(val amount: String?, val minDue: String?, val due: LocalDate?)

    private val MONEY = """(?:rs\.?|inr|₹)\s*([\d,]+(?:\.\d{1,2})?)"""
    private val TOTAL_DUE = Regex(
        """(?:total\s*(?:amt|amount)?\s*due|amount\s*due|amt\s*due|bill\s*(?:amount|amt|of)|outstanding(?:\s*amount)?|payable|recharge\s*of|bill\s*for[^.]{0,30}?)\s*(?:is|of|:|-)?\s*$MONEY""",
        RegexOption.IGNORE_CASE,
    )
    private val MIN_DUE = Regex("""min(?:imum)?\.?\s*(?:amt|amount)?\s*due\s*(?:is|of|:|-)?\s*$MONEY""", RegexOption.IGNORE_CASE)
    private val ANY_MONEY = Regex(MONEY, RegexOption.IGNORE_CASE)

    fun bill(text: String, today: LocalDate = LocalDate.now()): BillInfo? {
        val due = dueDate(text, today)
        val total = TOTAL_DUE.find(text)?.groupValues?.get(1) ?: ANY_MONEY.find(text)?.groupValues?.get(1)
        val min = MIN_DUE.find(text)?.groupValues?.get(1)
        if (due == null && total == null) return null
        return BillInfo(total?.trimEnd('.', ','), min?.trimEnd('.', ','), due)
    }

    // ------------------------------------------------------------------ travel

    enum class TravelKind { TRAIN, FLIGHT, BUS }

    data class TravelInfo(
        val kind: TravelKind,
        val pnr: String?,
        val number: String?,
        val date: LocalDate?,
        val time: String?,
        val from: String?,
        val to: String?,
        val seat: String?,
        val passenger: String? = null,
    ) {
        val route: String? get() = if (from != null && to != null) "$from → $to" else null
    }

    private val TRAIN_PNR = Regex("""\bPNR\s*(?:no\.?|number)?\s*[:\-]?\s*(\d{10})\b""", RegexOption.IGNORE_CASE)
    private val TRAIN_NO = Regex("""\b(?:TRN|Train(?:\s*No\.?)?)\s*[:\-]?\s*(\d{5})\b""", RegexOption.IGNORE_CASE)
    private val DOJ = Regex("""\b(?:DOJ|Date\s*of\s*Journey|Journey\s*Date)\s*[:\-]?\s*""", RegexOption.IGNORE_CASE)
    private val ROUTE = Regex("""\b([A-Z]{2,5})\s*(?:-|→|to)\s*([A-Z]{2,5})\b""")
    private val ROUTE_WORDS = Regex("""\bfrom\s+([A-Za-z][A-Za-z .]{1,30}?)\s+to\s+([A-Za-z][A-Za-z .]{1,30}?)(?=[\s,.]|$)""", RegexOption.IGNORE_CASE)
    private val DEP = Regex("""\b(?:Dep(?:arture)?|ETD|Departs?|Boarding)\s*(?:time)?\s*[:\-]?\s*(\d{1,2}[:.]\d{2})""", RegexOption.IGNORE_CASE)
    private val ANY_TIME = Regex("""\b(\d{1,2}:\d{2})\s*(?:hrs?|am|pm)?\b""", RegexOption.IGNORE_CASE)
    private val COACH_BERTH = Regex("""\b(?:CNF/)?([A-Z]{1,2}\d{1,2})[\s/,-]+(\d{1,3})\b""")
    private val FLIGHT_PNR = Regex("""\b(?:PNR|booking\s*(?:ref(?:erence)?|code|id)|confirmation\s*(?:code|no\.?))\s*(?:is|:|-)?\s*([A-Z0-9]{6})\b""", RegexOption.IGNORE_CASE)
    private val FLIGHT_NO = Regex("""\b(6E|AI|UK|SG|QP|IX|I5|G8|9I|S5|EK|QR|EY|SQ|TG|MH|FZ|WY|GF)\s?-?\s?(\d{2,4})\b""")
    private val FLIGHT_WORD = Regex("""\b(flight|boarding|web check-?in|airline|indigo|air india|vistara|spicejet|akasa)\b""", RegexOption.IGNORE_CASE)
    private val BUS_WORD = Regex("""\b(bus|redbus|ksrtc|abhibus|operator)\b""", RegexOption.IGNORE_CASE)
    private val TRAIN_WORD = Regex("""\b(irctc|train|coach|berth|DOJ|TRN)\b""", RegexOption.IGNORE_CASE)
    private val IATA_STOP = setOf("PNR", "DOJ", "TRN", "OTP", "INR", "UPI", "SMS", "CNF", "RAC", "WL", "GST", "HRS", "DEP", "ARR")

    private fun dateAfter(regex: Regex, text: String, today: LocalDate): LocalDate? {
        val m = regex.find(text) ?: return null
        return allDates(text.substring(m.range.last + 1), today).firstOrNull()?.takeIf { it.start <= 3 }?.date
    }

    private fun route(text: String): Pair<String, String>? {
        ROUTE.findAll(text).forEach { m ->
            val a = m.groupValues[1]; val b = m.groupValues[2]
            if (a !in IATA_STOP && b !in IATA_STOP) return a to b
        }
        ROUTE_WORDS.find(text)?.let { return it.groupValues[1].trim() to it.groupValues[2].trim() }
        return null
    }

    fun travel(text: String, today: LocalDate = LocalDate.now()): TravelInfo? {
        val r = route(text)
        val firstDate = allDates(text, today).firstOrNull()?.date
        val time = DEP.find(text)?.groupValues?.get(1)?.replace('.', ':') ?: ANY_TIME.find(text)?.groupValues?.get(1)

        val trainPnr = TRAIN_PNR.find(text)?.groupValues?.get(1)
        val trainNo = TRAIN_NO.find(text)?.groupValues?.get(1)
        if (trainPnr != null && (trainNo != null || TRAIN_WORD.containsMatchIn(text))) {
            val seat = COACH_BERTH.find(text)?.let { "${it.groupValues[1]} / ${it.groupValues[2]}" }
            return TravelInfo(
                TravelKind.TRAIN, trainPnr, trainNo, dateAfter(DOJ, text, today) ?: firstDate,
                time, r?.first, r?.second, seat,
            )
        }

        val flightNo = FLIGHT_NO.find(text)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" }
        if (flightNo != null || FLIGHT_WORD.containsMatchIn(text)) {
            val pnr = FLIGHT_PNR.find(text)?.groupValues?.get(1)?.uppercase()
            if (pnr == null && flightNo == null) return null
            return TravelInfo(TravelKind.FLIGHT, pnr, flightNo, firstDate, time, r?.first, r?.second, null)
        }

        if (BUS_WORD.containsMatchIn(text) && (firstDate != null || r != null)) {
            val pnr = Regex("""\b(?:PNR|Ticket\s*(?:No\.?|ID))\s*[:\-]?\s*([A-Z0-9]{5,15})\b""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)
            val seat = Regex("""\bseat(?:s)?\s*(?:no\.?)?\s*[:\-]?\s*([A-Z0-9, ]{1,15})""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()
            return TravelInfo(TravelKind.BUS, pnr, null, firstDate, time, r?.first, r?.second, seat)
        }
        return null
    }

    // ------------------------------------------------------------------ finance

    data class TxnInfo(
        val amount: Double,
        val debit: Boolean,
        val accountTail: String?,
        val isCard: Boolean,
        val balance: Double?,
        val balanceIsLimit: Boolean,
        val merchant: String?,
    )

    private val BANKS = mapOf(
        "HDFCBK" to "HDFC Bank", "HDFCBN" to "HDFC Bank", "ICICIB" to "ICICI Bank", "ICICIT" to "ICICI Bank",
        "SBIINB" to "SBI", "SBIUPI" to "SBI", "SBICRD" to "SBI Card", "ATMSBI" to "SBI", "AXISBK" to "Axis Bank",
        "KOTAKB" to "Kotak Bank", "IDFCFB" to "IDFC First", "FEDBNK" to "Federal Bank", "FEDFIB" to "Federal Bank",
        "SIBSMS" to "South Indian Bank", "CANBNK" to "Canara Bank", "PNBSMS" to "PNB", "BOIIND" to "Bank of India",
        "UNIONB" to "Union Bank", "INDBNK" to "Indian Bank", "YESBNK" to "Yes Bank", "IndusB" to "IndusInd Bank",
        "INDUSB" to "IndusInd Bank", "AUBANK" to "AU Bank", "CSBBNK" to "CSB Bank", "KVBANK" to "KVB",
        "ESAFBK" to "ESAF Bank", "AMEXIN" to "Amex", "ONECRD" to "OneCard", "PAYTMB" to "Paytm", "JIOPBK" to "Jio Payments",
        "AIRTEL" to "Airtel", "JIOINF" to "Jio", "VIINFO" to "Vi", "KSEBOK" to "KSEB", "KSEBLT" to "KSEB",
        "BSNLIN" to "BSNL", "BAJAJF" to "Bajaj Finance", "ACTFBR" to "ACT Fibernet", "TATAPL" to "Tata Play", "IRCTCI" to "IRCTC",
    )

    fun prettyHeader(header: String): String =
        BANKS[header.uppercase()] ?: BANKS[header] ?: header.lowercase().replaceFirstChar { it.uppercase() }

    private val TAIL = Regex(
        """\b(?:a/?c|acct|account|card|a/c\s*no\.?)\b[^0-9xX*]{0,18}?(?:ending(?:\s*(?:with|in))?\s*)?[:\-]?\s*[xX*.]+\s*(\d{3,6})\b|""" +
            """\b(?:card|a/?c|account)\s*(?:no\.?\s*)?ending(?:\s*(?:with|in))?\s*[:\-]?\s*(\d{4})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val BAL_KEY = Regex(
        """(avl\.?\s*(?:bal|balance|lmt|limit)|available\s*(?:bal|balance|limit|credit\s*limit)|a/c\s*bal(?:ance)?|\bbal(?:ance)?\b|\blimit\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val MONEY_RX = Regex(MONEY, RegexOption.IGNORE_CASE)
    private val DEBIT_RX = Regex("""\b(debited|debit(?!\s*card)|spent|withdrawn|paid|sent|deducted|purchase|dr\.?|used)\b""", RegexOption.IGNORE_CASE)
    private val CREDIT_RX = Regex("""\b(credited|credit(?!\s*card|\s*limit|\s*score|\s*points?)|received|deposited|refund(?:ed)?|cr\.?)\b""", RegexOption.IGNORE_CASE)
    private val MERCHANT_RX = listOf(
        Regex("""\b(?:to|from)\s*:\s*(?:[A-Z0-9]{6,}\s*:\s*)?([A-Za-z][A-Za-z .]{1,30}?)(?=\s+(?:sug\s+)?bal|\s*[.,;]|\s+on\b|$)""", RegexOption.IGNORE_CASE),
        Regex(""";\s*([A-Za-z][A-Za-z0-9 &.'*-]{1,30}?)\s+credited""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+([A-Za-z0-9][A-Za-z0-9 &.'*_-]{1,30}?)(?=\s+on\b|\s+via\b|\s*[.,;]|\s+avl|\s+ref|$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:to|towards)\s+(?:VPA\s+)?([A-Za-z0-9][A-Za-z0-9 &.@'_-]{1,30}?)(?=\s+on\b|\s+via\b|\s+UPI|\s*[.,;(]|\s+ref|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+(?:VPA\s+)?([A-Za-z0-9][A-Za-z0-9 &.@'_-]{1,30}?)(?=\s+on\b|\s+via\b|\s+UPI|\s*[.,;(]|\s+ref|$)""", RegexOption.IGNORE_CASE),
    )
    private val MERCHANT_STOP = Regex("""^(your|you|a/?c|ac|acct|account|card|rs|inr|bank|the|upi|xx\d*)\b""", RegexOption.IGNORE_CASE)

    private fun money(s: String) = s.replace(",", "").trimEnd('.').toDoubleOrNull()

    /** "debited by 250.0", "credited with INR 500", "debited for Rs 2,340.00" */
    private val VERB_AMOUNT = Regex(
        """\b(?:debited|credited|debit|credit|withdrawn|deducted|paid|received|spent)\s*[:\-]?\s*(?:by|with|for|of)?\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Debit/credit details from a bank, card or UPI SMS. Returns null if it isn't a money movement. */
    fun transaction(text: String): TxnInfo? {
        val amountMatch = MONEY_RX.find(text) ?: return null
        val debitAt = DEBIT_RX.find(text)?.range?.first
        val creditAt = CREDIT_RX.find(text)?.range?.first
        if (debitAt == null && creditAt == null) return null
        val debit = when {
            creditAt == null -> true
            debitAt == null -> false
            else -> debitAt <= creditAt
        }
        val amount = VERB_AMOUNT.find(text)?.groupValues?.get(1)?.let(::money)?.takeIf { it > 0 }
            ?: money(amountMatch.groupValues[1]) ?: return null
        val tailMatch = TAIL.find(text)
        val tail = tailMatch?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        val isCard = tailMatch?.value?.contains("card", ignoreCase = true) == true ||
            Regex("""\bcredit\s*card\b|\bdebit\s*card\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        var balance: Double? = null
        var isLimit = false
        for (k in BAL_KEY.findAll(text)) {
            val after = text.substring(k.range.last + 1, minOf(text.length, k.range.last + 70))
            val m = MONEY_RX.find(after) ?: continue
            balance = money(m.groupValues[1])
            isLimit = k.value.contains("l", ignoreCase = true) && Regex("lmt|limit", RegexOption.IGNORE_CASE).containsMatchIn(k.value)
            break
        }
        val merchant = MERCHANT_RX.asSequence().mapNotNull { rx ->
            rx.find(text)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')
        }.firstOrNull { it.length >= 2 && !MERCHANT_STOP.containsMatchIn(it) && it.any(Char::isLetter) }
        return TxnInfo(amount, debit, tail, isCard, balance, isLimit, merchant)
    }

    /** Balance-only messages ("Avl Bal in A/c XX4417 is INR 52,310.77"). */
    fun balanceOnly(text: String): Pair<String?, Double>? {
        val k = BAL_KEY.find(text) ?: return null
        val after = text.substring(k.range.last + 1, minOf(text.length, k.range.last + 90))
        val m = MONEY_RX.find(after) ?: return null
        val tailMatch = TAIL.find(text)
        val tail = tailMatch?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        return tail to (money(m.groupValues[1]) ?: return null)
    }

    // ------------------------------------------------------------------ credit card statements

    data class CardStatement(val tail: String?, val totalDue: Double?, val minDue: Double?, val due: LocalDate?)

    private val CARD_WORD = Regex("""\bcredit\s*card\b|\bcard\b""", RegexOption.IGNORE_CASE)
    private val STATEMENT_WORD = Regex("""\b(statement|total\s*(?:amt|amount)?\s*due|min(?:imum)?\.?\s*(?:amt|amount)?\s*due|payment\s*due|bill(?:ed)?\s*amount)\b""", RegexOption.IGNORE_CASE)
    private val CARD_PAYMENT = Regex(
        """(payment|paid).{0,60}(received|credited|successful|thank you)|thank\s*you\s*for\s*(?:the\s*|your\s*)?payment|received\s*(?:a\s*)?payment""",
        RegexOption.IGNORE_CASE,
    )

    /** Credit card statement SMS: total due, minimum due, due date and card tail. */
    fun cardStatement(text: String, today: LocalDate = LocalDate.now()): CardStatement? {
        if (!CARD_WORD.containsMatchIn(text) || !STATEMENT_WORD.containsMatchIn(text)) return null
        if (CARD_PAYMENT.containsMatchIn(text)) return null
        val b = bill(text, today) ?: return null
        val tail = TAIL.find(text)?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        return CardStatement(tail, b.amount?.let(::money), b.minDue?.let(::money), b.due)
    }

    /** "Payment of Rs 24,310 received towards your credit card XX4417" → (tail, amount). */
    fun cardPayment(text: String): Pair<String?, Double?>? {
        if (!CARD_WORD.containsMatchIn(text) || !CARD_PAYMENT.containsMatchIn(text)) return null
        val tail = TAIL.find(text)?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        val amount = MONEY_RX.find(text)?.groupValues?.get(1)?.let(::money)
        return tail to amount
    }

    /** How the money moved: UPI, NEFT, IMPS, RTGS, ATM, Card, Net Banking, Cheque. */
    fun paymentMode(text: String): String? {
        val t = text.uppercase()
        return when {
            Regex("""\bUPI\b|VPA""").containsMatchIn(t) -> "UPI"
            "NEFT" in t -> "NEFT"
            "IMPS" in t -> "IMPS"
            "RTGS" in t -> "RTGS"
            Regex("""\bATM\b|CASH WITHDRAWAL""").containsMatchIn(t) -> "ATM"
            Regex("""\bPOS\b|\bCARD\b""").containsMatchIn(t) -> "Card"
            Regex("""NET\s*BANKING|NETBANKING|\bIB\b""").containsMatchIn(t) -> "Net Banking"
            Regex("""\bCHEQUE\b|\bCHQ\b|\bCLG\b""").containsMatchIn(t) -> "Cheque"
            Regex("""\bNACH\b|\bECS\b|AUTO\s*-?DEBIT|MANDATE""").containsMatchIn(t) -> "Auto-debit"
            else -> null
        }
    }

    fun pretty(d: LocalDate): String =
        "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.year}"
}
