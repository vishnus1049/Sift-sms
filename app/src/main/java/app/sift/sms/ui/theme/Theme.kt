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

/** One palette per app icon (same keys as AppIcon). tint 0 = pure neutral surfaces (Snow, Mono). */
private val PALETTES = mapOf(
    "MIDNIGHT" to Palette(0xFF3F51B5, 0xFFFFFFFF, 0xFFDDE1FF, 0xFF0F1A5C, 0xFF7C8CE0, 0xFFFFFFFF, 0xFF2B3166, 0xFFDDE1FF, 0xFF1E2348, 0xFF3F51B5),
    "OCEAN" to Palette(0xFF1565C0, 0xFFFFFFFF, 0xFFD3E4FF, 0xFF001C3A, 0xFF5E9BE8, 0xFFFFFFFF, 0xFF0D3E78, 0xFFD3E4FF, 0xFF1565C0, 0xFF1565C0),
    "MINT" to Palette(0xFF2E7D64, 0xFFFFFFFF, 0xFFC6F0E0, 0xFF00201A, 0xFF7FD8BF, 0xFF00382E, 0xFF1F5B4B, 0xFFC6F0E0, 0xFF2E7D64, 0xFF2E7D64),
    "LAVENDER" to Palette(0xFF5B3FD6, 0xFFFFFFFF, 0xFFE6DEFF, 0xFF1B0063, 0xFFB4A2FF, 0xFF2A0F80, 0xFF3F2A99, 0xFFE6DEFF, 0xFF3A2A7A, 0xFF5B3FD6),
    "GOLD" to Palette(0xFF8A6100, 0xFFFFFFFF, 0xFFFFDEA6, 0xFF2B1D00, 0xFFE8B04A, 0xFF2B1D00, 0xFF5C4300, 0xFFFFDEA6, 0xFF7A5A1E, 0xFF8A6100),
    "ROSE" to Palette(0xFFC2255C, 0xFFFFFFFF, 0xFFFFD9E2, 0xFF3E0020, 0xFFFF8FB0, 0xFF4A0024, 0xFF7E1440, 0xFFFFD9E2, 0xFF6E1036, 0xFFD6336C),
    "PEACH" to Palette(0xFFB84A0A, 0xFFFFFFFF, 0xFFFFDBC8, 0xFF381300, 0xFFFF9A5C, 0xFF3A1500, 0xFF783200, 0xFFFFDBC8, 0xFF7A3510, 0xFFF26B1D),
    "PLUM" to Palette(0xFF9B2F6A, 0xFFFFFFFF, 0xFFFFD8EA, 0xFF3B0022, 0xFFFF8FB8, 0xFF4A0A2C, 0xFF5E1F4A, 0xFFFFD8EA, 0xFF6A2A90, 0xFF6A2A90),
    // Theme-only (no matching icon). Onyx is always dark: its light values are never used.
    "ONYX" to Palette(0xFF4D9FFF, 0xFF001B3D, 0xFF0F2A4D, 0xFFD6E6FF, 0xFF4D9FFF, 0xFF001B3D, 0xFF0F2A4D, 0xFFD6E6FF, 0xFF0A1A33, 0xFF0A1A33),
    "CYAN" to Palette(0xFF00838F, 0xFFFFFFFF, 0xFFB2EBF2, 0xFF002024, 0xFF4DD0E1, 0xFF00363D, 0xFF004F58, 0xFFB2EBF2, 0xFF006064, 0xFF00ACC1),
    "TEAL" to Palette(0xFF00695C, 0xFFFFFFFF, 0xFFA7F3E4, 0xFF00201B, 0xFF4FDBC2, 0xFF00382F, 0xFF005046, 0xFFA7F3E4, 0xFF004D42, 0xFF00695C),
    "RUBY" to Palette(0xFFB3123A, 0xFFFFFFFF, 0xFFFFD9DF, 0xFF40000F, 0xFFFF8A9F, 0xFF5C0018, 0xFF8A1030, 0xFFFFD9DF, 0xFF5C0A1E, 0xFFB3123A),
    "MAGENTA" to Palette(0xFFA0127A, 0xFFFFFFFF, 0xFFFFD7EE, 0xFF3D0029, 0xFFFF85D0, 0xFF5C0040, 0xFF7E1060, 0xFFFFD7EE, 0xFF5A0E44, 0xFFC2189B),
    "MONO" to Palette(0xFF1A1A1A, 0xFFFFFFFF, 0xFFE6E6E6, 0xFF111111, 0xFFE6E6E6, 0xFF111111, 0xFF333333, 0xFFEEEEEE, 0L, 0L),
    "BW" to Palette(0xFF1A1A1A, 0xFFFFFFFF, 0xFFE6E6E6, 0xFF111111, 0xFFE6E6E6, 0xFF111111, 0xFF333333, 0xFFEEEEEE, 0L, 0L),
)

private fun mix(base: Long, tint: Long, amount: Float): Color {
    if (tint == 0L) return Color(base)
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

/** Wireframe theme: outlines instead of filled cards. Read via [LocalWireframe] / [wireStroke]. */
val LocalWireframe = androidx.compose.runtime.staticCompositionLocalOf { false }
/** Black & White and Wireframe: grey letter circles instead of coloured ones. */
val LocalGreyAvatars = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Border for cards in the Wireframe theme, null otherwise. */
@Composable
fun wireStroke(width: androidx.compose.ui.unit.Dp = 1.dp): androidx.compose.foundation.BorderStroke? =
    if (LocalWireframe.current) androidx.compose.foundation.BorderStroke(width, MaterialTheme.colorScheme.outline) else null

/** Black & white, no fills: containers match the background; dialogs and menus keep a faint grey so they stand out. */
private fun wireScheme(dark: Boolean): ColorScheme {
    val bg = if (dark) Color.Black else Color.White
    val fg = if (dark) Color(0xFFEDEDED) else Color(0xFF111111)
    val faint = if (dark) Color(0xFF141414) else Color(0xFFF4F4F4)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = fg, onPrimary = bg, primaryContainer = bg, onPrimaryContainer = fg,
        secondary = fg, onSecondary = bg, secondaryContainer = bg, onSecondaryContainer = fg,
        tertiary = fg, onTertiary = bg, tertiaryContainer = bg, onTertiaryContainer = fg,
        background = bg, onBackground = fg, surface = bg, onSurface = fg,
        surfaceVariant = bg, onSurfaceVariant = if (dark) Color(0xFFA8A8A8) else Color(0xFF5E5E5E),
        surfaceContainerLowest = bg, surfaceContainerLow = bg, surfaceContainer = bg,
        surfaceContainerHigh = faint, surfaceContainerHighest = faint,
        outline = fg, outlineVariant = if (dark) Color(0xFF3A3A3A) else Color(0xFFD0D0D0),
        errorContainer = bg, onErrorContainer = if (dark) Color(0xFFFF8A80) else Color(0xFFC62828),
    )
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
    "MIDNIGHT" to "Midnight", "ONYX" to "Onyx (always dark)", "OCEAN" to "Ocean", "CYAN" to "Cyan",
    "TEAL" to "Teal", "MINT" to "Mint", "GOLD" to "Gold", "PEACH" to "Peach", "ROSE" to "Rose", "RUBY" to "Ruby",
    "MAGENTA" to "Magenta", "PLUM" to "Plum", "LAVENDER" to "Lavender", "MONO" to "Mono",
    "BW" to "Black & White", "WIRE" to "Wireframe",
)

/** Gradient shown in the theme picker: the matching icon's background and accent. */
val THEME_SWATCHES: Map<String, List<Color>> = mapOf(
    "SYSTEM" to listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335)),
    "MIDNIGHT" to listOf(Color(0xFF1E2348), Color(0xFF7EC8F2)),
    "OCEAN" to listOf(Color(0xFF1565C0), Color(0xFF80DEEA)),
    "MINT" to listOf(Color(0xFFE3F6EE), Color(0xFF0E5A45)),
    "LAVENDER" to listOf(Color(0xFFEEE8FF), Color(0xFF5B3FD6)),
    "GOLD" to listOf(Color(0xFF121212), Color(0xFFE8B04A)),
    "ROSE" to listOf(Color(0xFFFFE8EE), Color(0xFFD6336C)),
    "PEACH" to listOf(Color(0xFFFFEDE0), Color(0xFFF26B1D)),
    "PLUM" to listOf(Color(0xFF2A1240), Color(0xFFFF8FB8)),
    "MONO" to listOf(Color(0xFF000000), Color(0xFFBDBDBD)),
    "ONYX" to listOf(Color(0xFF000000), Color(0xFF4D9FFF)),
    "BW" to listOf(Color(0xFFFFFFFF), Color(0xFF000000)),
    "WIRE" to listOf(Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFFFFFFFF)),
    "CYAN" to listOf(Color(0xFFE0F7FA), Color(0xFF00838F)),
    "TEAL" to listOf(Color(0xFFA7F3E4), Color(0xFF00695C)),
    "RUBY" to listOf(Color(0xFFFFD9DF), Color(0xFFB3123A)),
    "MAGENTA" to listOf(Color(0xFFFFD7EE), Color(0xFFA0127A)),
)

@Composable
fun isDark(prefs: Prefs): Boolean = if (prefs.theme == "ONYX") true else when (prefs.darkMode) {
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
    } else if (prefs.theme == "WIRE") wireScheme(dark)
    else scheme(if (prefs.theme == "SYSTEM") "MIDNIGHT" else prefs.theme, dark)
    MaterialTheme(colorScheme = scheme, shapes = SiftShapes, typography = typography()) {
        CompositionLocalProvider(
            LocalListDensity provides ListDensity.of(prefs.density),
            LocalWireframe provides (prefs.theme == "WIRE"),
            LocalGreyAvatars provides (prefs.theme == "BW" || prefs.theme == "WIRE"),
            content = content,
        )
    }
}
