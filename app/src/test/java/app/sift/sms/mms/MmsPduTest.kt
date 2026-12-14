package app.sift.sms.mms

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class MmsPduTest {
    private fun ByteArrayOutputStream.text(s: String) { write(s.toByteArray()); write(0) }
    private fun ByteArrayOutputStream.uintvar(v: Int) {
        val bytes = mutableListOf(v and 0x7F)
        var x = v shr 7
        while (x > 0) { bytes.add(0, (x and 0x7F) or 0x80); x = x shr 7 }
        bytes.forEach { write(it) }
    }

    @Test fun notificationInd() {
        val o = ByteArrayOutputStream()
        o.write(0x8C); o.write(0x82)                       // type notification-ind
        o.write(0x98); o.text("T12345")                    // transaction id
        o.write(0x8D); o.write(0x92)                       // version 1.2
        o.write(0x89); val from = "+919847012345/TYPE=PLMN".toByteArray()
        o.write(from.size + 2); o.write(0x80); o.write(from); o.write(0) // from
        o.write(0x8E); o.write(0x02); o.write(0x30); o.write(0x39)        // size 12345 (long-int 2 bytes)
        o.write(0x88); o.write(0x05); o.write(0x81); o.write(0x03); o.write(0x09); o.write(0x3A); o.write(0x80) // expiry relative 604800
        o.write(0x83); o.text("http://mms.example.in/abc")              // content location
        val p = MmsPdu.parse(o.toByteArray())
        assertEquals(MmsPdu.TYPE_NOTIFICATION_IND, p.messageType)
        assertEquals("T12345", p.transactionId)
        assertEquals("+919847012345", p.from)
        assertEquals(12345L, p.messageSize)
        assertEquals("http://mms.example.in/abc", p.contentLocation)
    }

    @Test fun retrieveConf() {
        val o = ByteArrayOutputStream()
        o.write(0x8C); o.write(0x84)
        o.write(0x98); o.text("T1")
        o.write(0x8D); o.write(0x92)
        val from = "9847012345/TYPE=PLMN".toByteArray()
        o.write(0x89); o.write(from.size + 2); o.write(0x80); o.write(from); o.write(0)
        o.write(0x97); o.text("+919400000000/TYPE=PLMN")
        o.write(0x96); o.write(0x07); o.write(0xEA); o.text("Hello") // subject, utf-8 (106 = 0xEA)
        o.write(0x85); o.write(0x04); o.write(0x67); o.write(0x00); o.write(0x00); o.write(0x00) // date
        o.write(0x84); o.write(0xB3) // content-type multipart.related (0x33)
        // body: 2 parts
        o.uintvar(2)
        // part 1: text/plain; charset=utf-8, content-location "text.txt"
        val text = "Happy Onam! ".toByteArray()
        val h1 = ByteArrayOutputStream().apply {
            write(0x03); write(0x83); write(0x81); write(0xEA) // value-length 3: text/plain, charset=106
            write(0x8E); write("text.txt".toByteArray()); write(0)
        }.toByteArray()
        o.uintvar(h1.size); o.uintvar(text.size); o.write(h1); o.write(text)
        // part 2: image/jpeg with name param
        val img = ByteArray(300) { it.toByte() }
        val h2 = ByteArrayOutputStream().apply {
            val name = "photo.jpg".toByteArray()
            write(1 + 1 + name.size + 1); write(0x9E); write(0x85); write(name); write(0)
        }.toByteArray()
        o.uintvar(h2.size); o.uintvar(img.size); o.write(h2); o.write(img)

        val p = MmsPdu.parse(o.toByteArray())
        assertEquals(MmsPdu.TYPE_RETRIEVE_CONF, p.messageType)
        assertEquals("9847012345", p.from)
        assertEquals(listOf("+919400000000"), p.to)
        assertEquals("Hello", p.subject)
        assertEquals("application/vnd.wap.multipart.related", p.contentType)
        assertEquals(2, p.parts.size)
        assertEquals("text/plain", p.parts[0].contentType)
        assertEquals("Happy Onam! ", p.parts[0].text())
        assertEquals("text.txt", p.parts[0].name)
        assertEquals("image/jpeg", p.parts[1].contentType)
        assertEquals("photo.jpg", p.parts[1].name)
        assertEquals(300, p.parts[1].data.size)
    }

    @Test fun notifyRespRoundTrip() {
        val p = MmsPdu.parse(MmsPdu.notifyResp("T9"))
        assertEquals(0x83, p.messageType)
        assertEquals("T9", p.transactionId)
    }
}
