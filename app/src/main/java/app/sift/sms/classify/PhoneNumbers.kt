package app.sift.sms.classify

/**
 * Phone numbers in a message that can be tapped to call ("call 1800 2662", "Customer care: 1860 500 1666").
 * Toll-free 1800/1860 numbers always; mobile and landline numbers only right after words like call / contact /
 * helpline, so account numbers, amounts, OTPs and transaction IDs are never turned into links.
 * The dialer only opens with the number filled in; nothing is called without the user pressing Call.
 */
object PhoneNumbers {
    data class Found(val range: IntRange, val dial: String)

    private val TOLL_FREE = Regex("""(?<![\w/+-])(?:1800|1860)(?:[ -]?\d){4,7}(?![\w-])""")
    private val OTHER = Regex("""(?<![\w/-])(?:(?:\+91[ -]?|0)?[6-9]\d{4}[ -]?\d{5}|0\d{2,4}[ -]\d{6,8})(?![\w-])""")
    private val CUE = Regex(
        """(?:call|calling|contact|helpline|help\s*line|dial|phone|ph|tel|mob(?:ile)?|whats\s*app|customer\s*care|care|reach\s*us|missed\s*call|sms\b[^.]{0,30}\bto)\W{0,12}(?:\b(?:us|on|at|no\.?|number|toll[ -]?free)\b\W{0,6}){0,3}$""",
        RegexOption.IGNORE_CASE,
    )

    fun find(body: String): List<Found> {
        val out = mutableListOf<Found>()
        TOLL_FREE.findAll(body).forEach { out += Found(it.range, it.value.filter(Char::isDigit)) }
        OTHER.findAll(body).forEach { m ->
            if (out.any { it.range.first <= m.range.last && m.range.first <= it.range.last }) return@forEach
            val before = body.substring(maxOf(0, m.range.first - 45), m.range.first)
            if (CUE.containsMatchIn(before)) out += Found(m.range, m.value.filter { it.isDigit() || it == '+' })
        }
        return out.sortedBy { it.range.first }
    }
}
