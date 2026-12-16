package app.sift.sms.classify

/**
 * Offline, rule-based SMS classifier tuned for Indian SMS traffic.
 *
 * Pure Kotlin (no Android imports) so it is unit-testable on the JVM.
 *
 * Signals used, strongest first:
 *  1. TRAI sender header suffix (2025 rules): "-P" promotional, "-S" service,
 *     "-T" transactional, "-G" government. e.g. "JD-HDFCBK-S".
 *  2. Sender shape: 10+ digit phone number = person; alphanumeric header or
 *     short code = business.
 *  3. Message body keywords (OTP, debit/credit, bills, travel, offers).
 */
object MessageClassifier {

    // ---------------------------------------------------------------- sender

    enum class SenderType { PERSONAL, BUSINESS }

    enum class TraiSuffix { PROMOTIONAL, SERVICE, TRANSACTIONAL, GOVERNMENT, NONE }

    data class SenderInfo(
        val raw: String,
        val type: SenderType,
        /** Business header without operator prefix/suffix, e.g. "HDFCBK". */
        val header: String?,
        val suffix: TraiSuffix,
        /** RCS Business sender (address ends in @bot.rcs.google.com): name and brand colour decoded from the address. */
        val rcsName: String? = null,
        val rcsColor: String? = null,
        val isRcs: Boolean = false,
    )

    private val RCS_DOMAIN = Regex("""@(?:bot\.rcs\.google\.com|rbm\.goog)$""", RegexOption.IGNORE_CASE)

    /**
     * RCS Business addresses carry their own details: the part before "@bot.rcs.google.com" is Base32 of
     * "<agent id>_;_<display name>_;_<#colour>". Decoded offline; returns (name, colour) or nulls.
     */
    fun decodeRcs(address: String): Pair<String?, String?> {
        val local = address.substringBefore('@').uppercase().filter { it in 'A'..'Z' || it in '2'..'7' }
        if (local.length < 16) return null to null
        val bytes = java.io.ByteArrayOutputStream()
        var buffer = 0; var bits = 0
        for (ch in local) {
            val v = if (ch in 'A'..'Z') ch - 'A' else ch - '2' + 26
            buffer = (buffer shl 5) or v; bits += 5
            if (bits >= 8) { bits -= 8; bytes.write((buffer shr bits) and 0xFF) }
        }
        val text = runCatching { bytes.toByteArray().toString(Charsets.UTF_8) }.getOrNull() ?: return null to null
        val parts = text.split("_;_")
        if (parts.size < 2) return null to null
        val name = parts[1].trim().takeIf { n -> n.isNotEmpty() && n.length <= 40 && n.all { !it.isISOControl() } }
        val color = parts.getOrNull(2)?.trim()?.takeIf { Regex("""^#[0-9A-Fa-f]{6}$""").matches(it) }
        return name to color
    }

    private val PHONE = Regex("""^\+?\d{10,15}$""")
    private val SHORT_CODE = Regex("""^\d{3,9}$""")
    private val TRAI_HEADER = Regex("""^([A-Z]{2})-([A-Z0-9]{3,9})(?:-([PSTG]))?$""", RegexOption.IGNORE_CASE)

    fun parseSender(address: String): SenderInfo {
        val a = address.replace(" ", "").replace("(", "").replace(")", "").trim()
        if (RCS_DOMAIN.containsMatchIn(a)) {
            val (name, color) = decodeRcs(a)
            return SenderInfo(address, SenderType.BUSINESS, name ?: "Business chat (RCS)", TraiSuffix.NONE, name, color, isRcs = true)
        }
        if (PHONE.matches(a.replace("-", ""))) return SenderInfo(address, SenderType.PERSONAL, null, TraiSuffix.NONE)
        if (SHORT_CODE.matches(a)) return SenderInfo(address, SenderType.BUSINESS, a, TraiSuffix.NONE)
        TRAI_HEADER.matchEntire(a)?.let { m ->
            val suffix = when (m.groupValues[3].uppercase()) {
                "P" -> TraiSuffix.PROMOTIONAL
                "S" -> TraiSuffix.SERVICE
                "T" -> TraiSuffix.TRANSACTIONAL
                "G" -> TraiSuffix.GOVERNMENT
                else -> TraiSuffix.NONE
            }
            return SenderInfo(address, SenderType.BUSINESS, m.groupValues[2].uppercase(), suffix)
        }
        if (a.any { it.isLetter() }) return SenderInfo(address, SenderType.BUSINESS, a.uppercase(), TraiSuffix.NONE)
        return SenderInfo(address, SenderType.PERSONAL, null, TraiSuffix.NONE)
    }

    // ---------------------------------------------------------------- body

    enum class Category { PERSONAL, OTP, TRANSACTION, BILL, TRAVEL, PROMOTION, OTHER }

    /** Top-level inbox tabs, like SMS Organizer. */
    enum class Tab { PERSONAL, TRANSACTIONS, PROMOTIONS }

    /** PENDING = refund/credit initiated or in process, not yet in the account. */
    /** PENDING = refund in process; SCHEDULED = autopay / e-mandate that will be debited later. */
    enum class Direction { DEBIT, CREDIT, PENDING, SCHEDULED }

    /** "refund initiated", "will be credited within 7 days", "is being processed" … */
    val PENDING_MONEY = Regex(
        """\b(?:initiated|in\s*process|being\s*processed|under\s*process|will\s*be\s*(?:credited|refunded|reversed|processed|transferred)|""" +
            """to\s*be\s*(?:credited|refunded)|expected\s*(?:to\s*be\s*credited|in)|should\s*reflect|within\s*\d+\s*(?:working|business)?\s*days)\b""",
        RegexOption.IGNORE_CASE,
    )

    data class Money(val amount: String, val direction: Direction?, val currency: String = "INR")

    data class Result(
        val category: Category,
        val otp: String? = null,
        val money: Money? = null,
    )

    private val OTP_KEYWORD = Regex(
        """\b(otp|one[\s-]?time[\s-]?pass(?:word|code)?|verification code|verify code|security code|""" +
            """login code|auth(?:entication)? code|passcode|confirmation code|code|pin)\b|ओटीपी""",
        RegexOption.IGNORE_CASE,
    )
    private val OTP_CANDIDATE = Regex("""(?<![\d.,/:₹])(?:[A-Z]{1,3}-)?(\d{4,8})(?![\d,]|\.\d)""")
    private val NOT_OTP_PREFIX = Regex("""(rs\.?|inr|₹|x{1,}|\*{1,}|ending|a/c|ac|acct|card|no\.?|year|bal(?:ance)?|\+91|ref|txn|id|upi)[\s:.#-]*$""", RegexOption.IGNORE_CASE)
    private val NEGATED_KEYWORD = Regex("""(never|not|don'?t|nobody|no one)\b[^.]{0,20}(share|disclose|give)[^.]{0,15}$""", RegexOption.IGNORE_CASE)

    private val AMOUNT = Regex("""(?:rs\.?|inr|₹)\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val DEBIT = Regex("""\b(debited|debit(?!\s*card)|spent|withdrawn|paid|sent|deducted|purchase|dr\.?)\b""", RegexOption.IGNORE_CASE)
    private val CREDIT = Regex("""\b(credited|credit(?!\s*card|\s*limit|\s*score|\s*points?)|received|deposited|refund(?:ed)?|cr\.?)\b""", RegexOption.IGNORE_CASE)
    private val TXN_CONTEXT = Regex("""\b(a/c|acct|account|card|upi|txn|transaction|neft|imps|rtgs|wallet|avl\.? bal|balance)\b""", RegexOption.IGNORE_CASE)
    private val BILL = Regex("""\b(due (?:date|on|by)|bill (?:of|for|amount|is|generated)|emi|payment due|min(?:imum)? (?:amt|amount) due|total (?:amt|amount) due|outstanding|recharge (?:due|expir)|expir(?:es|ing|y)|renew(?:al)?|statement)\b""", RegexOption.IGNORE_CASE)
    private val TRAVEL = Regex("""\b(pnr|flight|boarding|train no|trn|coach|berth|seat no|check-?in|departure|arrival|irctc|bus ticket|cab|ride)\b""", RegexOption.IGNORE_CASE)
    private val PROMO = Regex("""(\b(offer|sale|discount|cashback|coupon|deal|hurry|limited time|shop now|buy now|win|free|exclusive|flat \d+|upto|up to|click|subscribe|unsubscribe|lowest price|pre-?approved|loan of|apply now|t&c|introducing|step into|upgrade|explore|plans? starting|don'?t miss|book now|call now|download (?:the|our) app|get the app|install now|grab|avail now|special price|best price|limited period|enjoy up ?to|starting (?:at|@|from)|own the|safeguard|prioriti[sz]e your)\b|\d+\s?% off)""", RegexOption.IGNORE_CASE)

    fun classify(sender: SenderInfo, body: String): Result {
        if (sender.type == SenderType.PERSONAL) {
            // People rarely send OTPs, but some services do send from 10-digit numbers.
            extractOtp(body)?.let { return Result(Category.OTP, otp = it) }
            return Result(Category.PERSONAL)
        }
        if (sender.suffix != TraiSuffix.PROMOTIONAL) {
            extractOtp(body)?.let { return Result(Category.OTP, otp = it) }
        }
        val money = extractMoney(body)
        if (sender.suffix == TraiSuffix.PROMOTIONAL) return Result(Category.PROMOTION, money = money)

        // Not money movements, even though they mention amounts and "received" / "Cr." / "balance":
        if (FinanceRules.isStatementNotice(body)) return Result(Category.BILL, money = money?.copy(direction = null))
        if (FinanceRules.isTelecomRecharge(body)) return Result(Category.BILL, money = money?.copy(direction = null))
        if (FinanceRules.isNonBankReceipt(sender.header, body)) return Result(Category.OTHER, money = money?.copy(direction = null))

        if (money?.direction != null && TXN_CONTEXT.containsMatchIn(body)) {
            return Result(Category.TRANSACTION, money = money)
        }
        if (BILL.containsMatchIn(body)) return Result(Category.BILL, money = money)
        if (TRAVEL.containsMatchIn(body)) return Result(Category.TRAVEL)
        if (PROMO.containsMatchIn(body)) return Result(Category.PROMOTION, money = money)
        if (money != null) return Result(Category.TRANSACTION, money = money)
        return Result(Category.OTHER)
    }

    /** Old-style TRAI promotional header: operator prefix + 6 digits ("AD-650022"). Bare short codes don't count. */
    private val NUMERIC_PROMO_HEADER = Regex("""^[A-Z]{2}-\d{6}$""", RegexOption.IGNORE_CASE)
    private val KEEP_OUT_OF_PROMOTIONS = setOf(Category.OTP, Category.TRANSACTION, Category.BILL)

    /**
     * Tab for a chat. [recent] = categories of the sender's latest messages (newest first), when known;
     * senders without a TRAI suffix are decided by the majority of the last 5, not just the newest message.
     */
    fun tabFor(sender: SenderInfo, latestBody: String?, recent: List<Category> = emptyList()): Tab {
        if (sender.type == SenderType.PERSONAL) return Tab.PERSONAL
        return when (sender.suffix) {
            TraiSuffix.PROMOTIONAL -> Tab.PROMOTIONS
            TraiSuffix.SERVICE, TraiSuffix.TRANSACTIONAL, TraiSuffix.GOVERNMENT -> Tab.TRANSACTIONS
            TraiSuffix.NONE -> {
                val latest = latestBody?.let { classify(sender, it).category } ?: Category.OTHER
                val last5 = (if (recent.isNotEmpty()) recent else listOf(latest)).take(5)
                when {
                    // RCS Business is almost all marketing in India: Promotions unless it's an OTP, alert or bill.
                    sender.isRcs -> if (latest in KEEP_OUT_OF_PROMOTIONS) Tab.TRANSACTIONS else Tab.PROMOTIONS
                    NUMERIC_PROMO_HEADER.matches(sender.raw.replace(" ", "")) && latest !in KEEP_OUT_OF_PROMOTIONS -> Tab.PROMOTIONS
                    latest in KEEP_OUT_OF_PROMOTIONS -> Tab.TRANSACTIONS
                    last5.count { it == Category.PROMOTION } * 2 > last5.size -> Tab.PROMOTIONS
                    last5.size == 1 && latest == Category.PROMOTION -> Tab.PROMOTIONS
                    else -> Tab.TRANSACTIONS
                }
            }
        }
    }

    fun extractOtp(body: String): String? {
        val keywords = OTP_KEYWORD.findAll(body).filter { kw ->
            val before = body.substring(maxOf(0, kw.range.first - 40), kw.range.first)
            !NEGATED_KEYWORD.containsMatchIn(before)
        }.toList()
        if (keywords.isEmpty()) return null

        var best: String? = null
        var bestDistance = Int.MAX_VALUE
        for (c in OTP_CANDIDATE.findAll(body)) {
            val digits = c.groupValues[1]
            val start = c.range.first
            val prefix = body.substring(maxOf(0, start - 12), start)
            if (NOT_OTP_PREFIX.containsMatchIn(prefix)) continue
            val distance = keywords.minOf { kw ->
                when {
                    start > kw.range.last -> start - kw.range.last
                    c.range.last < kw.range.first -> kw.range.first - c.range.last
                    else -> 0
                }
            }
            if (distance <= 60 && distance < bestDistance) {
                best = digits
                bestDistance = distance
            }
        }
        return best
    }

    fun extractMoney(body: String): Money? {
        val t = Extractors.transaction(body)
        val m = AMOUNT.find(body)
        val currency = t?.currency ?: "INR"
        // Prefer the parsed transaction amount: it skips "Avl Bal"/"Avbl Limit" figures and reads USD/EUR spends.
        val amount = t?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else "%.2f".format(it) }
            ?: m?.groupValues?.get(1)?.trimEnd(',', '.') ?: return null
        if (amount.none { it.isDigit() }) return null
        val debitAt = DEBIT.find(body)?.range?.first ?: Int.MAX_VALUE
        val creditAt = CREDIT.find(FinanceRules.maskNegated(body))?.range?.first ?: Int.MAX_VALUE
        val dir = when {
            Extractors.mandate(body) != null -> Direction.SCHEDULED
            FinanceRules.isOutgoingTransfer(body) -> Direction.DEBIT
            creditAt != Int.MAX_VALUE && debitAt == Int.MAX_VALUE && PENDING_MONEY.containsMatchIn(body) -> Direction.PENDING
            RX_MESSAGECLASSIFIER_0.containsMatchIn(body) && PENDING_MONEY.containsMatchIn(body) -> Direction.PENDING
            debitAt == Int.MAX_VALUE && creditAt == Int.MAX_VALUE -> null
            debitAt <= creditAt -> Direction.DEBIT
            else -> Direction.CREDIT
        }
        return Money(amount, dir, currency)
    }
}

// Compiled once (were rebuilt on every call).
private val RX_MESSAGECLASSIFIER_0 = Regex("""\brefund""", RegexOption.IGNORE_CASE)
