package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneNumbersTest {
    private fun dials(body: String) = PhoneNumbers.find(body).map { it.dial }

    @Test fun bankHelpNumbers() {
        assertEquals(listOf("18002662", "9215676766"), dials(
            "INR 809.10 spent using ICICI Bank Card XX9008 on 13-Dec-26 on AMAZON INDIA CY. Avl Limit: INR 6,36,586.00. If not you, call 1800 2662/SMS BLOCK 9008 to 9215676766."))
        assertEquals(listOf("18001080", "9215676766"), dials(
            "ICICI Bank Credit Card XX5006 debited for INR 1,999.00 on 13-Dec-26 for UPI-256881703476-Google. To dispute call 18001080/SMS BLOCK 5006 to 9215676766"))
        assertEquals(listOf("18605001666"), dials("123456 is your OTP. Do not share. Customer care: 1860 500 1666"))
        assertEquals(listOf("04842345678", "9876543210"), dials("For help contact us on 0484-2345678 or WhatsApp 98765 43210"))
    }

    @Test fun neverAccountsAmountsOrIds() {
        assertEquals(emptyList<String>(), dials("Your A/c 9876543210 credited with Rs 5000. Ref 9123456789."))
        assertEquals(emptyList<String>(), dials("Pay Rs 1800 before 20-12-2026"))
        assertEquals(emptyList<String>(), dials("UPI-256881703476 txn of Rs 18001.50 done"))
        assertEquals(emptyList<String>(), dials("Dear Customer, +918921135090 is now available to take calls."))
    }
}
