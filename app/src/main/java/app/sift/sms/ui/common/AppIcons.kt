package app.sift.sms.ui.common

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import app.sift.sms.R

/** Launcher icon themes. Each maps to an <activity-alias> in the manifest. */
enum class AppIcon(val label: String, val alias: String, val bg: Color, @DrawableRes val fg: Int) {
    MIDNIGHT("Midnight", ".ui.IconMidnight", Color(0xFF1E2348), R.drawable.ic_fg_midnight),
    OCEAN("Ocean", ".ui.IconOcean", Color(0xFF1565C0), R.drawable.ic_fg_ocean),
    MINT("Mint", ".ui.IconMint", Color(0xFFE3F6EE), R.drawable.ic_fg_mint),
    LAVENDER("Lavender", ".ui.IconLavender", Color(0xFFEEE8FF), R.drawable.ic_fg_lavender),
    // Gold, Rose and Sky reuse the old Teal / Sunset / Graphite launcher aliases: anyone who had picked one of
    // those simply sees the new icon after updating, instead of Sift disappearing from the home screen.
    GOLD("Gold", ".ui.IconTeal", Color(0xFF121212), R.drawable.ic_fg_gold),
    ROSE("Rose", ".ui.IconSunset", Color(0xFFFFE8EE), R.drawable.ic_fg_rose),
    SKY("Sky", ".ui.IconGraphite", Color(0xFFE3F1FF), R.drawable.ic_fg_sky),
    PEACH("Peach", ".ui.IconPeach", Color(0xFFFFEDE0), R.drawable.ic_fg_peach),
    PLUM("Plum", ".ui.IconPlum", Color(0xFF2A1240), R.drawable.ic_fg_plum),
    SLATE("Slate", ".ui.IconSlate", Color(0xFFECEFF3), R.drawable.ic_fg_slate),
    SNOW("Snow", ".ui.IconSnow", Color(0xFFFFFFFF), R.drawable.ic_fg_snow),
    MONO("Mono", ".ui.IconMono", Color(0xFF000000), R.drawable.ic_fg_ink);

    private fun component(context: Context) = ComponentName(context.packageName, "app.sift.sms$alias") // aliases live in the code package, not the app ID

    companion object {
        val DEFAULT = MIDNIGHT

        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull { icon ->
                when (pm.getComponentEnabledSetting(icon.component(context))) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == DEFAULT
                    else -> false
                }
            } ?: DEFAULT
        }

        /** Enables the chosen alias first, then disables the others, so there is always a launcher entry. */
        fun set(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
