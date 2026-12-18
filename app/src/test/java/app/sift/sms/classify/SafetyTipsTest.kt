package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyTipsTest {
    private fun tip(address: String, body: String): Boolean {
        val sender = MessageClassifier.parseSender(address)
        val result = MessageClassifier.classify(sender, body)
        val scam = ScamDetector.check(sender, body, isContact = false)
        return SafetyTips.isTip(sender, body, result, scam)
    }

    @Test fun sbiAdvisory() = assertTrue(tip("JD-SBIBNK-S",
        "Dear SBI Customer, beware of digital arrest, investment scam. Never share OTP/PIN, install remote app or click link. Report frauds to 1930 or cybercrime.gov.in."))

    @Test fun idfcAdvisoryFromPromoHeader() = assertTrue(tip("JD-IDFCFB-P",
        "This Fraud Awareness Week, let's pledge to Stay Alert! Never share details/ send money on false claims of digital arrest or investment schemes – IDFC FIRST Bank"))

    @Test fun axisAdvisoryInMalayalam() = assertTrue(tip("AD-AXISBK-S",
        "ശ്രദ്ധിക്കുക! നിങ്ങളുടെ OTP, PIN, പാസ്‌വേഡ്, അല്ലെങ്കിൽ CVV എന്നിവ ആരുമായും - ബാങ്ക് ജീവനക്കാർ, പോലീസ്, അല്ലെങ്കിൽ സർക്കാർ ഉദ്യോഗസ്ഥരുമായോ പോലും പങ്കിടരുത്. യഥാർത്ഥ അധികാരികൾ ഇത്തരം വിവരങ്ങൾ ചോദിക്കില്ല. ആരെങ്കിലും ചോദിച്ചാൽ അത് തട്ടിപ്പാണ്. ഉടൻ 1930-ൽ വിളിക്കുക - ആക്സിസ് ബാങ്ക്"))

    @Test fun samePhrasesFromAPhoneNumberAreNotATip() = assertFalse(tip("+919876543210",
        "Dear SBI Customer, beware of fraud. Never share OTP. Report to 1930."))

    @Test fun samePhrasesFromAnUnknownSenderAreNotATip() = assertFalse(tip("VM-SBIALR-S",
        "Dear SBI Customer, beware of fraud. Never share OTP. Report to 1930."))

    @Test fun advisoryWithALinkIsNotATip() = assertFalse(tip("JD-SBIBNK-S",
        "Beware of fraud! Never share OTP. Update your KYC now at https://sbi-kyc.example.in/update to avoid block."))

    @Test fun bankPromoIsNotATip() = assertFalse(tip("JD-IDFCFB-P",
        "Did you know you can scan and make UPI payments with your IDFC FIRST Bank Credit Card? Click to activate instantly! TCA https://idfcfs.bank.in/IDFCFB/bBO8VG"))

    @Test fun transactionIsNotATip() = assertFalse(tip("JD-SBIBNK-S",
        "Dear Customer, Your A/C ending with 1473 has been debited for INR 236.0 on 12-12-25 towards annual maintenance charges. Never share OTP. Report fraud to 1930."))

    @Test fun otpIsNotATip() = assertFalse(tip("AD-HDFCBK-S",
        "482913 is your OTP for login. Never share it with anyone. Beware of fraud calls."))

    @Test fun traiDndAdviceWithGovLinksIsATip() = assertTrue(tip("JM-TRAIND-G",
        "സ്പാം കോളുകൾ കൊണ്ട് ബുദ്ധിമുട്ടുന്നുണ്ടോ? TRAI DND ആപ്പിൽ സ്പാം റിപ്പോർട്ട് ചെയ്യൂ. TRAI DND ആപ്പിൽ റിപ്പോർട്ട് ചെയ്യുന്നത് എളുപ്പവും വേഗത്തിലുള്ളതുമാണ്. ഇന്ന് തന്നെ ഇൻസ്റ്റാൾ ചെയ്യൂ. ആൻഡ്രോയിഡ്: https://link.trai.gov.in/98e95436 ഐഒഎസ്: https://link.trai.gov.in/c95bcef1"))

    @Test fun govSenderWithNonGovLinkIsNotATip() = assertFalse(tip("JM-TRAIND-G",
        "Report spam in the TRAI DND app. Beware of fraud. Install: https://trai-dnd.example.com/app"))

    private val ndma1 = "അടുത്ത 3 മണിക്കൂറിൽ ആലപ്പുഴ,കോട്ടയം,എറണാകുളം ജില്ലകളിൽ ഒറ്റപ്പെട്ടയിടങ്ങളിൽ ഇടിമിന്നലോട് കൂടിയ ഇടത്തരം മഴയ്ക്കും 50 kmph വരെ വേഗതയിൽ ശക്തമായ കാറ്റിനും സാധ്യത. 25.11.2026; 02.50 pm; IMD -KSDMA"
    private val ndma2 = "എറണാകുളം ജില്ലയിൽ ഒറ്റപ്പെട്ടയിടങ്ങളിൽ ഇടിമിന്നലോട് കൂടിയ ഇടത്തരം മഴയ്ക്കും 50 kmph വരെ വേഗതയിൽ ശക്തമായ കാറ്റിനും സാധ്യത. 02.12.2026; 07.30 pm"

    @Test fun ndmaWeatherAlerts() {
        assertTrue(WeatherAlerts.isAlert(MessageClassifier.parseSender("JG-NDMAEW-G"), ndma1))
        assertTrue(WeatherAlerts.isAlert(MessageClassifier.parseSender("JA-NDMAEW-G"), ndma2)) // no "IMD" line
    }

    @Test fun weatherWordsFromNonGovSenderAreNotAnAlert() {
        assertFalse(WeatherAlerts.isAlert(MessageClassifier.parseSender("JD-JIOMRT-P"), "Rain sale! Thunderstorm of offers, heavy rain of discounts"))
        assertFalse(WeatherAlerts.isAlert(MessageClassifier.parseSender("+919876543210"), ndma1))
    }

    @Test fun weatherAlertGoesStaleAfterSixHours() {
        assertTrue(WeatherAlerts.isFresh(sentAt = 0L, now = 5 * 3_600_000L))
        assertFalse(WeatherAlerts.isFresh(sentAt = 0L, now = 7 * 3_600_000L))
    }

    @Test fun governmentSenderNames() {
        assertEquals("Disaster alerts (NDMA)", FinanceRules.knownName("NDMAEW"))
        assertEquals("TRAI", FinanceRules.knownName("TRAIND"))
    }
}
