package app.sift.sms.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Base64
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * Backup & restore in the "SMS Backup & Restore" XML format, so files are interchangeable
 * with that app and with other SMS apps that read it. Includes SMS and MMS (text + images).
 */
class Backup(private val context: Context) {
    private val cr get() = context.contentResolver

    data class Progress(val done: Int, val total: Int)
    data class Result(val sms: Int, val mms: Int, val skipped: Int)

    private val readable = SimpleDateFormat("d MMM yyyy h:mm:ss a", Locale.ENGLISH)

    private fun count(uri: Uri): Int = cr.query(uri, arrayOf("_id"), null, null, null)?.use { it.count } ?: 0

    class WrongPassword : Exception("Wrong password")

    /** True if the file is a password-protected Sift backup (needs a password to restore). */
    suspend fun isEncrypted(source: Uri): Boolean = withContext(Dispatchers.IO) {
        cr.openInputStream(source)?.use { i -> val h = ByteArray(MAGIC.size); i.read(h) == MAGIC.size && h.contentEquals(MAGIC) } ?: false
    }

    suspend fun export(target: Uri, password: CharArray? = null, onProgress: (Progress) -> Unit): Result = withContext(Dispatchers.IO) {
        val smsTotal = count(Telephony.Sms.CONTENT_URI)
        val mmsTotal = count(Telephony.Mms.CONTENT_URI)
        val total = smsTotal + mmsTotal
        var done = 0
        var smsCount = 0
        var mmsCount = 0
        val raw = cr.openOutputStream(target, "wt") ?: error("Can't open file")
        // Encrypted: "SIFTENC1" + salt + IV, then the same XML sealed with AES-256-GCM (key from the password).
        val out = BufferedOutputStream(if (password != null) encryptingStream(raw, password) else raw)
        out.use { os ->
            val x = Xml.newSerializer()
            x.setOutput(os, "UTF-8")
            x.startDocument("UTF-8", true)
            x.startTag(null, "smses")
            x.attribute(null, "count", total.toString())
            x.attribute(null, "backup_set", UUID.randomUUID().toString())
            x.attribute(null, "backup_date", System.currentTimeMillis().toString())
            x.attribute(null, "type", "full")

            cr.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(
                    Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT, Telephony.Sms.TYPE,
                    Telephony.Sms.BODY, Telephony.Sms.READ, Telephony.Sms.STATUS, Telephony.Sms.SUBSCRIPTION_ID,
                ),
                null, null, "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    coroutineContext.ensureActive()
                    x.startTag(null, "sms")
                    x.attribute(null, "protocol", "0")
                    x.attribute(null, "address", c.getString(0).orEmpty())
                    x.attribute(null, "date", c.getLong(1).toString())
                    x.attribute(null, "type", c.getInt(3).toString())
                    x.attribute(null, "subject", "null")
                    x.attribute(null, "body", clean(c.getString(4).orEmpty()))
                    x.attribute(null, "toa", "null")
                    x.attribute(null, "sc_toa", "null")
                    x.attribute(null, "service_center", "null")
                    x.attribute(null, "read", c.getInt(5).toString())
                    x.attribute(null, "status", c.getInt(6).toString())
                    x.attribute(null, "locked", "0")
                    x.attribute(null, "date_sent", c.getLong(2).toString())
                    x.attribute(null, "sub_id", c.getInt(7).toString())
                    x.attribute(null, "readable_date", readable.format(Date(c.getLong(1))))
                    x.attribute(null, "contact_name", "(Unknown)")
                    x.endTag(null, "sms")
                    smsCount++
                    if (++done % 200 == 0) onProgress(Progress(done, total))
                }
            }

            cr.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(
                    Telephony.Mms._ID, Telephony.Mms.DATE, Telephony.Mms.DATE_SENT, Telephony.Mms.MESSAGE_BOX,
                    Telephony.Mms.READ, Telephony.Mms.MESSAGE_TYPE, Telephony.Mms.CONTENT_TYPE, Telephony.Mms.SUBJECT,
                    Telephony.Mms.MESSAGE_ID, Telephony.Mms.SUBSCRIPTION_ID,
                ),
                null, null, "${Telephony.Mms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    coroutineContext.ensureActive()
                    val id = c.getLong(0)
                    val addrs = cr.query(Uri.parse("content://mms/$id/addr"), arrayOf("address", "type", "charset"), null, null, null)
                        ?.use { a -> buildList { while (a.moveToNext()) add(Triple(a.getString(0).orEmpty(), a.getInt(1), a.getInt(2))) } }.orEmpty()
                    val from = addrs.firstOrNull { it.second == 137 }?.first
                    val others = addrs.filter { it.second != 137 }.map { it.first }.filter { it.isNotBlank() && it != "insert-address-token" }
                    val address = if (c.getInt(3) == Telephony.Mms.MESSAGE_BOX_INBOX) from.orEmpty() else others.joinToString("~")
                    x.startTag(null, "mms")
                    x.attribute(null, "date", (c.getLong(1) * 1000).toString())
                    x.attribute(null, "date_sent", c.getLong(2).toString())
                    x.attribute(null, "msg_box", c.getInt(3).toString())
                    x.attribute(null, "read", c.getInt(4).toString())
                    x.attribute(null, "m_type", c.getInt(5).toString())
                    x.attribute(null, "ct_t", c.getString(6) ?: "application/vnd.wap.multipart.related")
                    x.attribute(null, "sub", c.getString(7) ?: "null")
                    x.attribute(null, "m_id", c.getString(8) ?: "null")
                    x.attribute(null, "sub_id", c.getInt(9).toString())
                    x.attribute(null, "address", address)
                    x.attribute(null, "readable_date", readable.format(Date(c.getLong(1) * 1000)))
                    x.attribute(null, "contact_name", "(Unknown)")
                    x.startTag(null, "parts")
                    cr.query(Uri.parse("content://mms/part"), arrayOf("_id", "seq", "ct", "name", "chset", "cl", "cid", "text"), "mid = ?", arrayOf(id.toString()), "seq ASC")
                        ?.use { p ->
                            while (p.moveToNext()) {
                                val ct = p.getString(2).orEmpty()
                                x.startTag(null, "part")
                                x.attribute(null, "seq", p.getInt(1).toString())
                                x.attribute(null, "ct", ct)
                                x.attribute(null, "name", p.getString(3) ?: "null")
                                x.attribute(null, "chset", p.getString(4) ?: "null")
                                x.attribute(null, "cl", p.getString(5) ?: "null")
                                x.attribute(null, "cid", p.getString(6) ?: "null")
                                val text = p.getString(7)
                                if (text != null) x.attribute(null, "text", clean(text))
                                else if (!ct.startsWith("text/") && ct != "application/smil") {
                                    val data = runCatching {
                                        cr.openInputStream(Uri.parse("content://mms/part/${p.getLong(0)}"))?.use { it.readBytes() }
                                    }.getOrNull()
                                    if (data != null) x.attribute(null, "data", Base64.encodeToString(data, Base64.NO_WRAP))
                                }
                                x.endTag(null, "part")
                            }
                        }
                    x.endTag(null, "parts")
                    x.startTag(null, "addrs")
                    addrs.forEach { (a, t, cs) ->
                        x.startTag(null, "addr")
                        x.attribute(null, "address", a); x.attribute(null, "type", t.toString()); x.attribute(null, "charset", cs.toString())
                        x.endTag(null, "addr")
                    }
                    x.endTag(null, "addrs")
                    x.endTag(null, "mms")
                    mmsCount++
                    if (++done % 20 == 0) onProgress(Progress(done, total))
                }
            }
            x.endTag(null, "smses")
            x.endDocument()
        }
        onProgress(Progress(total, total))
        Result(smsCount, mmsCount, 0)
    }

    // ------------------------------------------------------------ encryption (AES-256-GCM, PBKDF2)

    private fun key(password: CharArray, salt: ByteArray): javax.crypto.spec.SecretKeySpec {
        val spec = javax.crypto.spec.PBEKeySpec(password, salt, KDF_ROUNDS, 256)
        val bytes = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return javax.crypto.spec.SecretKeySpec(bytes, "AES")
    }

    private fun encryptingStream(raw: java.io.OutputStream, password: CharArray): java.io.OutputStream {
        val rnd = java.security.SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, key(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
        raw.write(MAGIC); raw.write(salt); raw.write(iv)
        return javax.crypto.CipherOutputStream(raw, c)
    }

    /** Plain XML passes through; an encrypted backup is unlocked with [password] (whole file checked first). */
    private fun openPlain(input: java.io.InputStream, password: CharArray?): java.io.InputStream {
        val b = java.io.BufferedInputStream(input)
        b.mark(MAGIC.size)
        val head = ByteArray(MAGIC.size)
        val n = b.read(head)
        if (n != MAGIC.size || !head.contentEquals(MAGIC)) { b.reset(); return b }
        if (password == null) throw WrongPassword()
        val salt = ByteArray(16); val iv = ByteArray(12)
        java.io.DataInputStream(b).apply { readFully(salt); readFully(iv) }
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.DECRYPT_MODE, key(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
        // Decrypt fully before restoring anything, so a wrong password inserts nothing.
        val plain = try { c.doFinal(b.readBytes()) } catch (e: javax.crypto.AEADBadTagException) { throw WrongPassword() }
        return java.io.ByteArrayInputStream(plain)
    }

    // ------------------------------------------------------------ CSV export (read-only, for Excel/Sheets)

    suspend fun exportCsv(target: Uri, contactName: (String) -> String?, onProgress: (Progress) -> Unit): Int = withContext(Dispatchers.IO) {
        val total = count(Telephony.Sms.CONTENT_URI)
        var done = 0
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)
        val time = SimpleDateFormat("HH:mm:ss", Locale.ENGLISH)
        fun q(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
        (cr.openOutputStream(target, "wt") ?: error("Can't open file")).bufferedWriter(Charsets.UTF_8).use { w ->
            w.write("\uFEFF") // so Excel opens it as UTF-8
            w.write("Date,Time,Direction,Number,Contact,Message\r\n")
            cr.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.BODY),
                null, null, "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    coroutineContext.ensureActive()
                    val addr = c.getString(0).orEmpty()
                    val d = Date(c.getLong(1))
                    val dir = if (c.getInt(2) == Telephony.Sms.MESSAGE_TYPE_INBOX) "Received" else "Sent"
                    w.write(listOf(day.format(d), time.format(d), dir, addr, contactName(addr).orEmpty(), c.getString(3).orEmpty()).joinToString(",") { q(it) })
                    w.write("\r\n")
                    if (++done % 200 == 0) onProgress(Progress(done, total))
                }
            }
        }
        onProgress(Progress(total, total))
        done
    }

    /** XML 1.0 can't carry some control characters; drop them. */
    private fun clean(s: String) = s.filter { it == '\n' || it == '\r' || it == '\t' || it >= ' ' }

    suspend fun import(source: Uri, password: CharArray? = null, onProgress: (Progress) -> Unit): Result = withContext(Dispatchers.IO) {
        // Existing messages, to skip duplicates when a backup is restored twice.
        val existingSms = HashSet<String>()
        cr.query(Telephony.Sms.CONTENT_URI, arrayOf(Telephony.Sms.DATE, Telephony.Sms.BODY), null, null, null)?.use { c ->
            while (c.moveToNext()) existingSms += "${c.getLong(0)}|${c.getString(1).orEmpty().hashCode()}"
        }
        val existingMms = HashSet<String>()
        cr.query(Telephony.Mms.CONTENT_URI, arrayOf(Telephony.Mms.DATE, Telephony.Mms.MESSAGE_BOX), null, null, null)?.use { c ->
            while (c.moveToNext()) existingMms += "${c.getLong(0)}|${c.getInt(1)}"
        }

        var sms = 0
        var mms = 0
        var skipped = 0
        var total = 0
        (cr.openInputStream(source) ?: error("Can't open file")).let { openPlain(it, password) }.use { input ->
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(input, null)
            var mmsValues: ContentValues? = null
            var mmsAddress = ""
            val parts = mutableListOf<Map<String, String>>()
            val addrs = mutableListOf<Map<String, String>>()
            fun attrs(): Map<String, String> = (0 until p.attributeCount).associate { p.getAttributeName(it) to p.getAttributeValue(it) }
            fun String?.real(): String? = this?.takeIf { it != "null" && it.isNotEmpty() }

            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                coroutineContext.ensureActive()
                if (ev == XmlPullParser.START_TAG) when (p.name) {
                    "smses" -> total = p.getAttributeValue(null, "count")?.toIntOrNull() ?: 0
                    "sms" -> {
                        val a = attrs()
                        val date = a["date"]?.toLongOrNull() ?: 0L
                        val body = a["body"].orEmpty()
                        if ("$date|${body.hashCode()}" in existingSms) skipped++ else {
                            val v = ContentValues().apply {
                                put(Telephony.Sms.ADDRESS, a["address"].orEmpty())
                                put(Telephony.Sms.BODY, body)
                                put(Telephony.Sms.DATE, date)
                                a["date_sent"]?.toLongOrNull()?.let { put(Telephony.Sms.DATE_SENT, it) }
                                put(Telephony.Sms.TYPE, a["type"]?.toIntOrNull() ?: Telephony.Sms.MESSAGE_TYPE_INBOX)
                                put(Telephony.Sms.READ, a["read"]?.toIntOrNull() ?: 1)
                                put(Telephony.Sms.SEEN, 1)
                                a["status"]?.toIntOrNull()?.let { put(Telephony.Sms.STATUS, it) }
                            }
                            val u = runCatching { cr.insert(Telephony.Sms.CONTENT_URI, v) }.getOrNull()
                            if (u != null) {
                                sms++
                                // Some phones (e.g. Vivo) replace the date with "now" on insert: restore it.
                                val stored = cr.query(u, arrayOf(Telephony.Sms.DATE), null, null, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                                if (stored != null && stored != date) runCatching {
                                    cr.update(u, ContentValues().apply { put(Telephony.Sms.DATE, date) }, null, null)
                                }
                            } else skipped++
                        }
                        if ((sms + mms + skipped) % 200 == 0) onProgress(Progress(sms + mms + skipped, total))
                    }
                    "mms" -> {
                        val a = attrs()
                        parts.clear(); addrs.clear()
                        mmsAddress = a["address"].orEmpty()
                        val dateSec = (a["date"]?.toLongOrNull() ?: 0L) / 1000
                        val box = a["msg_box"]?.toIntOrNull() ?: Telephony.Mms.MESSAGE_BOX_INBOX
                        mmsValues = if ("$dateSec|$box" in existingMms) null else ContentValues().apply {
                            put(Telephony.Mms.DATE, dateSec)
                            a["date_sent"]?.toLongOrNull()?.let { put(Telephony.Mms.DATE_SENT, it) }
                            put(Telephony.Mms.MESSAGE_BOX, box)
                            put(Telephony.Mms.READ, a["read"]?.toIntOrNull() ?: 1)
                            put(Telephony.Mms.SEEN, 1)
                            put(Telephony.Mms.MESSAGE_TYPE, a["m_type"]?.toIntOrNull() ?: if (box == 1) 132 else 128)
                            put(Telephony.Mms.CONTENT_TYPE, a["ct_t"].real() ?: "application/vnd.wap.multipart.related")
                            a["sub"].real()?.let { put(Telephony.Mms.SUBJECT, it) }
                            a["m_id"].real()?.let { put(Telephony.Mms.MESSAGE_ID, it) }
                        }
                    }
                    "part" -> if (mmsValues != null) parts += attrs()
                    "addr" -> if (mmsValues != null) addrs += attrs()
                } else if (ev == XmlPullParser.END_TAG && p.name == "mms") {
                    val v = mmsValues
                    if (v == null) skipped++ else if (insertMms(v, mmsAddress, parts, addrs)) mms++ else skipped++
                    mmsValues = null
                    if ((sms + mms + skipped) % 20 == 0) onProgress(Progress(sms + mms + skipped, total))
                }
                ev = p.next()
            }
        }
        onProgress(Progress(sms + mms + skipped, total))
        Result(sms, mms, skipped)
    }

    private fun insertMms(v: ContentValues, address: String, parts: List<Map<String, String>>, addrs: List<Map<String, String>>): Boolean = runCatching {
        val recipients = address.split("~").map { it.trim() }.filter { it.isNotEmpty() }.toSet().ifEmpty { setOf("Unknown") }
        v.put(Telephony.Mms.THREAD_ID, Telephony.Threads.getOrCreateThreadId(context, recipients))
        val uri = cr.insert(Telephony.Mms.CONTENT_URI, v) ?: return false
        val id = uri.lastPathSegment ?: return false
        addrs.forEach { a ->
            cr.insert(Uri.parse("content://mms/$id/addr"), ContentValues().apply {
                put("address", a["address"].orEmpty()); put("type", a["type"]?.toIntOrNull() ?: 137); put("charset", a["charset"]?.toIntOrNull() ?: 106)
            })
        }
        parts.forEach { pa ->
            val pv = ContentValues().apply {
                put("mid", id)
                pa["seq"]?.toIntOrNull()?.let { put("seq", it) }
                put("ct", pa["ct"].orEmpty())
                pa["name"]?.takeIf { it != "null" }?.let { put("name", it) }
                pa["chset"]?.toIntOrNull()?.let { put("chset", it) }
                pa["cl"]?.takeIf { it != "null" }?.let { put("cl", it) }
                pa["cid"]?.takeIf { it != "null" }?.let { put("cid", it) }
                pa["text"]?.let { put("text", it) }
            }
            val partUri = cr.insert(Uri.parse("content://mms/$id/part"), pv)
            val data = pa["data"]
            if (partUri != null && data != null) cr.openOutputStream(partUri)?.use { it.write(Base64.decode(data, Base64.DEFAULT)) }
        }
        true
    }.getOrDefault(false)
}

private val MAGIC = "SIFTENC1".toByteArray(Charsets.US_ASCII)
private const val KDF_ROUNDS = 120_000
