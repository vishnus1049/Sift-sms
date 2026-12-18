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

    /** Dates in the text, in the order they appear. */
    fun datesIn(text: String, today: LocalDate): List<LocalDate> = allDates(text, today).sortedBy { it.start }.map { it.date }

    /** First date that starts right after [regex] matched (within a few characters), e.g. "rescheduled to 18/12/2026". */
    fun dateRightAfter(regex: Regex, text: String, today: LocalDate): LocalDate? = dateAfter(regex, text, today)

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
            val pnr = RX_EXTRACTORS_0.find(text)?.groupValues?.get(1)
            val seat = RX_EXTRACTORS_1.find(text)?.groupValues?.get(1)?.trim()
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
        /** ISO code; "INR" for rupee amounts. Foreign-card spends keep their own currency (no internet → no conversion). */
        val currency: String = "INR",
        /** "Payment received on your credit card": a card bill payment, not income. */
        val cardPay: Boolean = false,
    ) {
        val isInr: Boolean get() = currency == "INR"
    }

    /** Foreign-currency amount: "USD 25.00", "EUR 9.99", "$12". */
    private val FX_RX = Regex(
        """(?<![A-Za-z])(USD|EUR|GBP|AED|SGD|AUD|CAD|JPY|CHF|SAR|QAR|OMR|KWD|BHD|MYR|THB|HKD|NZD|CNY|LKR|NPR|\$|€|£)\s*([\d,]+(?:\.\d{1,2})?)""",
    )

    /** Text spans that hold a balance or available limit — amounts there are never the transaction amount. */
    private fun balanceZones(text: String): List<IntRange> = BAL_KEY.findAll(text).mapNotNull { k ->
        // From the keyword to the end of the first amount that follows it (within 70 chars).
        val from = k.range.last + 1
        val after = text.substring(from, minOf(text.length, from + 70))
        val m = listOfNotNull(MONEY_RX.find(after), FX_RX.find(after)).minByOrNull { it.range.first } ?: return@mapNotNull null
        k.range.first..(from + m.range.last)
    }.toList()

    /** Human label for an amount: "₹2,340.50" or "USD 25". */
    fun formatAmount(amount: Double, currency: String): String {
        if (currency == "INR") {
            val f = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en", "IN"))
            f.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
            return f.format(amount)
        }
        val code = when (currency) { "$" -> "USD"; "€" -> "EUR"; "£" -> "GBP"; else -> currency }
        val n = if (amount % 1.0 == 0.0) "%,.0f".format(amount) else "%,.2f".format(amount)
        return "$code $n"
    }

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
        BANKS[header.uppercase()] ?: BANKS[header] ?: FinanceRules.knownName(header)
            // Already a readable name (RCS display name, renamed sender): keep it.
            ?: header.takeIf { h -> h.any { it == ' ' } || h.any(Char::isLowerCase) }
            ?: header.lowercase().replaceFirstChar { it.uppercase() }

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
        val zones = balanceZones(text)
        fun inBalance(i: Int) = zones.any { i in it }
        // The transaction amount is never the one after "Avl Bal" / "Avbl Limit".
        val amountMatch = MONEY_RX.findAll(text).firstOrNull { !inBalance(it.range.first) }
        val fxMatch = FX_RX.findAll(text).firstOrNull { !inBalance(it.range.first) }
        val verbMatch = VERB_AMOUNT.findAll(text).firstOrNull { !inBalance(it.range.first) }
        if (amountMatch == null && fxMatch == null && verbMatch == null) return null
        val outgoing = FinanceRules.isOutgoingTransfer(text)
        val debitAt = DEBIT_RX.find(text)?.range?.first
        // "If not received, SMS …" is not a credit.
        val creditAt = CREDIT_RX.find(FinanceRules.maskNegated(text))?.range?.first
        if (debitAt == null && creditAt == null && !outgoing) return null
        val debit = when {
            outgoing -> true // "credited to Beneficiary A/c …": money you sent
            creditAt == null -> true
            debitAt == null -> false
            else -> debitAt <= creditAt
        }
        val useFx = fxMatch != null && (amountMatch == null || fxMatch.range.first < amountMatch.range.first)
        val currency = if (useFx) fxMatch!!.groupValues[1].let { when (it) { "$" -> "USD"; "€" -> "EUR"; "£" -> "GBP"; else -> it } } else "INR"
        val amount = if (useFx) money(fxMatch!!.groupValues[2])?.takeIf { it > 0 } ?: return null
        else verbMatch?.groupValues?.get(1)?.let(::money)?.takeIf { it > 0 }
            ?: amountMatch?.groupValues?.get(1)?.let(::money) ?: return null
        val tailMatch = TAIL.find(text)
        // In an outgoing transfer the A/c number is usually the beneficiary's, never treat it as yours.
        val tail = if (outgoing) FinanceRules.ownTailInTransfer(text)
        else tailMatch?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        val isCard = !outgoing && (tailMatch?.value?.contains("card", ignoreCase = true) == true ||
            RX_EXTRACTORS_2.containsMatchIn(text))
        var balance: Double? = null
        var isLimit = false
        for (k in BAL_KEY.findAll(text)) {
            val after = text.substring(k.range.last + 1, minOf(text.length, k.range.last + 70))
            val m = MONEY_RX.find(after) ?: continue
            balance = money(m.groupValues[1])
            isLimit = k.value.contains("l", ignoreCase = true) && RX_EXTRACTORS_3.containsMatchIn(k.value)
            break
        }
        val merchant = (if (outgoing) FinanceRules.beneficiaryLabel(text) else null) ?: MERCHANT_RX.asSequence().mapNotNull { rx ->
            rx.find(text)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')
        }.firstOrNull { it.length >= 2 && !MERCHANT_STOP.containsMatchIn(it) && it.any(Char::isLetter) }
        val cardPay = !debit && cardPayment(text) != null
        return TxnInfo(amount, debit, tail, isCard || cardPay, balance, isLimit, merchant, currency, cardPay)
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
            RX_EXTRACTORS_4.containsMatchIn(t) -> "UPI"
            "NEFT" in t -> "NEFT"
            "IMPS" in t -> "IMPS"
            "RTGS" in t -> "RTGS"
            RX_EXTRACTORS_5.containsMatchIn(t) -> "ATM"
            RX_EXTRACTORS_6.containsMatchIn(t) -> "Card"
            RX_EXTRACTORS_7.containsMatchIn(t) -> "Net Banking"
            RX_EXTRACTORS_8.containsMatchIn(t) -> "Cheque"
            RX_EXTRACTORS_9.containsMatchIn(t) -> "Auto-debit"
            else -> null
        }
    }

    // ------------------------------------------------------------------ prepaid recharge / data

    data class RechargeInfo(val operator: String?, val expiry: LocalDate?, val expired: Boolean, val amount: String?)

    private val OPERATORS = listOf(
        Regex("""\bjio\b""", RegexOption.IGNORE_CASE) to "Jio",
        Regex("""\bairtel\b""", RegexOption.IGNORE_CASE) to "Airtel",
        Regex("""\bvi\b|vodafone|\bidea\b""", RegexOption.IGNORE_CASE) to "Vi",
        Regex("""\bbsnl\b""", RegexOption.IGNORE_CASE) to "BSNL",
    )
    private val HEADER_OPERATORS = mapOf("JIO" to "Jio", "AIRTEL" to "Airtel", "ARTL" to "Airtel", "VI" to "Vi", "VFCARE" to "Vi", "VK" to "Vi", "BSNL" to "BSNL")

    private val PREPAID = Regex("""\b(?:recharge|plan|pack|validity|prepaid|services?)\b""", RegexOption.IGNORE_CASE)
    private val EXPIRY_WORD = Regex("""expir|valid\s*(?:till|upto|up\s*to)|validity\s*(?:ends?|is\s*ending|will\s*end)|plan\s*ends|will\s*end\s*on|last\s*day|discontinu|services?\s*will\s*(?:stop|be\s*(?:stopped|barred|suspended))""", RegexOption.IGNORE_CASE)
    private val EXPIRED = Regex("""\b(?:has|have)\s*(?:been\s*)?expired\b|\bexpired\s*(?:on|yesterday)\b""", RegexOption.IGNORE_CASE)
    private val REL_DAY = Regex("""(?:expir\w*|ends?|ending|valid(?:ity)?\s*(?:for|ends?)?|last)\s*(?:on\s*)?(today|tonight|tomorrow|in\s*(\d{1,2})\s*days?)""", RegexOption.IGNORE_CASE)
    private val DAYS_LEFT = Regex("""(\d{1,2})\s*days?\s*(?:left|remaining|to\s*go)""", RegexOption.IGNORE_CASE)
    private val PLAN_AMOUNT = Regex("""(?:recharge|plan|pack)\s*(?:of|with|@|for|:)?\s*(?:rs\.?|inr|₹)\s*(\d{2,5})|(?:rs\.?|inr|₹)\s*(\d{2,5})\s*(?:plan|pack|recharge)""", RegexOption.IGNORE_CASE)

    fun operatorOf(header: String?, text: String): String? {
        header?.uppercase()?.let { h -> HEADER_OPERATORS.entries.firstOrNull { h.startsWith(it.key) }?.let { return it.value } }
        return OPERATORS.firstOrNull { it.first.containsMatchIn(text) }?.second
    }

    /** Prepaid validity reminder: "Your Jio plan expires on 28-Dec-26", "Airtel pack expiring tomorrow", "2 days left". */
    /** Add-on services (caller tunes, music, OTT, games) — their expiry is not the mobile plan's. */
    private val ADD_ON = Regex(
        """jio\s*tunes?|caller\s*tunes?|hello\s*tunes?|\btunes?\b|jio\s*saavn|saavn|wynk|gaana|hungama|jio\s*cinema|jiohotstar|""" +
            """\bott\b|netflix|prime\s*video|sony\s*liv|zee5|games?\s*(?:pack|subscription)|subscription\s*(?:of|for)|\bvas\b|value\s*added|""" +
            """jio\s*cloud|jio\s*fiber|airfiber|broadband|dth|tata\s*play|dish\s*tv""",
        RegexOption.IGNORE_CASE,
    )

    fun recharge(text: String, header: String? = null, today: LocalDate = LocalDate.now()): RechargeInfo? {
        if (!PREPAID.containsMatchIn(text)) return null
        if (ADD_ON.containsMatchIn(text)) return null
        val operator = operatorOf(header, text)
        val expired = EXPIRED.containsMatchIn(text)
        if (!expired && !EXPIRY_WORD.containsMatchIn(text) && !DAYS_LEFT.containsMatchIn(text)) return null
        if (operator == null && !RX_EXTRACTORS_10.containsMatchIn(text)) return null
        val rel = REL_DAY.find(text)?.let { m ->
            when {
                m.groupValues[1].lowercase().startsWith("to") && m.groupValues[1].lowercase() != "tomorrow" -> today
                m.groupValues[1].equals("tomorrow", true) -> today.plusDays(1)
                m.groupValues[2].isNotEmpty() -> today.plusDays(m.groupValues[2].toLong())
                else -> null
            }
        } ?: DAYS_LEFT.find(text)?.let { today.plusDays(it.groupValues[1].toLong()) }
        val expiry = if (expired) null else dueDate(text, today) ?: rel ?: allDates(text, today).firstOrNull { !it.date.isBefore(today) }?.date
        if (!expired && expiry == null) return null
        val amount = PLAN_AMOUNT.find(text)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        return RechargeInfo(operator, expiry, expired, amount)
    }

    private val DATA_USED = Regex(
        """(\d{2,3})\s*%\s*(?:of\s*)?(?:your\s*)?(?:daily\s*|day's\s*)?(?:high[\s-]*speed\s*)?(?:4g\s*|5g\s*)?data(?:\s*(?:quota|limit|benefit|balance))?\s*(?:has\s*been\s*|is\s*|was\s*)?(?:used|consumed|utili[sz]ed|exhausted)|""" +
            """(?:used|consumed|utili[sz]ed)\s*(\d{2,3})\s*%\s*(?:of\s*)?(?:your\s*)?(?:daily\s*)?(?:high[\s-]*speed\s*)?data""",
        RegexOption.IGNORE_CASE,
    )
    private val DATA_DONE = Regex("""(?:daily\s*)?(?:high[\s-]*speed\s*)?data\s*(?:quota|limit|benefit)?\s*(?:has\s*been\s*|is\s*)?(?:exhausted|fully\s*used|over)""", RegexOption.IGNORE_CASE)

    /** Percent of data used from operator alerts ("90% of your daily data quota used"), 100 when exhausted. */
    fun dataUsed(text: String): Int? {
        DATA_USED.find(text)?.let { m -> return (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull()?.takeIf { it in 1..100 } }
        return if (DATA_DONE.containsMatchIn(text)) 100 else null
    }

    // ------------------------------------------------------------------ deliveries

    enum class DeliveryStatus(val label: String) {
        ORDERED("Order placed"), SHIPPED("Shipped"), OUT_FOR_DELIVERY("Out for delivery"), DELIVERED("Delivered"), CANCELLED("Cancelled"), RETURNED("Returned")
    }

    data class DeliveryInfo(val merchant: String?, val status: DeliveryStatus, val item: String?, val eta: LocalDate?, val orderId: String?)

    private val MERCHANTS = mapOf(
        "AMAZON" to "Amazon", "AMZN" to "Amazon", "FLPKRT" to "Flipkart", "FLIPKT" to "Flipkart", "FKRT" to "Flipkart", "MYNTRA" to "Myntra",
        "MEESHO" to "Meesho", "AJIO" to "AJIO", "NYKAA" to "Nykaa", "SWIGGY" to "Swiggy", "ZOMATO" to "Zomato", "BLINKT" to "Blinkit",
        "BBASKT" to "BigBasket", "DLHVRY" to "Delhivery", "DELHVY" to "Delhivery", "BLUDRT" to "Blue Dart", "BLUEDT" to "Blue Dart",
        "EKART" to "Ekart", "EKARTL" to "Ekart", "XPRESB" to "Xpressbees", "XPSBEE" to "Xpressbees", "SHDWFX" to "Shadowfax", "DTDC" to "DTDC",
        "INPOST" to "India Post", "IPOST" to "India Post", "ECOMEX" to "Ecom Express", "TATACQ" to "Tata CLiQ", "CROMA" to "Croma", "JIOMRT" to "JioMart",
    )
    private val MERCHANT_WORDS = Regex("""\b(amazon|flipkart|myntra|meesho|ajio|nykaa|delhivery|blue\s*dart|ekart|xpressbees|shadowfax|dtdc|india\s*post|ecom\s*express|jiomart|croma|tata\s*cliq)\b""", RegexOption.IGNORE_CASE)
    private val SHIPMENT_WORDS = Regex("""\b(?:order|package|parcel|shipment|consignment|awb|tracking|item)\b""", RegexOption.IGNORE_CASE)
    private val ST_CANCEL = Regex("""\b(?:order|item|shipment)[^.]{0,40}?\b(?:has\s*been\s*|is\s*|was\s*)?cancell?ed\b""", RegexOption.IGNORE_CASE)
    private val ST_RETURN = Regex("""\b(?:return|refund)\b[^.]{0,30}?\b(?:picked\s*up|initiated|received|processed)\b|\bhas\s*been\s*returned\b""", RegexOption.IGNORE_CASE)
    private val ST_OFD = Regex("""out\s*for\s*delivery""", RegexOption.IGNORE_CASE)
    private val ST_DELIVERED = Regex("""\b(?:has\s*been|was|got|is|successfully)\s*delivered\b|^\s*delivered\b|\bdelivered\s*(?:to|on|at|successfully)\b""", RegexOption.IGNORE_CASE)
    private val ST_SHIPPED = Regex("""\b(?:shipped|dispatched|in\s*transit|on\s*(?:its|the)\s*way|picked\s*up\s*by\s*courier|handed\s*over\s*to)\b""", RegexOption.IGNORE_CASE)
    private val ST_ORDERED = Regex("""\border\s*(?:#\s*\S+\s*)?(?:has\s*been\s*|is\s*)?(?:placed|confirmed|received)\b|\bthank(?:s|\s*you)\s*for\s*(?:your\s*)?(?:order|shopping)""", RegexOption.IGNORE_CASE)
    private val ETA_REL = Regex("""(?:arriv\w*|deliver\w*|expected|reach\w*|by)\s*(?:by\s*|on\s*)?(today|tomorrow)""", RegexOption.IGNORE_CASE)
    private val ETA_KEY = Regex("""arriv\w*|expected|deliver(?:y|ed)?\s*by|delivery\s*(?:date|on)|will\s*be\s*delivered|\bby\b|\beta\b""", RegexOption.IGNORE_CASE)
    private val ITEM = Regex("""(?:order|package|shipment|parcel)\s*(?:for|of|containing|with)\s*([^.,\n]{3,48}?)(?:\s+(?:has|is|was|will|worth|from|and|of)\b|[.,\n]|\s*$)""", RegexOption.IGNORE_CASE)
    private val ITEM_YOUR = Regex("""^(?:yay!?\s*)?your\s+([A-Za-z0-9][^.,\n]{2,44}?)\s+(?:has\s*been|is|was|will\s*be)\s+(?:shipped|dispatched|delivered|out\s*for)""", RegexOption.IGNORE_CASE)
    private val ORDER_ID = Regex("""\b(?:order|awb|tracking)\s*(?:id|no\.?|number|#)?\s*[:#-]?\s*([A-Z0-9][A-Z0-9-]{5,24})\b""", RegexOption.IGNORE_CASE)

    fun merchantOf(header: String?, text: String): String? {
        header?.uppercase()?.let { h -> MERCHANTS.entries.firstOrNull { h.startsWith(it.key) }?.let { return it.value } }
        return MERCHANT_WORDS.find(text)?.value?.let { w ->
            MERCHANTS.values.firstOrNull { it.replace(" ", "").equals(w.replace(" ", ""), true) } ?: w.replaceFirstChar { it.uppercase() }
        }
    }

    /** Order / shipment updates from shops and couriers. */
    fun delivery(text: String, header: String? = null, today: LocalDate = LocalDate.now()): DeliveryInfo? {
        val merchant = merchantOf(header, text)
        if (merchant == null && !SHIPMENT_WORDS.containsMatchIn(text)) return null
        if (!SHIPMENT_WORDS.containsMatchIn(text) && header == null) return null
        val status = when {
            ST_CANCEL.containsMatchIn(text) -> DeliveryStatus.CANCELLED
            ST_RETURN.containsMatchIn(text) -> DeliveryStatus.RETURNED
            ST_OFD.containsMatchIn(text) -> DeliveryStatus.OUT_FOR_DELIVERY
            ST_DELIVERED.containsMatchIn(text) -> DeliveryStatus.DELIVERED
            ST_SHIPPED.containsMatchIn(text) -> DeliveryStatus.SHIPPED
            ST_ORDERED.containsMatchIn(text) -> DeliveryStatus.ORDERED
            else -> return null
        }
        if (merchant == null && !RX_EXTRACTORS_11.containsMatchIn(text)) return null
        val eta = when (status) {
            DeliveryStatus.OUT_FOR_DELIVERY -> today
            DeliveryStatus.DELIVERED, DeliveryStatus.CANCELLED, DeliveryStatus.RETURNED -> null
            else -> ETA_REL.find(text)?.let { if (it.groupValues[1].equals("today", true)) today else today.plusDays(1) }
                ?: run {
                    val keys = ETA_KEY.findAll(text).map { it.range.last }.toList()
                    allDates(text, today).firstOrNull { d -> !d.date.isBefore(today) && keys.any { it <= d.start && d.start - it <= 30 } }?.date
                }
        }
        val item = (ITEM.find(text)?.groupValues?.get(1) ?: ITEM_YOUR.find(text)?.groupValues?.get(1))
            ?.trim()?.trimEnd('.', ',')?.takeIf { i -> !RX_EXTRACTORS_12.containsMatchIn(i) && i.length >= 3 }
        val orderId = ORDER_ID.find(text)?.groupValues?.get(1)?.takeIf { id -> id.any { it.isDigit() } }
        return DeliveryInfo(merchant, status, item, eta, orderId)
    }

    // ------------------------------------------------------------------ mandates / autopay

    /** [viaUpi] = the message came from the UPI app's bank (e.g. Axis for @apl), not the account that pays. */
    data class MandateInfo(val amount: Double, val date: LocalDate?, val merchant: String?, val viaUpi: Boolean, val accountTail: String?)

    private val MANDATE_WORD = Regex("""e-?\s*mandate|\bmandate\b|merchantmandate|auto\s*-?\s*pay|auto\s*-?\s*debit|standing\s*instruction|\bsi\b|\bnach\b|recurring\s*payment""", RegexOption.IGNORE_CASE)
    private val MANDATE_FUTURE = Regex("""will\s*be\s*(?:deducted|debited|charged|processed|executed|auto-?debited)|is\s*scheduled|scheduled\s*(?:for|on)|upcoming|due\s*on|pre-?debit""", RegexOption.IGNORE_CASE)
    private val MANDATE_MERCHANT = listOf(
        Regex("""\b(?:auto\s*-?\s*pay|e-?\s*mandate|standing\s*instruction)\s+(?:for|of|to)\s+([A-Za-z0-9][A-Za-z0-9 .&'-]{1,40}?)(?:\s*[.,;]|\s+(?:unique|umn|on|via|from|is)\b|\s*$)""", RegexOption.IGNORE_CASE),
        Regex("""\bfor\s+([A-Za-z0-9][A-Za-z0-9 .&'-]{1,40}?)\s+(?:mandate|e-?mandate|autopay|subscription)\b""", RegexOption.IGNORE_CASE),
        Regex("""\btowards\s+([A-Za-z0-9][A-Za-z0-9 .&'-]{1,40}?)(?:\s+for\b|\s+mandate\b|[.,]|\s*$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:to|for)\s+([A-Z][A-Za-z0-9 .&'-]{1,40}?)\s+(?:on|UMN|via)\b"""),
    )
    private val MANDATE_DATE_KEY = Regex("""\bon\b|\bfor\b|set\s*for|scheduled|due""", RegexOption.IGNORE_CASE)

    /** Pre-debit notice for an autopay / e-mandate: money that WILL be taken, not yet taken. */
    fun mandate(text: String, today: LocalDate = LocalDate.now()): MandateInfo? {
        if (!MANDATE_WORD.containsMatchIn(text) || !MANDATE_FUTURE.containsMatchIn(text)) return null
        val amount = MONEY_RX.find(text)?.let { money(it.groupValues[1]) }?.takeIf { it > 0 } ?: return null
        val keys = MANDATE_DATE_KEY.findAll(text).map { it.range.last }.toList()
        val date = allDates(text, today).let { ds ->
            ds.firstOrNull { d -> keys.any { it <= d.start && d.start - it <= 25 } } ?: ds.firstOrNull()
        }?.date
        val merchant = MANDATE_MERCHANT.asSequence().mapNotNull { it.find(text)?.groupValues?.get(1)?.trim() }
            .firstOrNull { m -> m.any(Char::isLetter) && !RX_EXTRACTORS_13.containsMatchIn(m) && !FinanceRules.isGenericMandateWord(m) }
            ?.replace(RX_EXTRACTORS_14, " ")?.let(FinanceRules::serviceName)
        // The paying bank asks you to keep money in the account; the UPI-app bank talks about the merchant mandate.
        val viaUpi = !RX_EXTRACTORS_15.containsMatchIn(text) &&
            RX_EXTRACTORS_16.containsMatchIn(text)
        val tail = TAIL.find(text)?.let { (it.groupValues[1].ifEmpty { it.groupValues[2] }).takeLast(4) }
        return MandateInfo(amount, date, merchant, viaUpi, tail)
    }

    fun pretty(d: LocalDate): String =
        "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.year}"
}

// Compiled once (were rebuilt on every call).
private val RX_EXTRACTORS_0 = Regex("""\b(?:PNR|Ticket\s*(?:No\.?|ID))\s*[:\-]?\s*([A-Z0-9]{5,15})\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_1 = Regex("""\bseat(?:s)?\s*(?:no\.?)?\s*[:\-]?\s*([A-Z0-9, ]{1,15})""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_2 = Regex("""\bcredit\s*card\b|\bdebit\s*card\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_3 = Regex("lmt|limit", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_4 = Regex("""\bUPI\b|VPA""")
private val RX_EXTRACTORS_5 = Regex("""\bATM\b|CASH WITHDRAWAL""")
private val RX_EXTRACTORS_6 = Regex("""\bPOS\b|\bCARD\b""")
private val RX_EXTRACTORS_7 = Regex("""NET\s*BANKING|NETBANKING|\bIB\b""")
private val RX_EXTRACTORS_8 = Regex("""\bCHEQUE\b|\bCHQ\b|\bCLG\b""")
private val RX_EXTRACTORS_9 = Regex("""\bNACH\b|\bECS\b|AUTO\s*-?DEBIT|MANDATE""")
private val RX_EXTRACTORS_10 = Regex("""\b(?:mobile|number|sim|prepaid)\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_11 = Regex("""\b(?:order|package|parcel|shipment)\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_12 = Regex("""^(?:order|package|shipment|item|parcel)\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_13 = Regex("""^(?:the|your|a/?c|account|rs\.?|inr)\b""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_14 = Regex("""\s+""")
private val RX_EXTRACTORS_15 = Regex("""maintain\s*(?:sufficient\s*)?bal|from\s*(?:your\s*)?(?:a/?c|account)\s*(?:no\.?\s*)?[x*]""", RegexOption.IGNORE_CASE)
private val RX_EXTRACTORS_16 = Regex("""merchantmandate|mandate\s*is\s*paused|upcoming\s*mandate|mandate\s*set""", RegexOption.IGNORE_CASE)
