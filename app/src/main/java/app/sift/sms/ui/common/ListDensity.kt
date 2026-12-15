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
    MINI("Extra compact", 6.dp, 34, 15.sp, 13.sp, 11.sp, false),
    COMPACT("Compact", 9.dp, 40, 16.sp, 14.sp, 12.sp, false),
    COZY("Comfortable", 12.dp, 46, 17.sp, 15.sp, 13.sp, true),
    ROOMY("Roomy", 16.dp, 52, 18.sp, 16.sp, 14.sp, true),
    ;

    companion object {
        /** "DEFAULT" was the old name of ROOMY. Anything unknown falls back to Compact. */
        fun of(key: String) = if (key == "DEFAULT") ROOMY else entries.firstOrNull { it.name == key } ?: COMPACT
    }
}

val LocalListDensity = staticCompositionLocalOf { ListDensity.COMPACT }
