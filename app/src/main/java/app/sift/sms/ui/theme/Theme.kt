package app.sift.sms.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Brand fallback (Android 8–11). Android 12+ uses the wallpaper's Material You colours.
private val Light = lightColorScheme(
    primary = Color(0xFF006B5A), onPrimary = Color.White,
    primaryContainer = Color(0xFF9FF2DB), onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4B635C), secondaryContainer = Color(0xFFCDE8DF), onSecondaryContainer = Color(0xFF07201A),
    tertiary = Color(0xFF426278), tertiaryContainer = Color(0xFFC8E6FF),
    surface = Color(0xFFF5FBF8), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF5F2),
    surfaceContainer = Color(0xFFE9EFEC), surfaceContainerHigh = Color(0xFFE3EAE6), surfaceContainerHighest = Color(0xFFDEE4E1),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF83D5BF), onPrimary = Color(0xFF00382E),
    primaryContainer = Color(0xFF005143), onPrimaryContainer = Color(0xFF9FF2DB),
    secondary = Color(0xFFB2CCC3), secondaryContainer = Color(0xFF344C45), onSecondaryContainer = Color(0xFFCDE8DF),
    tertiary = Color(0xFFAACBE4), tertiaryContainer = Color(0xFF294A5F),
    surface = Color(0xFF0F1513), surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF171D1B),
    surfaceContainer = Color(0xFF1B211F), surfaceContainerHigh = Color(0xFF252B29), surfaceContainerHighest = Color(0xFF303634),
)

val Debit = Color(0xFFC62828)
val Credit = Color(0xFF2E7D32)

private val SiftShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private fun typography(): Typography {
    val t = Typography()
    return t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.SemiBold),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun SiftTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, shapes = SiftShapes, typography = typography(), content = content)
}
