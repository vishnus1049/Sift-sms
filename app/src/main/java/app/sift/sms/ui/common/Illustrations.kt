package app.sift.sms.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Recycling
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Soft, low-contrast pictures for empty screens. */
enum class Art(val icon: ImageVector) {
    BIN(Icons.Outlined.Recycling),
    ARCHIVE(Icons.Outlined.Inventory2),
    SPAM(Icons.Outlined.GppGood),
    STAR(Icons.Outlined.StarOutline),
    OTP(Icons.Outlined.Password),
    REMINDERS(Icons.Outlined.EventAvailable),
    SEARCH(Icons.Outlined.SearchOff),
    FINANCE(Icons.Outlined.AccountBalanceWallet),
    CHATS(Icons.Outlined.Forum),
}

@Composable
fun EmptyState(art: Art, title: String, subtitle: String? = null, modifier: Modifier = Modifier, compact: Boolean = false) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = if (compact) 16.dp else 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (art == Art.BIN) RecycleBinArt(if (compact) 150 else 210) else IconArt(art.icon, if (compact) 130 else 170)
        Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        subtitle?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 20.sp)
        }
    }
}

/** Two soft rings plus a few sparkles behind the picture. */
private fun DrawScope.backdrop(base: Color, accent: Color) {
    val c = center
    val r = size.minDimension / 2
    drawCircle(base.copy(alpha = 0.22f), r, c)
    drawCircle(base.copy(alpha = 0.32f), r * 0.74f, c)
    fun sparkle(at: Offset, s: Float, a: Float) {
        val p = Path().apply {
            moveTo(at.x, at.y - s); quadraticTo(at.x, at.y, at.x + s, at.y)
            quadraticTo(at.x, at.y, at.x, at.y + s); quadraticTo(at.x, at.y, at.x - s, at.y)
            quadraticTo(at.x, at.y, at.x, at.y - s); close()
        }
        drawPath(p, accent.copy(alpha = a))
    }
    sparkle(Offset(c.x + r * 0.78f, c.y - r * 0.62f), r * 0.09f, 0.55f)
    sparkle(Offset(c.x - r * 0.82f, c.y - r * 0.18f), r * 0.06f, 0.4f)
    sparkle(Offset(c.x + r * 0.66f, c.y + r * 0.7f), r * 0.05f, 0.35f)
    drawCircle(accent.copy(alpha = 0.3f), r * 0.025f, Offset(c.x - r * 0.55f, c.y + r * 0.78f))
    drawCircle(accent.copy(alpha = 0.3f), r * 0.03f, Offset(c.x - r * 0.35f, c.y - r * 0.9f))
}

@Composable
private fun IconArt(icon: ImageVector, size: Int) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { backdrop(scheme.primaryContainer, scheme.tertiary) }
        // A tilted card behind a straight one, like a little stack.
        Surface(
            shape = RoundedCornerShape(22.dp), color = scheme.secondaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.size((size * 0.46).dp).offset(x = (size * 0.07).dp, y = (-size * 0.04).dp).rotate(12f),
        ) {}
        Surface(
            shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerHighest,
            shadowElevation = 2.dp, modifier = Modifier.size((size * 0.46).dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size((size * 0.24).dp), tint = scheme.primary.copy(alpha = 0.85f))
            }
        }
    }
}

/** A see-through recycle bin with a lid and the recycling mark, Windows-style but gentle. */
@Composable
private fun RecycleBinArt(dim: Int) {
    val scheme = MaterialTheme.colorScheme
    val line = scheme.primary.copy(alpha = 0.55f)
    Box(Modifier.size(dim.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            backdrop(scheme.primaryContainer, scheme.tertiary)
            val w = this.size.minDimension
            val bodyTop = w * 0.36f
            val bodyBottom = w * 0.80f
            val topHalf = w * 0.24f
            val bottomHalf = w * 0.19f
            val cx = w / 2
            val body = Path().apply {
                moveTo(cx - topHalf, bodyTop)
                lineTo(cx + topHalf, bodyTop)
                lineTo(cx + bottomHalf, bodyBottom - 10f)
                quadraticTo(cx + bottomHalf - 2f, bodyBottom, cx + bottomHalf - 14f, bodyBottom)
                lineTo(cx - bottomHalf + 14f, bodyBottom)
                quadraticTo(cx - bottomHalf + 2f, bodyBottom, cx - bottomHalf, bodyBottom - 10f)
                close()
            }
            drawPath(
                body,
                Brush.verticalGradient(
                    listOf(scheme.primary.copy(alpha = 0.16f), scheme.primary.copy(alpha = 0.05f)),
                    startY = bodyTop, endY = bodyBottom,
                ),
            )
            drawPath(body, line, style = Stroke(width = w * 0.016f))
            // glass shine
            drawLine(Color.White.copy(alpha = 0.18f), Offset(cx - topHalf * 0.72f, bodyTop + w * 0.05f), Offset(cx - bottomHalf * 0.72f, bodyBottom - w * 0.06f), strokeWidth = w * 0.022f, cap = StrokeCap.Round)
            // ridges
            listOf(-0.42f, 0.42f).forEach { f ->
                drawLine(line.copy(alpha = 0.25f), Offset(cx + topHalf * f, bodyTop + w * 0.05f), Offset(cx + bottomHalf * f, bodyBottom - w * 0.05f), strokeWidth = w * 0.01f, cap = StrokeCap.Round)
            }
            // lid
            val lidW = topHalf * 2.25f
            drawRoundRect(
                scheme.surfaceContainerHighest, Offset(cx - lidW / 2, bodyTop - w * 0.075f), Size(lidW, w * 0.065f), CornerRadius(w * 0.03f),
            )
            drawRoundRect(line, Offset(cx - lidW / 2, bodyTop - w * 0.075f), Size(lidW, w * 0.065f), CornerRadius(w * 0.03f), style = Stroke(width = w * 0.014f))
            // handle
            drawRoundRect(line, Offset(cx - w * 0.06f, bodyTop - w * 0.115f), Size(w * 0.12f, w * 0.05f), CornerRadius(w * 0.02f), style = Stroke(width = w * 0.014f))
        }
        Icon(
            Icons.Outlined.Recycling, null,
            Modifier.size((dim * 0.2).dp).offset(y = (dim * 0.075).dp),
            tint = scheme.primary.copy(alpha = 0.8f),
        )
    }
}
