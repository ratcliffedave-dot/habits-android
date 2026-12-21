package habits.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * BlueLiner Apps colours, taken from logo 5 "Issue pack" (chosen by Dave, design guide rule S4):
 * band navy #1D3A6E for buttons and main controls, ink navy #14213D for headings and key text,
 * buff #E9DCBF as the accent, always with navy text on it. In dark theme buff is the main colour.
 * Every text colour is at least 4.5:1 on its background (rule C5); ratios are noted.
 * Red is for delete and errors only (rule C3).
 */
internal val BandNavy = Color(0xFF1D3A6E) // also the band behind the navigation bar (BrandFrame)
internal val InkNavy = Color(0xFF14213D)
internal val Buff = Color(0xFFE9DCBF)

private val Light = lightColorScheme(
    primary = BandNavy,                    // white on it 11.2:1; on white 11.2:1
    onPrimary = Color.White,
    primaryContainer = Buff,
    onPrimaryContainer = InkNavy,          // 11.8:1
    secondary = InkNavy,
    onSecondary = Color.White,
    secondaryContainer = Buff,             // e.g. selected chips
    onSecondaryContainer = InkNavy,        // 11.8:1
    tertiary = BandNavy,
    onTertiary = Color.White,
    background = Color.White,
    onBackground = InkNavy,                // 16.0:1
    surface = Color.White,
    onSurface = InkNavy,                   // 16.0:1
    surfaceVariant = Color(0xFFF5EFE2),    // light buff for cards and page backgrounds
    onSurfaceVariant = Color(0xFF3D4556),  // 8.4:1
    outline = Color(0xFF6B7385),           // 4.8:1 on white
    error = Color(0xFFB3261E),             // 6.5:1 on white
    onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Buff,                        // 13.4:1 on the background
    onPrimary = InkNavy,                   // 11.8:1
    primaryContainer = BandNavy,
    onPrimaryContainer = Buff,             // 8.2:1
    secondary = Buff,
    onSecondary = InkNavy,
    secondaryContainer = BandNavy,
    onSecondaryContainer = Buff,           // 8.2:1
    tertiary = Buff,
    onTertiary = InkNavy,
    background = Color(0xFF0F1522),
    onBackground = Color(0xFFE6E8EE),      // 14.9:1
    surface = Color(0xFF0F1522),
    onSurface = Color(0xFFE6E8EE),
    surfaceVariant = Color(0xFF1E2636),
    onSurfaceVariant = Color(0xFFC5CAD6),  // 9.2:1
    outline = Color(0xFF8A93A6),
    error = Color(0xFFFFB4AB),             // 10.8:1 on the background
    onError = Color(0xFF690005),
)

/** Primary actions are at least 16 mm (about 100 dp) tall (rule T3); all other targets at least 48 dp. */
object Sizes {
    val primaryAction = 104.dp
    val target = 48.dp
    val gap = 16.dp
}

@Composable
fun HabitsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
