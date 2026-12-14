package app.sift.sms.mms

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Minimal decoder for the MMS PDUs a default SMS app must handle on receive
 * (OMA-MMS-ENC 1.3 + WAP-230-WSP): M-Notification.ind and M-Retrieve.conf.
 * Pure Kotlin so it can be unit-tested on the JVM.
 */
object MmsPdu {

    const val TYPE_NOTIFICATION_IND = 0x82
    const val TYPE_RETRIEVE_CONF = 0x84

    // header field codes (without the 0x80 bit)
    private const val BCC = 0x01
    private const val CC = 0x02
    private const val CONTENT_LOCATION = 0x03
    private const val CONTENT_TYPE = 0x04
    private const val DATE = 0x05
    private const val EXPIRY = 0x08
    private const val FROM = 0x09
    private const val MESSAGE_ID = 0x0B
    private const val MESSAGE_TYPE = 0x0C
    private const val MMS_VERSION = 0x0D
    private const val MESSAGE_SIZE = 0x0E
    private const val SUBJECT = 0x16
    private const val TO = 0x17
    private const val TRANSACTION_ID = 0x18

    data class Part(
        val contentType: String,
        val name: String?,
        val charset: Int?,
        val contentId: String?,
        val data: ByteArray,
    ) {
        val isText: Boolean get() = contentType.startsWith("text/") && contentType != "text/x-vcard"
        fun text(): String = String(data, charsetFor(charset))
    }

    data class Pdu(
        val messageType: Int,
        val transactionId: String? = null,
        val version: Int? = null,
        val from: String? = null,
        val to: List<String> = emptyList(),
        val cc: List<String> = emptyList(),
        val subject: String? = null,
        val dateSeconds: Long? = null,
        val messageId: String? = null,
        val messageSize: Long? = null,
        val expirySeconds: Long? = null,
        val contentLocation: String? = null,
        val contentType: String? = null,
        val parts: List<Part> = emptyList(),
    )

    class ParseException(msg: String) : Exception(msg)

    fun charsetFor(mib: Int?): Charset = when (mib) {
        4 -> Charsets.ISO_8859_1
        1000 -> Charsets.UTF_16
        1015 -> Charsets.UTF_16
        else -> Charsets.UTF_8 // 106 = UTF-8, 3 = US-ASCII (subset)
    }

    private val WELL_KNOWN_TYPES = mapOf(
        0x00 to "*/*", 0x01 to "text/*", 0x02 to "text/html", 0x03 to "text/plain", 0x06 to "text/x-vcalendar",
        0x07 to "text/x-vcard", 0x08 to "text/vnd.wap.wml", 0x1C to "image/*", 0x1D to "image/gif", 0x1E to "image/jpeg",
        0x1F to "image/tiff", 0x20 to "image/png", 0x21 to "image/vnd.wap.wbmp",
        0x22 to "application/vnd.wap.multipart.*", 0x23 to "application/vnd.wap.multipart.mixed",
        0x26 to "application/vnd.wap.multipart.alternative", 0x29 to "application/xml", 0x2A to "text/xml",
        0x33 to "application/vnd.wap.multipart.related", 0x3E to "application/vnd.wap.mms-message",
    )

    private class Reader(val b: ByteArray, var p: Int = 0, val end: Int = b.size) {
        fun has() = p < end
        fun peek(): Int = b[p].toInt() and 0xFF
        fun u8(): Int { if (p >= end) throw ParseException("Unexpected end"); return b[p++].toInt() and 0xFF }
        fun uintvar(): Long {
            var v = 0L
            repeat(5) {
                val x = u8()
                v = (v shl 7) or (x and 0x7F).toLong()
                if (x and 0x80 == 0) return v
            }
            throw ParseException("Bad uintvar")
        }
        fun valueLength(): Int {
            val x = u8()
            return when {
                x < 0x1F -> x
                x == 0x1F -> uintvar().toInt()
                else -> throw ParseException("Bad value-length $x")
            }
        }
        fun bytes(n: Int): ByteArray {
            if (n < 0 || p + n > end) throw ParseException("Bad length $n")
            return b.copyOfRange(p, p + n).also { p += n }
        }
        fun cstring(): ByteArray {
            if (has() && peek() == 0x7F) p++ // quote
            val start = p
            while (p < end && b[p].toInt() != 0) p++
            val out = b.copyOfRange(start, p)
            if (p < end) p++ // skip NUL
            return out
        }
        fun text(): String = String(cstring(), Charsets.UTF_8)
        fun longInt(): Long {
            val n = u8()
            if (n > 8) throw ParseException("Bad long-integer")
            var v = 0L
            repeat(n) { v = (v shl 8) or u8().toLong() }
            return v
        }
        fun integer(): Long = if (peek() and 0x80 != 0) (u8() and 0x7F).toLong() else longInt()

        /** Encoded-string-value: Text-string | Value-length Char-set Text-string */
        fun encodedString(): String {
            if (peek() < 0x20) {
                val len = valueLength()
                val stop = p + len
                val cs = if (peek() and 0x80 != 0) u8() and 0x7F else longInt().toInt()
                val raw = cstring()
                p = maxOf(p, stop)
                return String(raw, charsetFor(cs))
            }
            return text()
        }

        /** Skips any WSP value whose structure we don't care about. */
        fun skipValue() {
            val x = peek()
            when {
                x < 0x1F -> { val n = valueLength(); p += n }
                x == 0x1F -> { p++; val n = uintvar().toInt(); p += n }
                x >= 0x80 -> p++
                else -> cstring()
            }
        }
    }

    private fun cleanAddress(a: String): String = a.substringBefore("/TYPE=").trim()

    /** Content-type value: well-known short int, text, or general form with parameters. */
    private fun Reader.contentType(): Triple<String, Int?, String?> {
        val x = peek()
        if (x and 0x80 != 0) { p++; return Triple(WELL_KNOWN_TYPES[x and 0x7F] ?: "application/octet-stream", null, null) }
        if (x >= 0x20) return Triple(text().lowercase(), null, null)
        val len = valueLength()
        val stop = p + len
        val media = if (peek() and 0x80 != 0) WELL_KNOWN_TYPES[u8() and 0x7F] ?: "application/octet-stream"
        else if (peek() < 0x1F) { integer(); "application/octet-stream" } else text().lowercase()
        var charset: Int? = null
        var name: String? = null
        while (p < stop) {
            val param = peek()
            if (param and 0x80 != 0) {
                p++
                when (param and 0x7F) {
                    0x01 -> charset = if (peek() and 0x80 != 0) u8() and 0x7F else if (peek() < 0x1F) integer().toInt() else { text(); null }
                    0x05, 0x17 -> name = text() // name (WSP 1.1 / 1.4)
                    0x09 -> skipValue() // type (multipart/related start type)
                    0x0A, 0x19 -> skipValue() // start
                    else -> skipValue()
                }
            } else {
                // untyped parameter: token-text then value
                val key = text().lowercase()
                if (key == "name") name = text() else if (p < stop) skipValue()
            }
        }
        p = stop
        return Triple(media, charset, name)
    }

    fun parse(bytes: ByteArray): Pdu {
        val r = Reader(bytes)
        var pdu = Pdu(messageType = 0)
        val to = mutableListOf<String>()
        val cc = mutableListOf<String>()
        var bodyContentType: String? = null
        headers@ while (r.has()) {
            val field = r.u8()
            if (field and 0x80 == 0) { r.p--; r.cstring(); r.skipValue(); continue } // application header
            when (field and 0x7F) {
                MESSAGE_TYPE -> pdu = pdu.copy(messageType = r.u8())
                TRANSACTION_ID -> pdu = pdu.copy(transactionId = r.text())
                MMS_VERSION -> pdu = pdu.copy(version = r.u8() and 0x7F)
                FROM -> {
                    val len = r.valueLength()
                    val stop = r.p + len
                    val token = r.u8()
                    if (token == 0x80) pdu = pdu.copy(from = cleanAddress(r.encodedString()))
                    r.p = stop
                }
                TO -> to += cleanAddress(r.encodedString())
                CC -> cc += cleanAddress(r.encodedString())
                BCC -> r.encodedString()
                SUBJECT -> pdu = pdu.copy(subject = r.encodedString())
                DATE -> pdu = pdu.copy(dateSeconds = r.longInt())
                MESSAGE_ID -> pdu = pdu.copy(messageId = r.text())
                MESSAGE_SIZE -> pdu = pdu.copy(messageSize = r.integer())
                CONTENT_LOCATION -> pdu = pdu.copy(contentLocation = r.text())
                EXPIRY -> {
                    val len = r.valueLength()
                    val stop = r.p + len
                    val token = r.u8()
                    val v = r.longInt()
                    pdu = pdu.copy(expirySeconds = if (token == 0x80) v else (System.currentTimeMillis() / 1000 + v))
                    r.p = stop
                }
                CONTENT_TYPE -> {
                    bodyContentType = r.contentType().first
                    break@headers // Content-Type is always the last header; the body follows
                }
                else -> r.skipValue()
            }
        }
        pdu = pdu.copy(to = to, cc = cc, contentType = bodyContentType)
        if (bodyContentType != null && r.has()) {
            pdu = pdu.copy(
                parts = if (bodyContentType.contains("multipart")) parseMultipart(r)
                else listOf(Part(bodyContentType, null, null, null, r.bytes(r.end - r.p))),
            )
        }
        return pdu
    }

    private fun parseMultipart(r: Reader): List<Part> {
        val count = r.uintvar().toInt()
        val parts = mutableListOf<Part>()
        repeat(count) {
            val headersLen = r.uintvar().toInt()
            val dataLen = r.uintvar().toInt()
            val headersEnd = r.p + headersLen
            val (type, charset, nameParam) = r.contentType()
            var name = nameParam
            var cid: String? = null
            while (r.p < headersEnd) {
                val h = r.peek()
                if (h and 0x80 != 0) {
                    r.p++
                    when (h and 0x7F) {
                        0x0E -> name = name ?: r.text() // Content-Location
                        0x40 -> cid = r.text().trim('<', '>', '"') // Content-ID
                        else -> r.skipValue()
                    }
                } else {
                    val key = r.text().lowercase()
                    val value = r.text()
                    if (key == "content-id") cid = value.trim('<', '>', '"')
                    if (key == "content-location") name = name ?: value
                }
            }
            r.p = headersEnd
            parts += Part(type, name, charset, cid, r.bytes(dataLen))
        }
        return parts
    }

    // ------------------------------------------------------------------ encoder (used by tests & ack)

    /** Builds an M-NotifyResp.ind so the carrier knows the message was retrieved. */
    fun notifyResp(transactionId: String, retrieved: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0x80 or MESSAGE_TYPE); out.write(0x83)
        out.write(0x80 or TRANSACTION_ID); out.write(transactionId.toByteArray()); out.write(0)
        out.write(0x80 or MMS_VERSION); out.write(0x92) // 1.2
        out.write(0x80 or 0x15); out.write(if (retrieved) 0x81 else 0x83) // Status: retrieved / deferred
        return out.toByteArray()
    }
}
