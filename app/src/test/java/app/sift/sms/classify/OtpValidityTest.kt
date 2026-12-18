package app.sift.sms.classify

import app.sift.sms.notify.Notifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpValidityTest {
    @Test fun readsStatedValidity() {
        assertEquals(5, OtpValidity.minutes("262742 is your OTP for JioThings.The OTP expires in 5 minutes. Do not share it with anyone."))
        assertEquals(10, OtpValidity.minutes("Use 123456 as OTP. Valid for 10 mins. Do not share."))
        assertEquals(3, OtpValidity.minutes("OTP 4321 is valid for 3 min only"))
        assertEquals(15, OtpValidity.minutes("123456 is your OTP, valid for the next 15 minutes"))
        assertEquals(1, OtpValidity.minutes("OTP 9876 expires in 30 seconds"))
        assertEquals(60, OtpValidity.minutes("OTP 1111 is valid for 1 hour"))
    }

    @Test fun noStatedValidity() {
        assertNull(OtpValidity.minutes("123456 is your OTP for login. Do not share it."))
        assertNull(OtpValidity.minutes("OTP 123456 for txn of Rs 500. Valid till 18-12-2026."))
        assertEquals(10 * 60_000L, OtpValidity.windowMs("123456 is your OTP"))
        assertEquals(30 * 60_000L, OtpValidity.windowMs("OTP 1111 is valid for 1 hour")) // card capped at 30 min
        assertEquals(5 * 60_000L, OtpValidity.windowMs("OTP expires in 5 minutes"))
    }

    @Test fun notificationClearsAtTheSooner() {
        assertEquals(1_000L + 3 * 60_000L, Notifier.otpDeadline(5, 1_000L, 3))
        assertEquals(1_000L + 5 * 60_000L, Notifier.otpDeadline(5, 1_000L, 10))
        assertEquals(1_000L + 5 * 60_000L, Notifier.otpDeadline(5, 1_000L, null))
        assertEquals(0L, Notifier.otpDeadline(0, 1_000L, 3)) // Never stays never
    }
}
