package app.sift.sms.classify

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageClassifierTest {
    @Test
    fun classifiesSamples() {
        for (c in CASES) {
            val sender = MessageClassifier.parseSender(c.sender)
            val r = MessageClassifier.classify(sender, c.body)
            assertEquals("category for: ${c.body}", c.category, r.category)
            if (c.otp != null) assertEquals("otp for: ${c.body}", c.otp, r.otp)
            if (c.tab != null) assertEquals("tab for: ${c.sender}", c.tab, MessageClassifier.tabFor(sender, c.body))
        }
    }

    @Test
    fun parsesTraiHeaders() {
        val s = MessageClassifier.parseSender("JD-HDFCBK-S")
        assertEquals("HDFCBK", s.header)
        assertEquals(MessageClassifier.TraiSuffix.SERVICE, s.suffix)
    }
}
