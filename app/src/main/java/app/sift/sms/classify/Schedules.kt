package app.sift.sms.classify

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Appointments (doctor, lab, service centre…) and on-call rotations found in SMS. Pure Kotlin, unit-tested. */
object Schedules {

    // ---------------------------------------------------------------- appointments

    enum class ApptStatus { BOOKED, CANCELLED, RESCHEDULED }

    data class Appointment(
        val status: ApptStatus,
        val date: LocalDate?,
        /** "HH:mm" when the SMS gives a time. */
        val time: String?,
        val token: String?,
        /** "Dr. Chinnu K.V" */
        val doctor: String?,
        /** "Pediatrics and Neonatology" */
        val department: String?,
        /** "SHRC" from "Team SHRC" */
        val place: String?,
    )

    private val APPT_WORD = Regex(
        """\bappointment\b|\btoken\s*(?:no\.?|number|#)|\bconsult(?:ing|ation)\b|\bslot\s*(?:is\s*)?(?:booked|confirmed)\b|\bbooked\s+(?:a\s+|your\s+)?(?:slot|token|consultation|visit)\b|\bvisit\s+is\s+(?:scheduled|confirmed)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val CONFIRM = Regex("""\b(?:booked|confirmed|scheduled|reserved|fixed)\b""", RegexOption.IGNORE_CASE)
    private val CANCEL = Regex("""\b(?:cancel(?:l)?ed|cancellation)\b""", RegexOption.IGNORE_CASE)
    private val RESCHEDULE = Regex("""\b(?:re-?scheduled|postponed|preponed|moved)\s+(?:to|for)\b""", RegexOption.IGNORE_CASE)
    private val TOKEN = Regex("""\btoken\s*(?:no\.?|number|#)?\s*[:\-]?\s*(\d{1,4})\b""", RegexOption.IGNORE_CASE)
    private val DOCTOR = Regex("""\b(?:dr\.?|doctor)\s+([A-Za-z][A-Za-z.]*(?:\s+[A-Za-z][A-Za-z.]*){0,3}?)(?=\s+(?:department|dept|on|at|for|from|in|is|was|has|will|with|and)\b|\s*[,(]|\.\s|\.$|\s*$)""", RegexOption.IGNORE_CASE)
    private val DEPARTMENT = Regex("""\b(?:department|dept\.?)\s*(?:of\s+)?[:\-]?\s*([A-Za-z][A-Za-z &]{2,50}?)(?=\s+(?:on|at|for)\b|\s*[,.(]|\s*$)""", RegexOption.IGNORE_CASE)
    private val TEAM = Regex("""\bteam\s+([A-Z][A-Za-z0-9&]{1,20})\s*\.?\s*$""", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""\b(?:at|time|@|from)\s*[:\-]?\s*(\d{1,2})(?:[:.](\d{2}))?\s*([AaPp]\.?\s?[Mm]\.?)?""")

    private val NOT_APPOINTMENT = Regex("""\b(?:otp|offer|cashback|discount|sale|loan|emi|recharge|order|delivered|shipped|pnr|flight|train)\b""", RegexOption.IGNORE_CASE)

    fun appointment(text: String, today: LocalDate): Appointment? {
        if (!APPT_WORD.containsMatchIn(text) || NOT_APPOINTMENT.containsMatchIn(text)) return null
        val status = when {
            CANCEL.containsMatchIn(text) -> ApptStatus.CANCELLED
            RESCHEDULE.containsMatchIn(text) -> ApptStatus.RESCHEDULED
            CONFIRM.containsMatchIn(text) -> ApptStatus.BOOKED
            else -> return null
        }
        val date = if (status == ApptStatus.RESCHEDULED) Extractors.dateRightAfter(RESCHEDULE, text, today) ?: Extractors.datesIn(text, today).lastOrNull()
        else Extractors.datesIn(text, today).firstOrNull()
        if (status != ApptStatus.CANCELLED && date == null) return null
        return Appointment(
            status, date, time(text), TOKEN.find(text)?.groupValues?.get(1),
            DOCTOR.find(text)?.groupValues?.get(1)?.let { "Dr. " + titleCase(it.trim().trimEnd('.')) },
            DEPARTMENT.find(text)?.groupValues?.get(1)?.let { titleCase(it.trim()) },
            TEAM.find(text.trim())?.groupValues?.get(1),
        )
    }

    private fun time(text: String): String? {
        for (m in TIME.findAll(text)) {
            var h = m.groupValues[1].toInt()
            val min = m.groupValues[2].ifEmpty { "0" }.toInt()
            val ampm = m.groupValues[3].lowercase().filter { it.isLetter() }
            if (ampm.isEmpty() && m.groupValues[2].isEmpty()) continue // "at 5" alone is too vague
            if (h > 23 || min > 59) continue
            if (ampm == "pm" && h < 12) h += 12
            if (ampm == "am" && h == 12) h = 0
            return "%02d:%02d".format(h, min)
        }
        return null
    }

    /** "PEDIATRICS AND NEONATOLOGY" → "Pediatrics and Neonatology"; keeps initials like "K.V". */
    fun titleCase(s: String): String = s.split(Regex("\\s+")).joinToString(" ") { w ->
        when {
            w.lowercase() in setOf("and", "of", "the", "&") -> w.lowercase()
            w.contains('.') || w.length <= 2 -> w.uppercase()
            else -> w.lowercase().replaceFirstChar { it.uppercase() }
        }
    }

    // ---------------------------------------------------------------- on-call

    data class OnCall(
        /** Start (or end, when [isEnd]) in the phone's time zone. */
        val at: LocalDateTime,
        val isEnd: Boolean,
        /** "Emerald Perks - Primary L1" */
        val label: String?,
    )

    private val ON_CALL = Regex("""\bon[\s-]?call\b""", RegexOption.IGNORE_CASE)
    private val ON_CALL_EVENT = Regex("""\b(?:rotation|shift|schedule)\b.{0,30}?\b(start(?:s|ing)?|begin(?:s|ning)?|end(?:s|ing)?|over)\b""", RegexOption.IGNORE_CASE)
    private val ABSOLUTE = Regex(
        """\bon\s+(?:[A-Za-z]{3,9},?\s+)?([A-Za-z]{3,9})\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s+(\d{4}))?\s+at\s+(\d{1,2})(?::(\d{2}))?\s*([AaPp][Mm])?\s*([A-Z]{2,5})?\b""",
    )
    private val RELATIVE = Regex("""\bin\s+(\d{1,3})\s*(hours?|hrs?|h|minutes?|mins?|m)\b""", RegexOption.IGNORE_CASE)

    private val ZONES = mapOf(
        "IST" to "Asia/Kolkata", "UTC" to "UTC", "GMT" to "UTC", "BST" to "Europe/London", "CET" to "Europe/Paris",
        "CEST" to "Europe/Paris", "EST" to "America/New_York", "EDT" to "America/New_York", "CST" to "America/Chicago",
        "CDT" to "America/Chicago", "MST" to "America/Denver", "MDT" to "America/Denver", "PST" to "America/Los_Angeles",
        "PDT" to "America/Los_Angeles", "SGT" to "Asia/Singapore", "JST" to "Asia/Tokyo", "AEST" to "Australia/Sydney",
        "AEDT" to "Australia/Sydney", "GST" to "Asia/Dubai",
    )

    private val MONTHS = (1..12).associateBy { java.time.Month.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() } +
        (1..12).associateBy { java.time.Month.of(it).getDisplayName(TextStyle.SHORT, Locale.ENGLISH).lowercase() } + mapOf("sept" to 9)

    /**
     * "Your On-Call rotation starts in 3 hours on December 17 at 7:30 AM IST for Emerald Perks for Emerald Perks - Primary | L1".
     * The absolute time wins; "in 3 hours" (from when the SMS arrived) is the fallback.
     */
    fun onCall(text: String, receivedAt: ZonedDateTime, zone: ZoneId = receivedAt.zone): OnCall? {
        if (!ON_CALL.containsMatchIn(text)) return null
        val event = ON_CALL_EVENT.find(text)?.groupValues?.get(1)?.lowercase() ?: return null
        val isEnd = event.startsWith("end") || event == "over"
        val at: ZonedDateTime = ABSOLUTE.find(text)?.let { m ->
            val month = MONTHS[m.groupValues[1].lowercase()] ?: return@let null
            val day = m.groupValues[2].toInt()
            var h = m.groupValues[4].toInt()
            val min = m.groupValues[5].ifEmpty { "0" }.toInt()
            val ampm = m.groupValues[6].lowercase()
            if (ampm == "pm" && h < 12) h += 12
            if (ampm == "am" && h == 12) h = 0
            val srcZone = ZONES[m.groupValues[7]]?.let(ZoneId::of) ?: zone
            val base = receivedAt.withZoneSameInstant(srcZone)
            val year = m.groupValues[3].toIntOrNull() ?: base.year.let { y ->
                // "December 17" sent on 30 Dec means next year only if that date is well in the past.
                if (runCatching { LocalDate.of(y, month, day) }.getOrNull()?.isBefore(base.toLocalDate().minusDays(30)) == true) y + 1 else y
            }
            runCatching { ZonedDateTime.of(LocalDate.of(year, month, day), LocalTime.of(h, min), srcZone) }.getOrNull()
        } ?: RELATIVE.find(text)?.let { m ->
            val n = m.groupValues[1].toLong()
            val unit = m.groupValues[2].lowercase()
            receivedAt.plus(if (unit.startsWith("h")) Duration.ofHours(n) else Duration.ofMinutes(n))
        } ?: return null
        return OnCall(at.withZoneSameInstant(zone).toLocalDateTime(), isEnd, label(text))
    }

    /** The schedule name after the last "for": "Emerald Perks - Primary | L1" → "Emerald Perks - Primary L1". */
    private fun label(text: String): String? {
        val i = Regex("""\bfor\s+""", RegexOption.IGNORE_CASE).findAll(text).lastOrNull() ?: return null
        val raw = text.substring(i.range.last + 1).trim().trimEnd('.')
        return raw.replace(Regex("""\s*[|@]\s*"""), " ").replace(Regex("""\s+"""), " ").trim().take(60).ifEmpty { null }
    }
}
