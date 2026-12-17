package app.sift.sms.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import app.sift.sms.data.Message
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes a chat as an A4 PDF with Android's built-in PdfDocument (no library, works offline).
 * Received messages on the left, yours on the right, day separators, page numbers. MMS images: "[Photo]".
 */
object ChatPdf {
    private const val W = 595 // A4 in points
    private const val H = 842
    private const val M = 40f
    private const val GAP = 8f
    private const val PAD = 8f

    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = Color.rgb(25, 25, 30) }
    private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = Color.rgb(110, 110, 120) }
    private val head = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; color = Color.rgb(20, 20, 25); typeface = Typeface.DEFAULT_BOLD }
    private val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = Color.rgb(90, 90, 100) }
    private val dayPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.rgb(90, 90, 100); typeface = Typeface.DEFAULT_BOLD }
    private val inBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(236, 237, 242) }
    private val outBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(219, 228, 255) }
    private val rule = Paint().apply { color = Color.rgb(220, 220, 228); strokeWidth = 0.6f }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()

    /** Returns the number of pages written. [progress] gets 0..100. */
    fun write(
        context: Context, uri: Uri, title: String, address: String, messages: List<Message>,
        progress: (Int) -> Unit = {},
    ): Int {
        val msgs = messages.sortedBy { it.date }
        val doc = PdfDocument()
        val dayFmt = SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH)
        val timeFmt = SimpleDateFormat("h:mm a", Locale.ENGLISH)
        val contentW = W - 2 * M
        val bubbleMax = (contentW * 0.72f).toInt()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun finishPage() {
            val c = canvas ?: return
            val footer = "Page $pageNo · Exported from Sift SMS"
            c.drawText(footer, W - M - small.measureText(footer), H - 22f, small)
            page?.let { doc.finishPage(it) }
        }
        fun newPage() {
            finishPage()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            canvas = page!!.canvas
            y = M
        }
        fun ensure(h: Float) { if (canvas == null || y + h > H - 48f) newPage() }

        // Header
        newPage()
        val c0 = canvas!!
        c0.drawText(title.take(60), M, y + 16f, head); y += 24f
        if (address.isNotBlank() && address != title) { c0.drawText(address.take(80), M, y + 10f, sub); y += 14f }
        val range = if (msgs.isEmpty()) "No messages" else
            "${dayFmt.format(Date(msgs.first().date))} – ${dayFmt.format(Date(msgs.last().date))} · ${msgs.size} messages"
        c0.drawText(range, M, y + 10f, sub); y += 14f
        c0.drawText("Exported on ${dayFmt.format(Date())}", M, y + 10f, sub); y += 18f
        c0.drawLine(M, y, W - M, y, rule); y += 14f

        var lastDay = ""
        msgs.forEachIndexed { i, m ->
            if (i % 50 == 0) progress(i * 100 / msgs.size.coerceAtLeast(1))
            val day = dayFmt.format(Date(m.date))
            if (day != lastDay) {
                ensure(28f)
                val w = dayPaint.measureText(day)
                canvas!!.drawText(day, (W - w) / 2f, y + 12f, dayPaint)
                y += 22f
                lastDay = day
            }
            val text = buildString {
                if (m.isMms && m.imageUris.isNotEmpty()) append(if (m.imageUris.size == 1) "[Photo]" else "[${m.imageUris.size} photos]")
                if (m.body.isNotBlank()) { if (isNotEmpty()) append('\n'); append(m.body) }
                if (isEmpty()) append(if (m.isMms) "[MMS]" else "")
            }
            val textW = minOf(bubbleMax - (2 * PAD).toInt(), maxOf(body.measureText(text.lineSequence().maxByOrNull { it.length } ?: "").toInt() + 2, 60))
            val tl = layout(text, body, textW)
            val stamp = timeFmt.format(Date(m.date))
            val bubbleW = maxOf(tl.width.toFloat(), small.measureText(stamp)) + 2 * PAD
            val bubbleH = tl.height + 14f + 2 * PAD
            // Very long messages can be taller than a page: split them line by line.
            if (bubbleH > H - 48f - M) {
                drawLongMessage(text, stamp, m.incoming, bubbleMax, ::ensure, { canvas!! }, { y }, { y = it }, contentW)
                return@forEachIndexed
            }
            ensure(bubbleH + GAP)
            val x = if (m.incoming) M else W - M - bubbleW
            val c = canvas!!
            c.drawRoundRect(RectF(x, y, x + bubbleW, y + bubbleH), 9f, 9f, if (m.incoming) inBg else outBg)
            c.save(); c.translate(x + PAD, y + PAD); tl.draw(c); c.restore()
            c.drawText(stamp, x + bubbleW - PAD - small.measureText(stamp), y + bubbleH - PAD, small)
            y += bubbleH + GAP
        }
        finishPage()
        progress(100)
        context.contentResolver.openOutputStream(uri, "w")?.use { doc.writeTo(it) } ?: run { doc.close(); error("Can't write to that file") }
        doc.close()
        return pageNo
    }

    private fun drawLongMessage(
        text: String, stamp: String, incoming: Boolean, bubbleMax: Int,
        ensure: (Float) -> Unit, canvas: () -> Canvas, getY: () -> Float, setY: (Float) -> Unit, contentW: Float,
    ) {
        val tl = layout(text, body, bubbleMax - (2 * PAD).toInt())
        var line = 0
        while (line < tl.lineCount) {
            ensure(40f)
            val start = getY()
            val room = H - 48f - start - 2 * PAD - 14f
            var end = line
            while (end < tl.lineCount && tl.getLineBottom(end) - tl.getLineTop(line) <= room) end++
            if (end == line) end = line + 1
            val chunk = text.substring(tl.getLineStart(line), tl.getLineEnd(end - 1))
            val part = layout(chunk, body, bubbleMax - (2 * PAD).toInt())
            val last = end >= tl.lineCount
            val h = part.height + 2 * PAD + if (last) 14f else 0f
            val x = if (incoming) M else M + contentW - bubbleMax
            val c = canvas()
            c.drawRoundRect(RectF(x, start, x + bubbleMax, start + h), 9f, 9f, if (incoming) inBg else outBg)
            c.save(); c.translate(x + PAD, start + PAD); part.draw(c); c.restore()
            if (last) c.drawText(stamp, x + bubbleMax - PAD - small.measureText(stamp), start + h - PAD, small)
            setY(start + h + GAP)
            line = end
            if (!last) setY(H.toFloat()) // force a new page for the rest
        }
    }
}
