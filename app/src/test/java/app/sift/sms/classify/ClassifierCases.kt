package app.sift.sms.classify

import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.classify.MessageClassifier.Tab

data class Case(
    val sender: String,
    val body: String,
    val category: Category,
    val otp: String? = null,
    val tab: Tab? = null,
)

/** Real-world-shaped Indian SMS samples (numbers changed). */
val CASES = listOf(
    Case("JD-HDFCBK-S", "482913 is the OTP for txn of INR 1,250.00 at AMAZON on HDFC Bank card ending 4417. Valid till 10:42. Do not share OTP for security reasons.", Category.OTP, "482913", Tab.TRANSACTIONS),
    Case("VM-SBIOTP-T", "Dear Customer, OTP for your SBI login is 773201. Never share OTP with anyone. -SBI", Category.OTP, "773201"),
    Case("AX-AMAZON-S", "Use 5521 as your one-time password to sign in to Amazon. Don't share it with anyone.", Category.OTP, "5521"),
    Case("BZ-SWIGGY-S", "Your Swiggy verification code is 908172. It is valid for 10 minutes.", Category.OTP, "908172"),
    Case("AD-GOOGLE", "G-418273 is your Google verification code.", Category.OTP, "418273"),
    Case("JM-ICICIT-S", "ICICI Bank Acct XX921 debited for Rs 2,340.00 on 18-Nov-26; ZOMATO credited. UPI:432112345678. Call 18002662 for dispute. SMS BLOCK 921 to 9215676766", Category.TRANSACTION, null, Tab.TRANSACTIONS),
    Case("VK-KOTAKB-S", "Received Rs.15,000.00 in your Kotak Bank a/c XX4421 from RAHUL K on 19-11-26. UPI Ref 632918271102.", Category.TRANSACTION),
    Case("AD-HDFCBK-T", "Avl Bal in HDFC Bank A/c XX4417 as on 19-NOV-26 is INR 52,310.77. Never share your OTP or PIN with anyone.", Category.TRANSACTION),
    Case("TX-AIRTEL-S", "Your Airtel bill of Rs 599 is due on 25-Nov-2026. Pay now via Airtel Thanks app to avoid late fee.", Category.BILL),
    Case("AD-KSEBOK-G", "KSEB: Bill amount Rs.1,842 for consumer no 1157432009871 generated. Due date 02-12-2026.", Category.BILL, null, Tab.TRANSACTIONS),
    Case("VM-IRCTCI-S", "PNR:4512983321,TRN:16302,DOJ:22-11-26,SL,TVC-ERS,Dep:06:15,VISHNU,S4 32", Category.TRAVEL),
    Case("CP-MYNTRA-P", "Flat 60% OFF on top brands! Use code 2026 at checkout. Shop now: myntr.in/x T&C", Category.PROMOTION, null, Tab.PROMOTIONS),
    Case("BW-FLPKRT", "Big Billion Days SALE is LIVE! Up to 80% off on mobiles. Hurry, limited time offer!", Category.PROMOTION, null, Tab.PROMOTIONS),
    Case("+919847012345", "Reached home, will call you in 10 min", Category.PERSONAL, null, Tab.PERSONAL),
    Case("9847012345", "Meeting at 4. Gate code is 7781", Category.OTP, "7781", Tab.PERSONAL),
    Case("AX-PAYTMB-S", "Do not share this OTP with anyone. Paytm never calls asking for OTP.", Category.OTHER),
    Case("JK-JIOINF-S", "Your Jio number recharge of Rs 349 expires on 28-Nov-26. Recharge now to continue.", Category.BILL),
    Case("56161", "Your PAN verification request ID 88123 has been received.", Category.OTHER),
)
