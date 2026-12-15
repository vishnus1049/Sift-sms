package app.sift.sms.ui.common

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How tightly chat lists are packed (Settings → Display density). */
enum class ListDensity(
    val label: String,
    val rowPadding: Dp,
    val avatar: Int,
    val title: TextUnit,
    val body: TextUnit,
    val time: TextUnit,
    val showChips: Boolean,
) {
    COMPACT("Compact", 9.dp, 40, 16.sp, 14.sp, 12.sp, false),
    COZY("Cozy", 12.dp, 46, 17.sp, 15.sp, 13.sp, true),
    DEFAULT("Default", 16.dp, 52, 18.sp, 16.sp, 14.sp, true),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.name == key } ?: DEFAULT
    }
}

val LocalListDensity = staticCompositionLocalOf { ListDensity.DEFAULT }
