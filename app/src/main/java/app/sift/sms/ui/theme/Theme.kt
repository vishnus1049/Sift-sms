package app.sift.sms.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Teal = Color(0xFF0F6E5C)

private val Light = lightColorScheme(
    primary = Teal,
    primaryContainer = Color(0xFFCDEDE4),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635C),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FD8C1),
    primaryContainer = Color(0xFF005142),
    onPrimaryContainer = Color(0xFFCDEDE4),
    secondary = Color(0xFFB1CCC3),
)

val Debit = Color(0xFFC62828)
val Credit = Color(0xFF2E7D32)

@Composable
fun SiftTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
