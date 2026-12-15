package app.sift.sms.classify

import app.sift.sms.classify.Extractors.DeliveryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RechargeDeliveryTest {
    private val today = LocalDate.of(2026, 12, 15)

    @Test fun recharge() {
        val jio = Extractors.recharge("Your current plan on Jio number 98XXXXXX12 will expire on 20-Dec-26. Recharge now with Rs 349 plan to enjoy uninterrupted services.", "JIOINF", today)!!
        assertEquals("Jio", jio.operator); assertEquals(LocalDate.of(2026, 12, 20), jio.expiry); assertEquals("349", jio.amount)

        val airtel = Extractors.recharge("Your Airtel pack is expiring tomorrow. Recharge now to continue enjoying unlimited calls and data. Click i.airtel.in/recharge", "AIRTEL", today)!!
        assertEquals("Airtel", airtel.operator); assertEquals(today.plusDays(1), airtel.expiry)

        val vi = Extractors.recharge("Only 3 days left on your Vi pack! Recharge with Rs.299 for 28 days validity.", "VIINFO", today)!!
        assertEquals("Vi", vi.operator); assertEquals(today.plusDays(3), vi.expiry)

        val gone = Extractors.recharge("Your Jio plan has expired. Recharge now to resume services.", "JIOINF", today)!!
        assertTrue(gone.expired); assertNull(gone.expiry)

        assertNull(Extractors.recharge("JioTune on your Jio number 9495197310 will expire tomorrow. Click http://tiny.jio.com/djiosaavndl to renew your JioTune and to continue enjoying the service.", "JIOSVC", today))
        assertNull(Extractors.recharge("JioTune will stop playing for your Jio Number 9495197310 on Wed Nov 18th 2026 as renewal is pending.", "JIOSVC", today))
        assertNull(Extractors.recharge("Get 2GB extra data on Rs 449 plan. Recharge today!", "JIOINF", today))
        assertNull(Extractors.recharge("Your OTP for login is 123456", "JIOINF", today))
    }

    @Test fun data() {
        assertEquals(90, Extractors.dataUsed("90% of your daily high speed data quota has been used. Data speed will reduce after 100%."))
        assertEquals(50, Extractors.dataUsed("You have consumed 50% of your daily data."))
        assertEquals(100, Extractors.dataUsed("Your daily high speed data quota is exhausted. Internet speed reduced to 64 Kbps."))
        assertNull(Extractors.dataUsed("Rs 299 plan: 2GB/day data, unlimited calls"))
    }

    @Test fun deliveries() {
        val a = Extractors.delivery("Shipped: Your Amazon package with boAt Airdopes 141 will be delivered by Thu, 18 Dec. Track at amzn.in/d/abc", "AMAZON", today)!!
        assertEquals("Amazon", a.merchant); assertEquals(DeliveryStatus.SHIPPED, a.status); assertEquals(LocalDate.of(2026, 12, 18), a.eta)
        assertEquals("boAt Airdopes 141", a.item)

        val f = Extractors.delivery("Out for Delivery: Your Flipkart order for Redmi 13C 5G will be delivered today by our Wishmaster.", "FLPKRT", today)!!
        assertEquals("Flipkart", f.merchant); assertEquals(DeliveryStatus.OUT_FOR_DELIVERY, f.status); assertEquals(today, f.eta)
        assertEquals("Redmi 13C 5G", f.item)

        val d = Extractors.delivery("Delivered: Your package with Prestige Kettle has been delivered. Rate your experience.", "AMAZON", today)!!
        assertEquals(DeliveryStatus.DELIVERED, d.status); assertNull(d.eta)

        val c = Extractors.delivery("Your Myntra order 1234567890 has been cancelled. Refund will be processed in 5-7 days.", "MYNTRA", today)!!
        assertEquals(DeliveryStatus.CANCELLED, c.status)

        val o = Extractors.delivery("Thank you for your order! Order ID OD43219876 placed. Expected delivery by 20 Dec.", "FLPKRT", today)!!
        assertEquals(DeliveryStatus.ORDERED, o.status); assertEquals(LocalDate.of(2026, 12, 20), o.eta); assertEquals("OD43219876", o.orderId)

        val ajio = Extractors.delivery("Hey Vishnu, your AJIO order FN1157807724 has been delivered by our partner. Rate us at ajio.com/r/x", "AJIOIN", today)!!
        assertEquals("AJIO", ajio.merchant); assertEquals(DeliveryStatus.DELIVERED, ajio.status); assertEquals("FN1157807724", ajio.orderId)

        assertNull(Extractors.delivery("Your HDFC Bank account is debited by Rs 500", "HDFCBK", today))
    }
}

class MandateTest {
    private val today = java.time.LocalDate.of(2026, 12, 15)

    @org.junit.Test fun mandates() {
        val hdfc = Extractors.mandate("E-Mandate!\nRs.179.00 will be deducted on 17/12/26, 00:00:00\nFor Spotify India mandate\nUMN 4d0e14b7aef2491a85d5ad22b1123024@apl\nMaintain Balance\n-HDFC Bank", today)!!
        org.junit.Assert.assertEquals(179.0, hdfc.amount, 0.001); org.junit.Assert.assertEquals(java.time.LocalDate.of(2026, 12, 17), hdfc.date)
        org.junit.Assert.assertEquals("Spotify India", hdfc.merchant); org.junit.Assert.assertEquals(false, hdfc.viaUpi)

        val axis = Extractors.mandate("For the upcoming mandate set for 17-12-26, your account will be debited with INR 179.00 towards Spotify India for the MERCHANTMANDATE, null. If mandate is paused the execution for the same will not happen - Axis Bank", today)!!
        org.junit.Assert.assertEquals(179.0, axis.amount, 0.001); org.junit.Assert.assertEquals(java.time.LocalDate.of(2026, 12, 17), axis.date)
        org.junit.Assert.assertEquals("Spotify India", axis.merchant); org.junit.Assert.assertEquals(true, axis.viaUpi)

        org.junit.Assert.assertNull(Extractors.mandate("Spent Rs.2720.31 From HDFC Bank Card x1303 At Alibaba.com On 2026-12-11", today))
        org.junit.Assert.assertNull(Extractors.mandate("Rs.179.00 debited for Spotify India mandate UMN abc@apl on 17-12-26", today))
    }
}

class ForexAndBalanceTest {
    @org.junit.Test
    fun usdSpendIgnoresAvailableLimit() {
        val t = Extractors.transaction(
            "Congratulations, Zero Forex Markup availed! USD 25.00 spent on your IDFC FIRST Bank Credit Card ending XX2740 at GOOGLE*PLAY on 15 DEC 2026 at 08:10 PM. Avbl Limit: INR 341771.03.",
        )!!
        org.junit.Assert.assertEquals("USD", t.currency)
        org.junit.Assert.assertEquals(25.0, t.amount, 0.001)
        org.junit.Assert.assertEquals(341771.03, t.balance!!, 0.001)
    }

    @org.junit.Test
    fun balanceFirstMessageUsesDebitAmount() {
        val t = Extractors.transaction("Avl Bal INR 10,000.00 in A/c XX1234. INR 250.00 debited for UPI txn to ZOMATO")!!
        org.junit.Assert.assertEquals("INR", t.currency)
        org.junit.Assert.assertEquals(250.0, t.amount, 0.001)
    }
}
