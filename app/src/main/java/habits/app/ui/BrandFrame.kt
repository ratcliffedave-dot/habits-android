package habits.app.ui

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Draws the app edge to edge, with light navigation buttons over the BlueLiner band.
 * Call instead of enableEdgeToEdge() in every BlueLiner app (design guide rule: nothing usable under the navigation bar).
 */
fun ComponentActivity.blueLinerEdgeToEdge() {
    enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
    // No grey wash over the band: the band itself gives the buttons their contrast.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
}

/**
 * Every screen sits above the phone's navigation bar (the back, home and recent-apps buttons,
 * or the gesture handle), so no button or text is ever hidden behind it. The space behind the
 * navigation bar is filled with the BlueLiner band, plus a thin band line above it that shows
 * even on phones whose navigation bar is hidden.
 */
@Composable
fun BrandFrame(content: @Composable () -> Unit) {
    val nav = WindowInsets.navigationBars
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.weight(1f).fillMaxWidth()
                // Landscape: buttons on the side get the same treatment.
                .windowInsetsPadding(nav.only(WindowInsetsSides.Horizontal))
                // Screens below must not pad for the navigation bar again.
                .consumeWindowInsets(nav),
        ) { content() }
        Box(
            Modifier.fillMaxWidth().background(BandNavy).testTag("brand-band")
                .windowInsetsPadding(nav.only(WindowInsetsSides.Bottom))
                .height(4.dp),
        )
    }
}

