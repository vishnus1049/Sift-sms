package app.sift.sms.data

import android.content.Context
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.MessageClassifier.Tab
import app.sift.sms.classify.ScamDetector
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Last inbox list, kept in the app's private cache folder so Sift opens instantly
 * and refreshes in the background. Never leaves the phone and isn't in backups.
 */
class InboxCache(context: Context) {
    private val file = File(context.cacheDir, "inbox-v1.json")

    fun save(conversations: List<Conversation>, otps: List<OtpItem>) {
        runCatching {
            val conv = JSONArray()
            for (c in conversations) conv.put(
                JSONObject()
                    .put("t", c.threadId).put("a", c.address).put("n", c.name ?: "").put("s", c.snippet)
                    .put("d", c.date).put("u", c.unread).put("tab", c.tab.name).put("b", c.blocked)
                    .put("p", c.pinned).put("ar", c.archived).put("ph", c.photo ?: ""),
            )
            val otp = JSONArray()
            for (o in otps.take(60)) otp.put(
                JSONObject().put("m", o.messageId).put("t", o.threadId).put("a", o.address).put("ti", o.title)
                    .put("o", o.otp).put("b", o.body).put("d", o.date),
            )
            val tmp = File(file.path + ".tmp")
            tmp.writeText(JSONObject().put("c", conv).put("o", otp).toString())
            tmp.renameTo(file)
        }
    }

    fun load(scamGuard: Boolean): Pair<List<Conversation>, List<OtpItem>>? = runCatching {
        if (!file.exists()) return null
        val root = JSONObject(file.readText())
        val conv = root.getJSONArray("c")
        val list = ArrayList<Conversation>(conv.length())
        for (i in 0 until conv.length()) {
            val j = conv.getJSONObject(i)
            val address = j.getString("a")
            val snippet = j.getString("s")
            val name = j.optString("n").ifEmpty { null }
            val sender = MessageClassifier.parseSender(address.substringBefore(","))
            list += Conversation(
                threadId = j.getLong("t"), address = address, name = name, snippet = snippet,
                date = j.getLong("d"), unread = j.getInt("u"),
                tab = runCatching { Tab.valueOf(j.getString("tab")) }.getOrDefault(Tab.PERSONAL),
                sender = sender, result = MessageClassifier.classify(sender, snippet),
                blocked = j.getBoolean("b"), pinned = j.getBoolean("p"), archived = j.getBoolean("ar"),
                scam = if (scamGuard) ScamDetector.check(sender, snippet, isContact = name != null) else null,
                photo = j.optString("ph").ifEmpty { null },
            )
        }
        val o = root.getJSONArray("o")
        val otps = (0 until o.length()).map { i ->
            val j = o.getJSONObject(i)
            OtpItem(j.getLong("m"), j.getLong("t"), j.getString("a"), j.getString("ti"), j.getString("o"), j.getString("b"), j.getLong("d"))
        }
        list to otps
    }.getOrNull()

    fun clear() { file.delete() }
}
