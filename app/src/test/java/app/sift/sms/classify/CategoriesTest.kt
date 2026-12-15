package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoriesTest {
    private fun c(merchant: String?, body: String = "", mode: String? = "UPI", debit: Boolean = true) = Categories.of(merchant, body, mode, debit)

    @Test fun merchants() {
        assertEquals(Categories.FOOD, c("SWIGGY"))
        assertEquals(Categories.FOOD, c("Zomato Ltd"))
        assertEquals(Categories.GROCERY, c("Swiggy Instamart"))
        assertEquals(Categories.GROCERY, c("BLINKIT"))
        assertEquals(Categories.FUEL, c("INDIAN OIL CORPORATION"))
        assertEquals(Categories.FUEL, c("SREE KRISHNA FUELS"))
        assertEquals(Categories.SHOPPING, c("AMAZON PAY INDIA"))
        assertEquals(Categories.BILLS, c("AIRTEL PAYMENTS"))
        assertEquals(Categories.BILLS, c("KSEB LTD"))
        assertEquals(Categories.TRAVEL, c("IRCTC UTS"))
        assertEquals(Categories.TRAVEL, c("UBER INDIA"))
        assertEquals(Categories.SUBS, c("NETFLIX"))
        assertEquals(Categories.ENTERTAINMENT, c("PVR INOX"))
        assertEquals(Categories.HEALTH, c("APOLLO PHARMACY"))
        assertEquals(Categories.INVEST, c("ZERODHA BROKING"))
    }

    @Test fun fromBodyAndMode() {
        assertEquals(Categories.CASH, c(null, "Rs.2000 withdrawn at ATM S1AB123", mode = "ATM"))
        assertEquals(Categories.TRANSFER, c("ANU MATHEW", mode = "UPI"))
        assertEquals(Categories.SHOPPING, c("NNR RETAIL PRIVATE LIMITE", mode = "UPI"))
        assertEquals(Categories.SHOPPING, c("SREE TRADERS AND STORE", mode = "UPI"))
        assertEquals(Categories.EMI, c(null, "EMI of Rs 12450 debited for loan a/c XX8812", mode = "Auto-debit"))
        assertEquals(Categories.CARD, c(null, "Payment of Rs 24,310 towards your Credit Card XX4417 received", mode = null))
        assertEquals(Categories.INCOME, c("ACME PVT LTD", debit = false))
        assertEquals(Categories.SUBS, c(null, "Rs.179.00 debited for Spotify India mandate UMN abc@apl", mode = "UPI"))
        assertEquals(Categories.OTHER, c(null, "Rs 500 debited from a/c XX1234", mode = null))
    }
}
