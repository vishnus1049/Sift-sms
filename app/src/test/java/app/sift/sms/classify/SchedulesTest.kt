package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SchedulesTest {
    private val ist = ZoneId.of("Asia/Kolkata")

    // ---------------------------------------------------------------- appointments

    @Test fun shrcTokenBooking() {
        val today = LocalDate.of(2026, 12, 15)
        for (who in listOf("RITHWIN VISHNU", "RITHWIN")) {
            val a = Schedules.appointment(
                "Dear $who, We have booked Token No. 36 for consulting DR. CHINNU K.V Department PEDIATRICS AND NEONATOLOGY on 16/12/2026. Kindly be present 15 minutes before the token time. Team SHRC",
                today,
            )!!
            assertEquals(Schedules.ApptStatus.BOOKED, a.status)
            assertEquals(LocalDate.of(2026, 12, 16), a.date)
            assertEquals("36", a.token)
            assertEquals("Dr. Chinnu K.V", a.doctor)
            assertEquals("Pediatrics and Neonatology", a.department)
            assertEquals("SHRC", a.place)
            assertNull(a.time)
        }
    }

    @Test fun appointmentWithTimeAndCancel() {
        val today = LocalDate.of(2026, 12, 15)
        val a = Schedules.appointment("Your appointment with Dr. Meera Nair is confirmed for 20/12/2026 at 10:30 AM. - City Clinic", today)!!
        assertEquals(LocalDate.of(2026, 12, 20), a.date)
        assertEquals("10:30", a.time)
        assertEquals("Dr. Meera Nair", a.doctor)
        val c = Schedules.appointment("Your appointment on 20/12/2026 has been cancelled. - City Clinic", today)!!
        assertEquals(Schedules.ApptStatus.CANCELLED, c.status)
        val r = Schedules.appointment("Your appointment has been rescheduled to 22/12/2026 at 4:00 PM. - City Clinic", today)!!
        assertEquals(Schedules.ApptStatus.RESCHEDULED, r.status)
        assertEquals(LocalDate.of(2026, 12, 22), r.date)
        assertEquals("16:00", r.time)
    }

    @Test fun notAppointments() {
        val today = LocalDate.of(2026, 12, 15)
        assertNull(Schedules.appointment("Book your appointment now and get 20% cashback! Offer till 31/12/2026", today))
        assertNull(Schedules.appointment("Your order is confirmed and will be delivered on 18/12/2026", today))
        assertNull(Schedules.appointment("482913 is your OTP to confirm the appointment booking", today))
    }

    // ---------------------------------------------------------------- on-call

    private val sms = ZonedDateTime.of(2026, 12, 17, 4, 30, 0, 0, ZoneId.of("Asia/Kolkata"))

    @Test fun datadogRotations() {
        val a = Schedules.onCall("Your On-Call rotation starts in 3 hours on December 17 at 7:30 AM IST for Emerald Perks for Emerald Perks - Primary | L1", sms, ist)!!
        assertEquals(LocalDateTime.of(2026, 12, 17, 7, 30), a.at)
        assertFalse(a.isEnd)
        assertEquals("Emerald Perks - Primary L1", a.label)
        val b = Schedules.onCall("Your On-Call rotation starts in 3 hours on December 17 at 7:30 AM IST for Financial Services (Emerald Advance Loan) for Financial Services (EAL) Primary| L1", sms, ist)!!
        assertEquals(a.at, b.at)
        assertEquals("Financial Services (EAL) Primary L1", b.label)
        val c = Schedules.onCall("Your On-Call rotation starts in 3 hours on December 16 at 7:30 AM IST for Financial Services (Emerald Advance Loan) for Financial Services (EAL) Primary@ L1", sms.minusDays(1), ist)!!
        assertEquals("Financial Services (EAL) Primary L1", c.label)
        assertEquals(LocalDateTime.of(2026, 12, 16, 7, 30), c.at)
    }

    @Test fun relativeAndTimeZones() {
        val rel = Schedules.onCall("Your on-call shift starts in 45 minutes for Payments - Secondary", sms, ist)!!
        assertEquals(LocalDateTime.of(2026, 12, 17, 5, 15), rel.at)
        val utc = Schedules.onCall("Your On-Call rotation starts on December 17 at 2:00 AM UTC for Core API", sms.minusHours(3), ist)!!
        assertEquals(LocalDateTime.of(2026, 12, 17, 7, 30), utc.at)
        val end = Schedules.onCall("Your On-Call rotation ends in 1 hour for Emerald Perks - Primary | L1", sms, ist)!!
        assertTrue(end.isEnd)
    }

    @Test fun notOnCall() {
        assertNull(Schedules.onCall("Call us on 1800 123 456 for help", sms, ist))
        assertNull(Schedules.onCall("Your on-call doctor is available 24x7", sms, ist))
    }
}
