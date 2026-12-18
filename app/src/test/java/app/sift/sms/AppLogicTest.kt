package app.sift.sms

import app.sift.sms.data.DEFAULT_QUICK_REPLIES
import app.sift.sms.data.KeyedCache
import app.sift.sms.data.THEME_KEYS
import app.sift.sms.data.orderByRecent
import app.sift.sms.data.resolveTheme
import app.sift.sms.data.upgradeQuickReplies
import app.sift.sms.ui.WhatsNew
import app.sift.sms.notify.Notifier
import app.sift.sms.data.Reminder
import app.sift.sms.work.Reminders
import app.sift.sms.classify.FinanceRules
import app.sift.sms.ui.theme.THEME_LABELS
import app.sift.sms.ui.theme.THEME_SWATCHES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings, theme, quick reply, What's new and cache rules added in 1.9.x. */
class AppLogicTest {

    // ---------------------------------------------------------------- themes

    @Test fun themeKeysMatchTheThemeList() {
        assertEquals(THEME_KEYS, THEME_LABELS.keys)
    }

    @Test fun everyThemeHasASwatch() {
        THEME_LABELS.keys.forEach { assertTrue("no swatch for $it", THEME_SWATCHES.containsKey(it)) }
    }

    @Test fun savedThemeIsKept() {
        THEME_KEYS.forEach { assertEquals(it, resolveTheme(it, null)) }
    }

    @Test fun removedThemesMoveToClosestMatch() {
        mapOf(
            "SKY" to "OCEAN", "SNOW" to "MIDNIGHT", "SLATE" to "MONO",
            "TEAL" to "CYAN", "MAGENTA" to "ROSE", "PLUM" to "ROSE", "RUBY" to "RED",
        ).forEach { (old, new) -> assertEquals(old, new, resolveTheme(old, null)) }
    }

    @Test fun legacyThemeKeysAreMappedOnce() {
        assertEquals("LAVENDER", resolveTheme(null, "ROSE")) // old "Rose Quartz" was violet
        assertEquals("ROSE", resolveTheme(null, "ROSY"))
        assertEquals("PEACH", resolveTheme(null, "SUNSET"))
        assertEquals("PEACH", resolveTheme(null, "APRICOT"))
        assertEquals("MINT", resolveTheme(null, "TEAL")) // legacy Teal → Mint, not the newer Cyan
        assertEquals("MONO", resolveTheme(null, "GRAPHITE"))
        assertEquals("MIDNIGHT", resolveTheme(null, null))
    }

    @Test fun unknownThemeFallsBackToMidnight() {
        assertEquals("MIDNIGHT", resolveTheme("NOT_A_THEME", null))
        assertEquals("MIDNIGHT", resolveTheme(null, "NOT_A_THEME"))
    }

    // ---------------------------------------------------------------- quick replies

    @Test fun quickRepliesDefaultWhenNothingSaved() {
        assertEquals(DEFAULT_QUICK_REPLIES, upgradeQuickReplies(null))
        assertEquals(DEFAULT_QUICK_REPLIES, upgradeQuickReplies(""))
    }

    @Test fun oldDefaultListIsUpgraded() {
        val old = listOf("OK", "Thanks!", "On my way", "Call you later", "Busy now, will text soon", "Yes", "No")
        assertEquals(DEFAULT_QUICK_REPLIES, upgradeQuickReplies(old.joinToString("\n")))
    }

    @Test fun editedListIsKept() {
        assertEquals(listOf("Hi", "Bye"), upgradeQuickReplies("Hi\n\nBye\n"))
    }

    @Test fun recentlyUsedRepliesComeFirst() {
        val list = listOf("OK", "Yes", "No", "Sure")
        assertEquals(listOf("No", "Yes", "OK", "Sure"), orderByRecent(list, mapOf("Yes" to 100L, "No" to 200L)))
        assertEquals(list, orderByRecent(list, emptyMap())) // never used: saved order
    }

    // ---------------------------------------------------------------- What's new

    @Test fun whatsNewShowsOnceAfterAnUpdate() {
        assertEquals(WhatsNew.Decision.SHOW, WhatsNew.decide(seen = -1, installedCode = 61, notesFor = 61, freshInstall = false))
        assertEquals(WhatsNew.Decision.NOTHING, WhatsNew.decide(seen = 61, installedCode = 61, notesFor = 61, freshInstall = false))
        assertEquals(WhatsNew.Decision.NOTHING, WhatsNew.decide(seen = 61, installedCode = 62, notesFor = 61, freshInstall = false))
    }

    @Test fun whatsNewIsSilentOnFreshInstall() {
        assertEquals(WhatsNew.Decision.MARK_SEEN, WhatsNew.decide(seen = -1, installedCode = 61, notesFor = 61, freshInstall = true))
    }

    @Test fun whatsNewNeverShowsOnOlderBuild() {
        assertEquals(WhatsNew.Decision.NOTHING, WhatsNew.decide(seen = -1, installedCode = 60, notesFor = 61, freshInstall = false))
    }

    // ---------------------------------------------------------------- scam cache

    @Test fun cacheRecomputesOnlyWhenKeyChanges() {
        val cache = KeyedCache<Long, String?>()
        var calls = 0
        val compute = { calls++; "risk$calls" }
        assertEquals("risk1", cache.get(1L, "a", compute))
        assertEquals("risk1", cache.get(1L, "a", compute)) // same latest message: cached
        assertEquals(1, calls)
        assertEquals("risk2", cache.get(1L, "b", compute)) // new message: checked again
        assertEquals("risk3", cache.get(2L, "a", compute)) // other chat: own entry
        assertEquals(3, calls)
    }

    @Test fun cacheKeepsNullResults() {
        val cache = KeyedCache<Long, String?>()
        var calls = 0
        cache.get(1L, "a") { calls++; null }
        cache.get(1L, "a") { calls++; null }
        assertEquals(1, calls) // "not a scam" is cached too
    }

    // ---------------------------------------------------------------- bill reminders

    private fun bill(id: Long, addr: String, amount: String?, min: String?, due: Long = 20_000, at: Long = id) =
        Reminder(id, 1, addr, "BILL", "ICICI Bank", amount, min, due, null, null, null, null, null, at, false)

    @Test fun sameBillFromTwoSendersIsOneReminder() {
        val a = bill(1, "AX-ICICIT-S", "32,654.54", null)
        val b = bill(2, "JM-ICICIB-S", "32654.54", "7,230.00")
        assertEquals(listOf(a), Reminders.duplicateBills(listOf(a, b))) // keeps the one with the minimum due
    }

    @Test fun differentCardsOnTheSameDayStay() {
        val a = bill(1, "AX-ICICIT-S", "32,654.54", null)
        val b = bill(2, "AX-ICICIT-S", "5,909.71", null)
        assertEquals(emptyList<Reminder>(), Reminders.duplicateBills(listOf(a, b)))
    }

    @Test fun billsWithoutAmountAreNeverMerged() {
        assertEquals(false, Reminders.sameAmount(null, null))
        assertEquals(emptyList<Reminder>(), Reminders.duplicateBills(listOf(bill(1, "A", null, null), bill(2, "B", null, null))))
    }

    @Test fun reminderAmountsUseIndianGrouping() {
        assertEquals("₹33,832", Reminders.money("33832"))
        assertEquals("₹32,654.54", Reminders.money("32,654.54"))
        assertEquals("₹7,230", Reminders.money("7,230.00"))
        assertEquals(null, Reminders.money(null))
    }

    @Test fun billNamesAreReadable() {
        assertEquals("SBI Card", Reminders.displayTitle(bill(1, "AD-MYSBIC-S", "33832", null).copy(title = "Mysbic")))
        assertEquals("KFON", Reminders.displayTitle(bill(2, "JD-KFONLT-S", null, null).copy(title = "Kfonlt")))
    }

    @Test fun knownSenderNamesOnlyForKnownIds() {
        assertEquals("SBI Card", FinanceRules.knownName("MYSBIC"))
        assertEquals("KFON", FinanceRules.knownName("KFONLT"))
        assertEquals("HDFC Bank", FinanceRules.knownName("hdfcbk"))
        assertEquals("JioMart", FinanceRules.knownName("JIOMRT")) // shop, not the telecom
        assertEquals(null, FinanceRules.knownName("EASYBY")) // unknown: keep showing the sender ID
        assertEquals(null, FinanceRules.knownName(null))
    }

    @Test fun otpNotificationDeadline() {
        assertEquals(1_000L + 5 * 60_000L, Notifier.otpDeadline(5, 1_000L))
        assertEquals(0L, Notifier.otpDeadline(0, 1_000L)) // Never
    }
}
