package habits.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import habits.app.ui.AboutScreen
import habits.app.ui.BackupScreen
import habits.app.ui.BrandFrame
import habits.app.ui.CravingScreen
import habits.app.ui.DetailScreen
import habits.app.ui.DonateScreen
import habits.app.ui.EditScreen
import habits.app.ui.FixedDialog
import habits.app.ui.GoalsScreen
import habits.app.ui.HabitsScreen
import habits.app.ui.HabitsTheme
import habits.app.ui.LockScreen
import habits.app.ui.MenuScreen
import habits.app.ui.RemCheckScreen
import habits.app.ui.ReportScreen
import habits.app.ui.ReviewScreen
import habits.app.ui.SettingsScreen
import habits.app.ui.TodayScreen
import habits.app.ui.WelcomeScreen
import habits.app.ui.blueLinerEdgeToEdge
import habits.app.ui.remindersNeedFix
import habits.core.SentReport

private const val STACK = "stack"

class MainActivity : FragmentActivity() {
    private lateinit var a: AppState
    private var locked by mutableStateOf(false)
    private var lockMessage by mutableStateOf<String?>(null)
    private var leftAt = 0L
    private var fixedNews by mutableStateOf<List<SentReport>>(emptyList())
    private var startNotice by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        blueLinerEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as HabitsApp
        val billing = Billing(applicationContext, app.settings, lifecycleScope)
        a = AppState(app, lifecycleScope, billing)
        billing.connect()
        locked = app.settings.appLock
        fixedNews = runCatching { Feedback.newlyFixed(this, app.settings) }.getOrDefault(emptyList())
        // Come back to the same screen after the phone restarts the app (dark mode switching on, low memory).
        savedInstanceState?.getStringArrayList(STACK)?.mapNotNull { Screen.of(it) }?.takeIf { it.isNotEmpty() }?.let { saved ->
            a.stack.clear()
            if (saved.first() !in listOf(Screen.Today, Screen.Habits, Screen.Goals)) a.stack.add(Screen.Today)
            a.stack.addAll(saved)
        }
        if (!app.settings.welcomed && Screen.Welcome !in a.stack) a.stack.add(Screen.Welcome)
        if (savedInstanceState == null) { openFrom(intent); startNotice = app.repo.startNotice() }
        setContent { HabitsTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { BrandFrame { Root() } } } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(STACK, ArrayList(a.stack.map { it.key() }))
    }

    override fun onDestroy() {
        a.billing.close()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFrom(intent)
    }

    /** A tap on a reminder opens that habit. */
    private fun openFrom(intent: Intent?) {
        val id = intent?.getStringExtra(Alarms.EXTRA_HABIT) ?: return
        intent.removeExtra(Alarms.EXTRA_HABIT)
        if (a.repo.store.value.habits.any { it.id == id }) {
            a.stack.clear(); a.stack.add(Screen.Today); a.stack.add(Screen.Detail(id))
        }
    }

    override fun onStart() {
        super.onStart()
        val st = a.settings
        a.refreshToday()
        // Hide habits from the recent-apps screen and screenshots when the lock is on.
        if (st.appLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (st.appLock && leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > AppLock.GRACE_MS) locked = true
        if (locked) unlock()
        // Count days the app is used (for the gentle donation prompt timing only).
        val today = Repo.today()
        if (st.lastUsedDay != today) { st.lastUsedDay = today; st.daysUsed = st.daysUsed + 1 }
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    private fun unlock() {
        if (!AppLock.available(this)) { locked = false; return } // screen lock removed: never trap the user out
        AppLock.prompt(this, onUnlocked = { locked = false; lockMessage = null }, onFailed = { lockMessage = it })
    }

    @Composable
    private fun Root() {
        if (locked) { LockScreen(onUnlock = { unlock() }, message = lockMessage); return }

        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (!ok) a.say("Reminders are off until notifications are allowed. Menu > Reminder check shows how.")
        }
        val asking = a.needsNotificationPermission.value
        LaunchedEffect(asking) {
            if (asking) {
                a.needsNotificationPermission.value = false
                if (Build.VERSION.SDK_INT >= 33 && !Alarms.notificationsAllowed(this@MainActivity)) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        // Midnight can pass with the app open: move every screen on to the new day.
        LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(20_000); a.refreshToday() } }

        BackHandler(enabled = a.stack.size > 1) {
            if (a.screen == Screen.Welcome) a.settings.welcomed = true // Back out of the first-run screens counts as Skip
            a.back()
        }
        val needsFix = remindersNeedFix(a)

        Box(Modifier.fillMaxSize()) {
            when (val s = a.screen) {
                Screen.Today -> TodayScreen(a, needsFix)
                Screen.Habits -> HabitsScreen(a)
                Screen.Goals -> GoalsScreen(a)
                is Screen.Detail -> DetailScreen(a, s.id)
                is Screen.Edit -> EditScreen(a, s.id)
                Screen.Menu -> MenuScreen(a)
                Screen.RemCheck -> RemCheckScreen(a)
                is Screen.Review -> ReviewScreen(a, s.id)
                is Screen.Craving -> CravingScreen(a, s.id)
                Screen.Settings -> SettingsScreen(a, AppLock.available(this@MainActivity))
                Screen.Backup -> BackupScreen(a)
                Screen.Report -> ReportScreen(a)
                Screen.Donate -> DonateScreen(a, this@MainActivity)
                Screen.About -> AboutScreen(a)
                Screen.Welcome -> WelcomeScreen(a)
            }
            a.celebration.value?.let { c ->
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 140.dp)) {
                    habits.app.ui.CelebrationOverlay(c) { if (a.celebration.value?.id == c.id) a.celebration.value = null }
                }
            }
            SnackbarHost(a.snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
            startNotice?.let { n ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { startNotice = null }, title = { androidx.compose.material3.Text("Check your habits") },
                    text = { androidx.compose.material3.Text(n) },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = { startNotice = null }) { androidx.compose.material3.Text("OK") } },
                )
            }
            if (fixedNews.isNotEmpty()) FixedDialog(fixedNews) {
                Feedback.markTold(a.settings, fixedNews)
                fixedNews = emptyList()
            }
        }
    }
}
