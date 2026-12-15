package app.sift.sms.ui.theme

import app.sift.sms.ui.common.LocalListDensity
import app.sift.sms.ui.common.ListDensity
import androidx.compose.runtime.CompositionLocalProvider
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
import app.sift.sms.data.Prefs

val Debit = Color(0xFFE5533D)
val Credit = Color(0xFF2E9E5B)
val UnreadDot = Color(0xFFE5737A)

/** One accent palette per theme; surfaces are shared neutrals with a light tint. */
private data class Palette(
    val pL: Long, val onPL: Long, val cL: Long, val onCL: Long,
    val pD: Long, val onPD: Long, val cD: Long, val onCD: Long,
    val tintD: Long, val tintL: Long,
)

private val PALETTES = mapOf(
    "MIDNIGHT" to Palette(0xFF3F51B5, 0xFFFFFFFF, 0xFFDDE1FF, 0xFF0F1A5C, 0xFF7C8CE0, 0xFFFFFFFF, 0xFF2B3166, 0xFFDDE1FF, 0xFF1E2348, 0xFF3F51B5),
    "TEAL" to Palette(0xFF006B5A, 0xFFFFFFFF, 0xFF9FF2DB, 0xFF00201A, 0xFF4FB99F, 0xFF00201A, 0xFF005143, 0xFF9FF2DB, 0xFF0F6E5C, 0xFF006B5A),
    "SUNSET" to Palette(0xFFB33C14, 0xFFFFFFFF, 0xFFFFDBD0, 0xFF3A0B00, 0xFFF2794E, 0xFF2B0A00, 0xFF6E2509, 0xFFFFDBD0, 0xFFF25C2E, 0xFFB33C14),
    "OCEAN" to Palette(0xFF1565C0, 0xFFFFFFFF, 0xFFD3E4FF, 0xFF001C3A, 0xFF5E9BE8, 0xFFFFFFFF, 0xFF0D3E78, 0xFFD3E4FF, 0xFF1565C0, 0xFF1565C0),
    "MINT" to Palette(0xFF2E7D64, 0xFFFFFFFF, 0xFFC6F0E0, 0xFF00201A, 0xFF7FD8BF, 0xFF00382E, 0xFF1F5B4B, 0xFFC6F0E0, 0xFF2E7D64, 0xFF2E7D64),
    "ROSE" to Palette(0xFF8E3FC7, 0xFFFFFFFF, 0xFFF3DAFF, 0xFF2E004E, 0xFFC77DEB, 0xFF2E004E, 0xFF5B2585, 0xFFF3DAFF, 0xFF4A1D6E, 0xFF8E3FC7),
    "APRICOT" to Palette(0xFFB35C00, 0xFFFFFFFF, 0xFFFFDCBE, 0xFF3A1A00, 0xFFFFA14D, 0xFF2E1500, 0xFF6E3800, 0xFFFFDCBE, 0xFF7A3E00, 0xFFB35C00),
    "ROSY" to Palette(0xFFC2185B, 0xFFFFFFFF, 0xFFFFD9E2, 0xFF3E0020, 0xFFFF7AA2, 0xFF3E0020, 0xFF7E1440, 0xFFFFD9E2, 0xFF6E1036, 0xFFC2185B),
    "GRAPHITE" to Palette(0xFF4C6A00, 0xFFFFFFFF, 0xFFD7F28F, 0xFF151F00, 0xFFB8E836, 0xFF1C1C1E, 0xFF3A4A10, 0xFFD7F28F, 0xFF3A3A3C, 0xFF4C6A00),
)

private fun mix(base: Long, tint: Long, amount: Float): Color {
    val b = Color(base); val t = Color(tint)
    return Color(
        red = b.red + (t.red - b.red) * amount,
        green = b.green + (t.green - b.green) * amount,
        blue = b.blue + (t.blue - b.blue) * amount,
    )
}

private fun scheme(name: String, dark: Boolean): ColorScheme {
    val p = PALETTES[name] ?: PALETTES.getValue("MIDNIGHT")
    return if (dark) {
        val t = p.tintD
        darkColorScheme(
            primary = Color(p.pD), onPrimary = Color(p.onPD),
            primaryContainer = Color(p.cD), onPrimaryContainer = Color(p.onCD),
            secondary = Color(p.pD), onSecondary = Color(p.onPD),
            secondaryContainer = Color(p.cD), onSecondaryContainer = Color(p.onCD),
            tertiary = Color(p.pD), tertiaryContainer = Color(p.cD), onTertiaryContainer = Color(p.onCD),
            background = Color(0xFF000000), surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = mix(0xFF0E0E10, t, 0.10f),
            surfaceContainer = mix(0xFF161618, t, 0.14f),
            surfaceContainerHigh = mix(0xFF1F1F22, t, 0.16f),
            surfaceContainerHighest = mix(0xFF29292D, t, 0.18f),
            surfaceVariant = mix(0xFF29292D, t, 0.18f),
            onSurface = Color(0xFFECECF1), onSurfaceVariant = Color(0xFFB4B6C2),
            outline = Color(0xFF6E7080), outlineVariant = Color(0xFF34353D),
        )
    } else {
        val t = p.tintL
        lightColorScheme(
            primary = Color(p.pL), onPrimary = Color(p.onPL),
            primaryContainer = Color(p.cL), onPrimaryContainer = Color(p.onCL),
            secondary = Color(p.pL), onSecondary = Color(p.onPL),
            secondaryContainer = Color(p.cL), onSecondaryContainer = Color(p.onCL),
            tertiary = Color(p.pL), tertiaryContainer = Color(p.cL), onTertiaryContainer = Color(p.onCL),
            background = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = mix(0xFFF6F6F8, t, 0.03f),
            surfaceContainer = mix(0xFFF0F0F3, t, 0.05f),
            surfaceContainerHigh = mix(0xFFEAEAEE, t, 0.06f),
            surfaceContainerHighest = mix(0xFFE4E4E9, t, 0.07f),
            surfaceVariant = mix(0xFFE4E4E9, t, 0.07f),
            onSurface = Color(0xFF1A1B20), onSurfaceVariant = Color(0xFF5B5D6B),
            outline = Color(0xFF8A8C99), outlineVariant = Color(0xFFD6D7DE),
        )
    }
}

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
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

val THEME_LABELS = linkedMapOf(
    "SYSTEM" to "Material You",
    "MIDNIGHT" to "Midnight", "TEAL" to "Teal Turquoise", "OCEAN" to "Ocean Blue", "MINT" to "Mint",
    "ROSE" to "Rose Quartz", "APRICOT" to "Apricot Orange", "SUNSET" to "Sunset", "ROSY" to "Rosy Red", "GRAPHITE" to "Graphite Lime",
)

/** Two-colour gradient shown in the theme picker. */
val THEME_SWATCHES: Map<String, List<Color>> = mapOf(
    "SYSTEM" to listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335)),
    "MIDNIGHT" to listOf(Color(0xFF05060C), Color(0xFF2B3166)),
    "TEAL" to listOf(Color(0xFFA6C24F), Color(0xFF00897B)),
    "OCEAN" to listOf(Color(0xFF42A5F5), Color(0xFF0D47A1)),
    "MINT" to listOf(Color(0xFFB2F2DC), Color(0xFF2E7D64)),
    "ROSE" to listOf(Color(0xFF7C4DFF), Color(0xFFD94FA0)),
    "APRICOT" to listOf(Color(0xFFFDD835), Color(0xFFFF6D00)),
    "SUNSET" to listOf(Color(0xFFFF8A65), Color(0xFFD84315)),
    "ROSY" to listOf(Color(0xFFFF2E93), Color(0xFFC62828)),
    "GRAPHITE" to listOf(Color(0xFF2C2C2E), Color(0xFFB8E836)),
)

@Composable
fun isDark(prefs: Prefs): Boolean = when (prefs.darkMode) {
    "LIGHT" -> false
    "DARK" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun SiftTheme(prefs: Prefs = Prefs(), content: @Composable () -> Unit) {
    val dark = isDark(prefs)
    val ctx = LocalContext.current
    val scheme = if (prefs.theme == "SYSTEM" && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else scheme(if (prefs.theme == "SYSTEM") "MIDNIGHT" else prefs.theme, dark)
    MaterialTheme(colorScheme = scheme, shapes = SiftShapes, typography = typography()) {
        CompositionLocalProvider(LocalListDensity provides ListDensity.of(prefs.density), content = content)
    }
}
