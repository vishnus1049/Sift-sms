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
    TEAL("Teal", ".ui.IconTeal", Color(0xFF0F6E5C), R.drawable.ic_fg_teal),
    SUNSET("Sunset", ".ui.IconSunset", Color(0xFFF25C2E), R.drawable.ic_fg_sunset),
    OCEAN("Ocean", ".ui.IconOcean", Color(0xFF1565C0), R.drawable.ic_fg_ocean),
    MINT("Mint", ".ui.IconMint", Color(0xFFD9F2EA), R.drawable.ic_fg_mint),
    GRAPHITE("Graphite", ".ui.IconGraphite", Color(0xFF1C1C1E), R.drawable.ic_fg_graphite);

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
