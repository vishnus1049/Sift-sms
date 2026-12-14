package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceExtractTest {
    @Test fun icici() {
        val t = Extractors.transaction("ICICI Bank Acct XX921 debited for Rs 2,340.00 on 18-Nov-26; ZOMATO credited. UPI:432112345678. Call 18002662 for dispute.")!!
        assertEquals(2340.0, t.amount, 0.001); assertTrue(t.debit)
        assertEquals("921", t.accountTail); assertEquals("ZOMATO", t.merchant)
    }

    @Test fun kotakCredit() {
        val t = Extractors.transaction("Received Rs.15,000.00 in your Kotak Bank a/c XX4421 from RAHUL K on 19-11-26. UPI Ref 632918271102.")!!
        assertEquals(false, t.debit); assertEquals("4421", t.accountTail); assertEquals("RAHUL K", t.merchant)
    }

    @Test fun hdfcCard() {
        val t = Extractors.transaction("Rs.1,499.00 spent on HDFC Bank Card x4417 at AMAZON PAY INDIA on 2026-12-01:10:22:11. Avl Lmt: Rs.1,18,501.00. Not you? Call 18002586161")!!
        assertEquals(1499.0, t.amount, 0.001); assertTrue(t.debit); assertTrue(t.isCard)
        assertEquals("4417", t.accountTail); assertEquals("AMAZON PAY INDIA", t.merchant)
        assertEquals(118501.0, t.balance!!, 0.001); assertTrue(t.balanceIsLimit)
    }

    @Test fun sbiWithBalance() {
        val t = Extractors.transaction("Dear UPI user A/C X5512 debited by 250.0 on date 12Dec26 trf to SWIGGY Refno 434512345678. If not u? call 1800111109. -SBI Avl Bal Rs 8,120.50")!!
        assertTrue(t.debit); assertEquals("5512", t.accountTail); assertEquals(250.0, t.amount, 0.001)
        assertEquals("SWIGGY", t.merchant)
        assertEquals(8120.5, t.balance!!, 0.001)
    }

    @Test fun balanceOnly() {
        val b = Extractors.balanceOnly("Avl Bal in HDFC Bank A/c XX4417 as on 19-NOV-26 is INR 52,310.77. Never share your OTP or PIN.")!!
        assertEquals("4417", b.first); assertEquals(52310.77, b.second, 0.001)
    }

    @Test fun notTxn() {
        assertNull(Extractors.transaction("Flat 60% OFF on top brands! Use code 2026 at checkout."))
        assertEquals("HDFC Bank", Extractors.prettyHeader("HDFCBK"))
    }
}
