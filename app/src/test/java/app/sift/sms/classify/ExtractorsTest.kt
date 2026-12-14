package app.sift.sms.classify

import app.sift.sms.classify.Extractors.TravelKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ExtractorsTest {
    private val today = LocalDate.of(2026, 11, 20)

    @Test fun bills() {
        val a = Extractors.bill("Your Airtel bill of Rs 599 is due on 25-Nov-2026. Pay now via Airtel Thanks app to avoid late fee.", today)!!
        assertEquals("599", a.amount); assertEquals(LocalDate.of(2026, 11, 25), a.due)

        val k = Extractors.bill("KSEB: Bill amount Rs.1,842 for consumer no 1157432009871 generated. Due date 02-12-2026.", today)!!
        assertEquals("1,842", k.amount); assertEquals(LocalDate.of(2026, 12, 2), k.due)

        val cc = Extractors.bill(
            "HDFC Bank Credit Card XX4417 statement: Total Amt Due Rs.24,310.55, Min Amt Due Rs.1,220.00. Pay by 08/12/2026 to avoid charges.", today,
        )!!
        assertEquals("24,310.55", cc.amount); assertEquals("1,220.00", cc.minDue); assertEquals(LocalDate.of(2026, 12, 8), cc.due)

        val jio = Extractors.bill("Your Jio number recharge of Rs 349 expires on 28-Nov-26. Recharge now to continue.", today)!!
        assertEquals(LocalDate.of(2026, 11, 28), jio.due)

        val emi = Extractors.bill("EMI of INR 12,450 for loan a/c XX8812 is due on 5th Dec. Maintain sufficient balance.", today)!!
        assertEquals("12,450", emi.amount); assertEquals(LocalDate.of(2026, 12, 5), emi.due)

        val noYear = Extractors.bill("Your BSNL FTTH bill Rs 799 due by Jan 10. Pay online.", today)!!
        assertEquals(LocalDate.of(2027, 1, 10), noYear.due)
    }

    @Test fun trains() {
        val t = Extractors.travel("PNR:4512983321,TRN:16302,DOJ:22-11-26,SL,TVC-ERS,Dep:06:15,VISHNU,S4 32", today)!!
        assertEquals(TravelKind.TRAIN, t.kind)
        assertEquals("4512983321", t.pnr); assertEquals("16302", t.number)
        assertEquals(LocalDate.of(2026, 11, 22), t.date); assertEquals("06:15", t.time)
        assertEquals("TVC", t.from); assertEquals("ERS", t.to); assertEquals("S4 / 32", t.seat)
    }

    @Test fun flights() {
        val f = Extractors.travel("Your IndiGo flight 6E 2134 from BLR to COK on 18 Dec 2026, departs 06:40. PNR: K7XQ2M. Web check-in is open.", today)!!
        assertEquals(TravelKind.FLIGHT, f.kind)
        assertEquals("6E 2134", f.number); assertEquals("K7XQ2M", f.pnr)
        assertEquals(LocalDate.of(2026, 12, 18), f.date); assertEquals("06:40", f.time)
        assertEquals("BLR", f.from); assertEquals("COK", f.to)
    }

    @Test fun notTravel() {
        assertNull(Extractors.travel("482913 is the OTP for txn of INR 1,250.00 at AMAZON", today))
        assertNull(Extractors.dueDate("Rs 500 credited on 12-11-2026", today))
    }
}
