package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScamAndCardTest {
    private fun risk(from: String, body: String, contact: Boolean = false) =
        ScamDetector.check(MessageClassifier.parseSender(from), body, contact)

    @Test fun scams() {
        assertTrue(risk("+919876543210", "Dear customer your SBI account will be blocked today. Update KYC immediately: http://sbi-kyc.xyz/upd") != null)
        assertTrue(risk("8123456789", "Dear consumer your electricity power will be disconnected tonight at 9.30pm. Please call 9933112233 immediately") != null)
        assertTrue(risk("7012345678", "Congratulations! You won Rs 25,00,000 in KBC lucky draw. Claim now bit.ly/kbc25") != null)
        assertTrue(risk("9000000001", "Part time job: earn Rs 3000 per day liking YouTube videos. WhatsApp wa.me/919000000001") != null)
        assertTrue(risk("+919829908647", "Traffic Notice: your Vehicle KL07CV9267 has been fined INR 2,000 for jumping a red light View: https://t.ly/next-generationxtf") != null)
        assertTrue(risk("+919047171765", "Jio Alert : SPAM\nGovt notice :efine issued against your vahicle no : KL07CV9267. RtNo: IN1288355. View.: https://tn-mparivahan-a.s.gy/AhEi") != null)
        assertTrue(risk("+916284626514", "challan Generated on your Vehicle number: KL07CV9267. challlan no: TN1208165355 pay now.: https://t.ly/Challan.i//V6gkn") != null)
        assertTrue(risk("+919000011111", "Govt notice: fine issued. View https://mparivahan-challan.in/x") != null)
        assertTrue(risk("9123456780", "Your e-challan of Rs 500 is pending. Pay now to avoid court action: parivahan-gov.xyz/pay") != null)
        assertTrue(risk("8899001122", "Dear user your SBI YONO reward points worth Rs 7,250 expire today. Redeem now bit.ly/yono-pts") != null)
        assertTrue(risk("JD-HDFCBK-S", "Install our new app from hdfc-rewards.apk to redeem points") != null)
    }

    @Test fun notScams() {
        assertNull(risk("JD-HDFCBK-S", "Your HDFC Bank account will be blocked if KYC is not updated. Visit branch."))
        assertNull(risk("+919847012345", "Reached home, call you later"))
        assertNull(risk("+919847012345", "Check this out https://youtu.be/abc"))
        assertNull(risk("+919847012345", "Parked the car KL07CV9267 near the gate, come down"))
        assertNull(risk("+919847012345", "Paid the challan at https://echallan.parivahan.gov.in/index/accused-challan, all good"))
        assertNull(risk("VM-ECHALN-G", "Challan of Rs 500 issued for vehicle KL07CV9267. Pay at echallan.parivahan.gov.in"))
        assertNull(risk("+919876543210", "Your KYC is pending, update at http://x.xyz", contact = true))
    }

    @Test fun cardStatement() {
        val today = LocalDate.of(2026, 11, 20)
        val s = Extractors.cardStatement(
            "HDFC Bank Credit Card XX4417 statement: Total Amt Due Rs.24,310.55, Min Amt Due Rs.1,220.00. Pay by 08/12/2026 to avoid charges.", today,
        )!!
        assertEquals("4417", s.tail); assertEquals(24310.55, s.totalDue!!, 0.001); assertEquals(1220.0, s.minDue!!, 0.001)
        assertEquals(LocalDate.of(2026, 12, 8), s.due)

        val p = Extractors.cardPayment("Payment of Rs 24,310.55 received towards your HDFC Bank Credit Card ending 4417. Thank you.")!!
        assertEquals("4417", p.first); assertEquals(24310.55, p.second!!, 0.001)
        assertNull(Extractors.cardStatement("Payment of Rs 24,310.55 received towards your Credit Card XX4417 statement due. Thank you", today))
    }
}
