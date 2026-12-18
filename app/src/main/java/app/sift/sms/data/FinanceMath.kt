package app.sift.sms.data

import app.sift.sms.classify.Categories
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Month views of the Finance screen, worked out from the transaction list (pure, so it's unit-tested):
 * month totals, categories, top payees, inactive accounts and the CSV export.
 */
object FinanceMath {
    /** Months you can browse: this month and the 3 before (Finance reads 130 days of SMS). */
    const val MONTHS = 4
    /** Accounts with no SMS for this long fold under "Inactive accounts". */
    const val INACTIVE_DAYS = 90L

    data class Payee(val name: String, val count: Int, val amount: Double)
    data class Month(
        val month: YearMonth,
        val spent: Double,
        val received: Double,
        val byCategory: List<Pair<String, Double>>,
        val topPayees: List<Payee>,
        val txns: List<Txn>,
    )

    fun range(m: YearMonth, zone: ZoneId): LongRange {
        val from = m.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = m.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from until to
    }

    /** Same rules as the Finance totals: ₹ only, card bill payments never income, transfers not spending. */
    fun month(all: List<Txn>, m: YearMonth, zone: ZoneId = ZoneId.systemDefault()): Month {
        val r = range(m, zone)
        val list = all.filter { it.date in r }
        val spends = list.filter { it.debit && it.isInr && Categories.countsAsSpending(it.category) }
        val received = list.filter { !it.debit && it.isInr }.sumOf { it.amount }
        val byCategory = spends.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }.map { it.key to it.value }
        return Month(m, spends.sumOf { it.amount }, received, byCategory, topPayees(spends), list)
    }

    private val NOISE = Regex("""\b(?:pvt|private|ltd|limited|llp|india|in|e|co|com|www|payments?|technologies|services)\b""")

    /** Groups "AMAZON PAY IN E" and "Amazon Pay" together; shows the name used most often. */
    fun payeeKey(name: String): String =
        name.lowercase().replace(Regex("""[^a-z0-9 ]"""), " ").replace(NOISE, " ").replace(Regex("""\s+"""), " ").trim()
            .ifEmpty { name.lowercase().trim() }

    fun topPayees(spends: List<Txn>, limit: Int = 5): List<Payee> =
        spends.filter { it.merchant != null }
            .groupBy { payeeKey(it.merchant!!) }
            .map { (_, l) ->
                val name = l.groupingBy { it.merchant!! }.eachCount().maxByOrNull { it.value }!!.key
                Payee(name, l.size, l.sumOf { it.amount })
            }
            .sortedByDescending { it.amount }.take(limit)

    fun isInactive(a: Account, now: Long = System.currentTimeMillis()): Boolean =
        maxOf(a.balanceAt, a.lastActivity) < now - INACTIVE_DAYS * 86_400_000L

    /** Spreadsheet-friendly CSV of a month's transactions (newest first). */
    fun csv(txns: List<Txn>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("Date,Type,Amount,Currency,Payee,Bank,Account,Mode,Category\n")
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        for (t in txns.sortedByDescending { it.date }) {
            val type = when { t.cardPay -> "Card payment"; t.debit -> "Spent"; else -> "Received" }
            val cells = listOf(
                java.time.Instant.ofEpochMilli(t.date).atZone(zone).format(fmt), type,
                String.format(java.util.Locale.ENGLISH, "%.2f", t.amount), t.currency, t.merchant ?: "", t.bank,
                t.tail?.let { "XX$it" } ?: "", t.mode ?: "", if (t.debit) t.category else "",
            )
            append(cells.joinToString(",") { esc(it) }).append('\n')
        }
    }

    private fun esc(s: String): String {
        // Also stops spreadsheet formulas (=, +, -, @) from running when the file is opened.
        val safe = if (s.isNotEmpty() && s[0] in "=+-@" && s.toDoubleOrNull() == null) "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun months(today: LocalDate = LocalDate.now()): List<YearMonth> =
        (0 until MONTHS).map { YearMonth.from(today).minusMonths(it.toLong()) }
}
