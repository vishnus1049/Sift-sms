package app.sift.sms.classify

import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.classify.MessageClassifier.Direction
import app.sift.sms.classify.MessageClassifier.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Real cases reported by closed testers (Dec 2026). Each one was wrong in 1.7.0. */
class TesterCasesTest {
    private fun cls(from: String, body: String) = MessageClassifier.classify(MessageClassifier.parseSender(from), body)
    private fun tab(from: String, body: String, recent: List<Category> = emptyList()) =
        MessageClassifier.tabFor(MessageClassifier.parseSender(from), body, recent)

    // ---------------------------------------------------------------- Finance: not money in

    @Test fun bsnlRechargeIsNotIncome() {
        val body = "Recharge with Rs.147 by 9100000067 on 08/12/2026@08:42:01 PM,Cr.given Rs.0 in main balance,Validity of Plan 31/12/26, CB Rs.0 Ref.9509126983"
        val r = cls("BP-CTOPUP", body)
        assertNotEquals(Category.TRANSACTION, r.category)
        assertNull(r.money?.direction)
    }

    @Test fun sbiCardStatementIsABill() {
        val dec = "E-statement of SBI Credit Card ending XX78 dated 08/12/2026 has been mailed. If not received, SMS ENRS to 5676791. Total Amt Due Rs 33832; Min Amt Due Rs 677; Payable by 28/12/2026. Click https://sbicard.com/quickpaynet to pay your bill"
        val feb = "E-statement of SBI Credit Card ending XX78 dated 08/02/2026 has been mailed. If not received, SMS ENRS to 5676791. Total Amt Due Rs 19066; Min Amt Due Rs 381; Payable by 28/02/2026. Click https://sbicard.com/quickpaynet to pay your bill"
        for (b in listOf(dec, feb)) {
            assertEquals(Category.BILL, cls("AX-MYSBIC-S", b).category)
            assertFalse("not a credit: $b", Extractors.transaction(b)?.debit == false)
        }
        val st = Extractors.cardStatement(dec, LocalDate.of(2026, 12, 10))!!
        assertEquals(33832.0, st.totalDue!!, 0.01)
        assertEquals(677.0, st.minDue!!, 0.01)
    }

    @Test fun iciciStatementIsABillNotASpend() {
        val body = "ICICI Bank Credit Card XX5006 Statement is sent to vi*************an@gmail.com. Total of Rs 32,654.54 or minimum of Rs 7,230.00 is due by 20-DEC-26."
        val r = cls("TX-ICICIT-S", body)
        assertEquals(Category.BILL, r.category)
        assertNull(r.money?.direction)
    }

    @Test fun iciciCard9008StatementSentTwice() {
        val body = "ICICI Bank Credit Card XX9008 Statement is sent to vi*************an@gmail.com. Total of Rs 5,909.71 or minimum of Rs 3,190.00 is due by 16-DEC-26."
        assertEquals(Category.BILL, cls("AD-ICICIT-S", body).category)
        val st = Extractors.cardStatement(body, LocalDate.of(2026, 12, 5))!!
        assertEquals(5909.71, st.totalDue!!, 0.01)
        // The real spend on the same card the same day still counts.
        assertEquals(Category.TRANSACTION, cls("AD-ICICIT-S",
            "Rs 9,879.00 spent on ICICI Bank Card XX9008 on 05-Dec-26 at AMAZON PAY IN F. Avl Lmt: Rs 6,36,802.69. To dispute, call 18002662/SMS BLOCK 9008 to 9215676766.").category)
    }

    @Test fun airtelPostpaidBillIsNotASpend() {
        val body = "Your Airtel bill has been generated. Details below - Good news! You have a Rs. 100 coupon waiting for you. Pay your bill on the Airtel Thanks app to redeem it. " +
            "Current Month Payable Amount: Rs. 160.18 (Inclusive of tax) Due By: 06-Sep-26 Bill Summary Available balance in account: Rs. 923.44 " +
            "This month Plan Rental: Rs. 918.32 Tax: Rs. 165.30 This Month total charges: Rs. 1083.62 Amount to be paid: Rs. 160.18 To view bill breakup & pay, click - https://i.airtel.in/Payment_OneAirtel"
        val r = cls("AD-AIRBIL-S", body)
        assertEquals(Category.BILL, r.category)
        assertNull(r.money?.direction)
    }

    @Test fun realDebitMentioningStatementStillCounts() {
        val body = "INR 2,500.00 debited from A/c XX1234 on 10-Dec-26 for UPI txn. Check your mini statement for details. -ICICI"
        assertEquals(Category.TRANSACTION, cls("VM-ICICIT-S", body).category)
    }

    @Test fun cardPaymentReceiptStillCounts() {
        val body = "Payment of Rs 409.71 has been received on your ICICI Bank Credit Card XX5006 on 16-Dec-26. Thank you."
        assertEquals(Category.TRANSACTION, cls("VM-ICICIT-S", body).category)
        assertTrue(Extractors.transaction(body)!!.cardPay)
    }

    @Test fun localBodyReceiptIsNotIncomeOrAccount() {
        for (m in listOf("Jul" to "28-07-2026", "Sep" to "23-09-2026", "Nov" to "10-11-2026")) {
            val body = "Dear Suresh kumar, Your payment of Rs 100.00 for Harithamithram ${m.first} 2026 has been received. Receipt No: TMC0300010-1794317079258 dated ${m.second} -IKM LSGD"
            assertEquals(Category.OTHER, cls("JX-IKMLSG-S", body).category)
        }
        assertFalse(FinanceRules.canBeAccount("IKMLSG", null))
    }

    @Test fun receivedInYourAccountIsStillIncome() {
        assertFalse(FinanceRules.isNonBankReceipt("COOPBK", "Payment of Rs 5,000 has been received in your account XX1234 from RAHUL."))
    }

    @Test fun outgoingNeftIsADebitToTheBeneficiary() {
        val body = "Dear Customer, Your NEFT of Rs 1,00,000.00 with UTR SBIN426268889700 DTD 25/09/2026 credited to Beneficiary AC NO. XX9649 at IDFB0080675 on 25/09/2026 at 06:03 PM.-SBI"
        val t = Extractors.transaction(body)!!
        assertTrue(t.debit)
        assertEquals(100000.0, t.amount, 0.01)
        assertNull("beneficiary A/c is not yours", t.accountTail)
        assertEquals("IDFC First ••9649", t.merchant)
        val r = cls("JK-SBIPSG-S", body)
        assertEquals(Category.TRANSACTION, r.category)
        assertEquals(Direction.DEBIT, r.money!!.direction)
    }

    @Test fun sbiDebitWithIfNotYouStillDebit() {
        val t = Extractors.transaction("Dear UPI user A/C X5512 debited by 250.0 on date 12Dec26 trf to SWIGGY Refno 434512345678. If not u? call 1800111109. -SBI")!!
        assertTrue(t.debit)
    }

    // ---------------------------------------------------------------- Accounts

    @Test fun accountKinds() {
        assertFalse(FinanceRules.canBeAccount("VAAHAN", null))
        assertFalse(FinanceRules.canBeAccount("KWAPAY", null))
        assertFalse(FinanceRules.canBeAccount("CREDIN", null))
        assertFalse(FinanceRules.canBeAccount("AIRBIL", "923"))
        assertFalse(FinanceRules.canBeAccount("IOCMKT", null))
        assertFalse(FinanceRules.canBeAccount("CSHKRO", null))
        assertFalse(FinanceRules.canBeAccount("FERNAN", null))
        assertTrue(FinanceRules.canBeAccount("QCAMZN", null))
        assertTrue(FinanceRules.canBeAccount("SBIPSG", null))
        assertTrue(FinanceRules.canBeAccount("NEWBNK", "4421"))
        assertEquals("SBI", FinanceRules.family("SBYONO"))
        assertEquals("SBI", FinanceRules.family("SBIPSG"))
        assertEquals("SBI Card", FinanceRules.family("MYSBIC"))
        assertEquals("SBI Card", FinanceRules.family("SBICGV"))
        assertEquals("Amazon Pay", FinanceRules.family("QCAMZN"))
        assertEquals(FinanceRules.Kind.WALLET, FinanceRules.kind("QCAMZN"))
    }

    @Test fun mergesSameAccount() {
        val m = FinanceRules.mergeKeys(
            listOf(
                FinanceRules.AcctRef("SBI|1473", "SBI", "1473", false),
                FinanceRules.AcctRef("SBI|-", "SBI", null, false),
                FinanceRules.AcctRef("SBI Card|1778", "SBI Card", "1778", true),
                FinanceRules.AcctRef("SBI Card|78", "SBI Card", "78", true),
                FinanceRules.AcctRef("SBI Card|-", "SBI Card", null, true),
                FinanceRules.AcctRef("South Indian Bank|5749", "South Indian Bank", "5749", false),
                FinanceRules.AcctRef("South Indian Bank|-", "South Indian Bank", null, false),
                FinanceRules.AcctRef("ICICI Bank|5006", "ICICI Bank", "5006", true),
                FinanceRules.AcctRef("ICICI Bank|9008", "ICICI Bank", "9008", true),
                FinanceRules.AcctRef("ICICI Bank|-", "ICICI Bank", null, true),
            ),
        )
        assertEquals("SBI|1473", m["SBI|-"])
        assertEquals("SBI Card|1778", m["SBI Card|78"])
        assertEquals("SBI Card|1778", m["SBI Card|-"])
        assertEquals("South Indian Bank|5749", m["South Indian Bank|-"])
        assertNull("two ICICI cards: can't tell which", m["ICICI Bank|-"])
        assertNull(m["SBI|1473"])
    }

    @Test fun ifscNames() {
        assertEquals("IDFC First", FinanceRules.ifscBank("IDFB0080675"))
        assertEquals("Axis Bank", FinanceRules.ifscBank("UTIB0001234"))
    }

    // ---------------------------------------------------------------- Subscriptions

    @Test fun googlePlayAutopayName() {
        val m = Extractors.mandate(
            "ICICI Bank CREDIT Account XX000 will be debited for Rs 1999.00 on 13-Dec-26 towards Autopay for Google Play, GOOGLE, Unique Mandate Ref 4ed07e4344b030c7148b@upi",
            LocalDate.of(2026, 12, 11),
        )!!
        assertEquals("Google Play", m.merchant)
        assertEquals(1999.0, m.amount, 0.01)
    }

    @Test fun zeeMandateIsNotMonthly() {
        val m = Extractors.mandate(
            "For the upcoming mandate set for 10-09-26, your account will be debited with INR 799.00 towards ZEE ENTERTAINMENT ENTERPRISES LIMIT for the Subscription for ZEEENTERTAINM, null. If mandate is paused the execution for the same will not happen - Axis Bank",
            LocalDate.of(2026, 9, 8),
        )!!
        assertEquals("ZEE5", m.merchant)
        assertEquals(LocalDate.of(2026, 9, 10), m.date)
        val r = FinanceRules.recurrence(listOf(m.date!!), LocalDate.of(2026, 12, 17))
        assertNull(r.periodDays)
        assertNull("no made-up next date", r.next)
        assertNull(FinanceRules.perMonth(799.0, r.periodDays))
    }

    @Test fun monthlyAndYearly() {
        val today = LocalDate.of(2026, 12, 17)
        val monthly = FinanceRules.recurrence(listOf(LocalDate.of(2026, 10, 21), LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 22)), today)
        assertEquals(30, monthly.periodDays)
        assertEquals(LocalDate.of(2026, 12, 21), monthly.next)
        val yearly = FinanceRules.recurrence(listOf(LocalDate.of(2025, 1, 13), LocalDate.of(2026, 1, 13)), today)
        assertEquals(365, yearly.periodDays)
        assertEquals(LocalDate.of(2027, 1, 13), yearly.next)
        assertEquals(1999.0 / 12, FinanceRules.perMonth(1999.0, 365)!!, 0.01)
        val stopped = FinanceRules.recurrence(listOf(LocalDate.of(2026, 8, 10), LocalDate.of(2026, 9, 10)), today)
        assertNull("missed Oct/Nov/Dec notices: no longer monthly", stopped.next)
    }

    // ---------------------------------------------------------------- Tabs

    @Test fun oldNumericPromoHeaders() {
        assertEquals(Tab.PROMOTIONS, tab("AD-650022", "New SIM? Wi-Fi? Don't look anywhere else. Just WhatsApp us."))
        assertEquals(Tab.PROMOTIONS, tab("AX-650015", "Step into the world of innovation with Shark Tank India"))
        assertEquals(Tab.PROMOTIONS, tab("AD-AIRDOT", "Prioritize your child's safety as a parent. Safeguard them with Airtel"))
    }

    @Test fun shortCodesStayInTransactions() {
        assertEquals(Tab.TRANSACTIONS, tab("51501", "Your Play Console verification code is 438312"))
        assertEquals(Tab.TRANSACTIONS, tab("56161292", "Your On-Call rotation starts in 3 hours"))
        assertEquals(Tab.TRANSACTIONS, tab("AD-AIRWBK-S", "URGENT: Your Airtel number is scheduled for a plan change. Visit the Airtel app."))
    }

    @Test fun lastFiveMajority() {
        val body = "Introducing new plans starting at Rs 199"
        assertEquals(Tab.PROMOTIONS, tab("AD-ABCDEF", body))
        assertEquals(Tab.TRANSACTIONS, tab("AD-ABCDEF", body, listOf(Category.PROMOTION, Category.OTHER, Category.OTHER)))
        assertEquals(Tab.PROMOTIONS, tab("AD-ABCDEF", body, listOf(Category.PROMOTION, Category.PROMOTION, Category.OTHER)))
    }

    // ---------------------------------------------------------------- RCS Business

    private val hdfcRcs = "nbsgmy27mjqw4227nr2wuytlmuzgwx3bm5sw45c7l5avix27ojrg2lthn5xwoxz3l5eeirsdebbgc3tll45v6izqiiytqnkf@bot.rcs.google.com"

    @Test fun rcsSenderDecoded() {
        val s = MessageClassifier.parseSender(hdfcRcs)
        assertTrue(s.isRcs)
        assertEquals("HDFC Bank", s.rcsName)
        assertEquals("#0B185E", s.rcsColor)
        assertEquals("HDFC Bank", s.header)
        assertEquals(MessageClassifier.SenderType.BUSINESS, s.type)
        assertEquals("HDFC Bank", Extractors.prettyHeader(s.header!!))
    }

    @Test fun rcsTabs() {
        val ad = "Get a 100% Forex Markup Waiver. Dear Johns, get a 100% forex markup waiver. Do a minimum of 3 transactions at international merchant outlets, each for USD 100 or more, with your HDFC Bank Mastercard Credit Card xx7674."
        assertEquals(Tab.PROMOTIONS, tab(hdfcRcs, ad))
        assertEquals(Tab.TRANSACTIONS, tab(hdfcRcs, "482913 is the OTP for your HDFC Bank card ending 7674. Do not share."))
    }

    @Test fun brokenRcsFallsBack() {
        val s = MessageClassifier.parseSender("zzzz@bot.rcs.google.com")
        assertTrue(s.isRcs)
        assertEquals("Business chat (RCS)", s.header)
        assertNotNull(s.raw)
    }
}
