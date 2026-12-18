package app.sift.sms.ui.common

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sift.sms.classify.MessageClassifier
import app.sift.sms.classify.MessageClassifier.Category
import app.sift.sms.ui.theme.Credit
import app.sift.sms.ui.theme.Debit
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val avatarColors = listOf(
    Color(0xFF00897B), Color(0xFF5E35B1), Color(0xFFD81B60), Color(0xFF3949AB),
    Color(0xFFF4511E), Color(0xFF6D4C41), Color(0xFF039BE5), Color(0xFF7CB342),
)

@Composable
fun Avatar(label: String, modifier: Modifier = Modifier, size: Int = 44, photo: String? = null, color: String? = null) {
    val bitmap = photo?.let { rememberContactPhoto(it) }
    if (bitmap != null) {
        Image(bitmap, null, modifier.size(size.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        return
    }
    val letter = label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '#'
    // Brand colour from an RCS Business sender, else a stable colour from the name.
    val bg = color?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
        ?: avatarColors[(label.hashCode() and 0x7fffffff) % avatarColors.size]
    val wire = app.sift.sms.ui.theme.LocalWireframe.current
    if (wire || app.sift.sms.ui.theme.LocalGreyAvatars.current) {
        val fg = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
        val m = if (wire) modifier.size(size.dp).border(1.3.dp, fg, CircleShape)
        else modifier.size(size.dp).background(fg.copy(alpha = 0.16f), CircleShape)
        Box(m, contentAlignment = Alignment.Center) {
            Text(letter.toString(), color = fg, fontWeight = FontWeight.SemiBold, fontSize = (size / 2.4).sp)
        }
        return
    }
    Box(modifier.size(size.dp).background(bg, CircleShape), contentAlignment = Alignment.Center) {
        Text(letter.toString(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size / 2.4).sp)
    }
}

private val photoCache = LruCache<String, ImageBitmap>(120)

/** Loads a contact thumbnail off the main thread, cached in memory. */
@Composable
private fun rememberContactPhoto(uri: String): ImageBitmap? {
    val ctx = LocalContext.current
    val state = produceState(photoCache.get(uri), uri) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
        }?.also { photoCache.put(uri, it) }
    }
    return state.value
}

@Composable
fun CategoryChip(result: MessageClassifier.Result) {
    val (text, color) = when (result.category) {
        Category.OTP -> "OTP ${result.otp}" to MaterialTheme.colorScheme.primary
        Category.TRANSACTION -> {
            val m = result.money ?: return
            when (m.direction) {
                MessageClassifier.Direction.DEBIT -> "−₹${m.amount}" to Debit
                MessageClassifier.Direction.CREDIT -> "+₹${m.amount}" to Credit
                MessageClassifier.Direction.PENDING -> "↻ ₹${m.amount} in process" to Color(0xFF1E88E5)
                MessageClassifier.Direction.SCHEDULED -> "↻ ₹${m.amount} autopay" to Color(0xFF1E88E5)
                null -> "₹${m.amount}" to MaterialTheme.colorScheme.secondary
            }
        }
        Category.BILL -> (result.money?.let { "Bill ₹${it.amount}" } ?: "Bill") to Color(0xFFEF6C00)
        Category.TRAVEL -> "Travel" to Color(0xFF1565C0)
        else -> return
    }
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

fun formatTime(millis: Long, full: Boolean = false): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    val pattern = when {
        full && sameDay -> "h:mm a"
        full && sameYear -> "d MMM, h:mm a"
        full -> "d MMM yyyy, h:mm a"
        sameDay -> "h:mm a"
        sameYear -> "d MMM"
        else -> "d/M/yy"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
}

private val HighlightBg = Color(0xFFFFE53B)

/** Plain text with every match of [q] on a yellow background (search results). */
fun highlighted(text: String, q: String): AnnotatedString = buildAnnotatedString { appendHighlighted(text, q) }

/**
 * One-line excerpt that keeps the match near the start so it is never cut off on a narrow screen:
 * at most [before] characters of lead-in, snapped forward to a word start when one is close.
 */
fun excerpt(body: String, q: String, before: Int = 10): String {
    val flat = body.replace('\n', ' ').replace(Regex("\\s+"), " ")
    val i = flat.indexOf(q, ignoreCase = true)
    if (i <= before) return flat
    var start = i - before
    val sp = flat.indexOf(' ', start)
    if (sp in start until i) start = sp + 1
    return "…" + flat.substring(start)
}

private val URL = Regex("""(https?://\S+|www\.\S+|\b[a-z0-9-]+\.(?:in|com|co|me|ly|io|app|org|net)/\S*)""", RegexOption.IGNORE_CASE)

/**
 * Message text with tappable links and phone numbers, and optional search highlight.
 * [links] false (suspicious message): web links are struck through and numbers aren't tappable.
 */
fun richText(body: String, linkColor: Color, highlight: String? = null, links: Boolean = true): AnnotatedString = buildAnnotatedString {
    data class Hit(val start: Int, val text: String, val url: String?, val web: Boolean)
    val hits = mutableListOf<Hit>()
    for (m in URL.findAll(body)) {
        val raw = m.value.trimEnd('.', ',', ')')
        hits += Hit(m.range.first, raw, if (raw.startsWith("http", ignoreCase = true)) raw else "https://$raw", web = true)
    }
    for (p in app.sift.sms.classify.PhoneNumbers.find(body)) {
        if (hits.any { it.web && p.range.first < it.start + it.text.length && it.start <= p.range.last }) continue // part of a link
        hits += Hit(p.range.first, body.substring(p.range), "tel:${p.dial}", web = false)
    }
    hits.sortBy { it.start }
    var i = 0
    for (h in hits) {
        if (h.start < i) continue
        appendHighlighted(body.substring(i, h.start), highlight)
        when {
            links -> withLink(LinkAnnotation.Url(h.url!!, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)))) {
                append(h.text)
            }
            // Suspicious message: links shown plain and struck through so they can't be tapped by accident.
            h.web -> withStyle(SpanStyle(color = Color(0xFFE5533D), textDecoration = TextDecoration.LineThrough)) { append(h.text) }
            else -> appendHighlighted(h.text, highlight)
        }
        i = h.start + h.text.length
    }
    appendHighlighted(body.substring(i), highlight)
}

private fun AnnotatedString.Builder.appendHighlighted(text: String, q: String?) {
    if (q.isNullOrBlank()) { append(text); return }
    var i = 0
    while (true) {
        val j = text.indexOf(q, i, ignoreCase = true)
        if (j < 0) { append(text.substring(i)); return }
        append(text.substring(i, j))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = HighlightBg, color = Color.Black)) { append(text.substring(j, j + q.length)) }
        i = j + q.length
    }
}

/**
 * Thin line that shrinks from right to left until [startMs] + [durationMs]: used for Undo bars and fresh OTPs.
 * One animation per bar; it stops by itself when time runs out.
 */
@androidx.compose.runtime.Composable
fun TimeBar(
    startMs: Long, durationMs: Long, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
) {
    val left = { ((startMs + durationMs - System.currentTimeMillis()).toFloat() / durationMs).coerceIn(0f, 1f) }
    val frac = androidx.compose.runtime.remember(startMs, durationMs) { androidx.compose.animation.core.Animatable(left()) }
    androidx.compose.runtime.LaunchedEffect(startMs, durationMs) {
        val ms = (frac.value * durationMs).toInt()
        if (ms > 0) frac.animateTo(0f, androidx.compose.animation.core.tween(ms, easing = androidx.compose.animation.core.LinearEasing))
    }
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth().height(3.dp).background(color.copy(alpha = 0.18f))) {
        androidx.compose.foundation.layout.Box(
            androidx.compose.ui.Modifier.fillMaxWidth(frac.value).height(3.dp).background(color),
        )
    }
}
