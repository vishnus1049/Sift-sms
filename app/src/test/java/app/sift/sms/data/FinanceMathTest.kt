package app.sift.sms.data

import app.sift.sms.classify.Categories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

class FinanceMathTest {
    private val zone = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).toInstant(zone).toEpochMilli()
    private var id = 0L
    private fun txn(date: Long, amount: Double, debit: Boolean = true, merchant: String? = null, cat: String = Categories.SHOPPING,
                    currency: String = "INR", cardPay: Boolean = false) =
        Txn(++id, 1, date, "HDFC Bank", "1234", false, amount, debit, merchant, "UPI", cat, currency, cardPay)

    private val txns = listOf(
        txn(at(2026, 12, 1, 0), 100.0, merchant = "AMAZON PAY IN E"),
        txn(at(2026, 12, 5), 250.0, merchant = "Amazon Pay"),
        txn(at(2026, 12, 6), 500.0, merchant = "Swiggy", cat = Categories.FOOD),
        txn(at(2026, 12, 7), 9000.0, cat = Categories.CARD), // card bill: not spending
        txn(at(2026, 12, 8), 20000.0, cat = Categories.INVEST), // investment: not spending
        txn(at(2026, 12, 9), 30.0, currency = "USD"), // foreign: left out of ₹ totals
        txn(at(2026, 12, 10), 5000.0, debit = false), // income
        txn(at(2026, 12, 11), 4000.0, debit = false, cardPay = true), // card payment received: never income
        txn(at(2026, 11, 30, 23), 70.0, merchant = "Swiggy", cat = Categories.FOOD), // November
    )

    @Test fun monthTotals() {
        val dec = FinanceMath.month(txns, YearMonth.of(2026, 12), zone)
        assertEquals(850.0, dec.spent, 0.001)
        assertEquals(5000.0, dec.received, 0.001)
        assertEquals(listOf(Categories.SHOPPING to 350.0, Categories.FOOD to 500.0).sortedByDescending { it.second }, dec.byCategory)
        assertEquals(8, dec.txns.size)
        val nov = FinanceMath.month(txns, YearMonth.of(2026, 11), zone)
        assertEquals(70.0, nov.spent, 0.001)
        assertEquals(1, nov.txns.size)
    }

    @Test fun topPayeesGroupSimilarNames() {
        val dec = FinanceMath.month(txns, YearMonth.of(2026, 12), zone)
        assertEquals("Swiggy", dec.topPayees[0].name)
        assertEquals(2, dec.topPayees[1].count) // Amazon Pay + AMAZON PAY IN E
        assertEquals(350.0, dec.topPayees[1].amount, 0.001)
        assertEquals(FinanceMath.payeeKey("Amazon Pay"), FinanceMath.payeeKey("AMAZON PAY IN E"))
    }

    @Test fun monthsAndInactive() {
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10), YearMonth.of(2026, 9)),
            FinanceMath.months(LocalDate.of(2026, 12, 18)))
        val now = at(2026, 12, 18)
        fun acc(last: Long) = Account("k", "SBI", "1473", false, 10.0, false, last, last, 1)
        assertTrue(FinanceMath.isInactive(acc(now - 91 * 86_400_000L), now))
        assertFalse(FinanceMath.isInactive(acc(now - 89 * 86_400_000L), now))
    }

    @Test fun csvIsSafe() {
        val csv = FinanceMath.csv(listOf(txn(at(2026, 12, 5), 1999.5, merchant = "=HYPERLINK(\"x\")"), txn(at(2026, 12, 6), 10.0, merchant = "Shop, Kochi")), zone)
        val lines = csv.trim().lines()
        assertEquals("Date,Type,Amount,Currency,Payee,Bank,Account,Mode,Category", lines[0])
        assertTrue(lines[1].contains("\"Shop, Kochi\""))
        assertTrue(lines[2].contains("\"'=HYPERLINK(\"\"x\"\")\"")) // formula neutralised and quoted
        assertTrue(lines[2].contains("1999.50,INR"))
    }
}
