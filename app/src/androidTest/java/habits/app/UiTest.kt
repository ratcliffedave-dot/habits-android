package habits.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import habits.core.Habit
import habits.core.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opens the real app with known data and walks the main screens. */
@RunWith(AndroidJUnit4::class)
class UiTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app: HabitsApp get() = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun start(welcomed: Boolean = true, store: Store = Store()) {
        app.settings.welcomed = welcomed
        app.settings.appLock = false
        app.repo.replace(store)
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun tearDown() { scenario?.close(); app.repo.replace(Store()) }

    private val walk = Habit(id = "t-walk", name = "Go for a walk", area = "Fitness", created = Repo.today() - 3)

    @Test fun firstRunShowsWelcomeAndSkipGoesToToday() {
        start(welcomed = false)
        rule.onNodeWithText("Build habits that stick").assertIsDisplayed()
        rule.onNodeWithText("Skip").performClick()
        rule.onNodeWithText("No habits yet").assertIsDisplayed()
    }

    @Test fun tickingAHabitMarksItDoneAndUndoes() {
        start(store = Store(habits = listOf(walk)))
        rule.onNodeWithText("Go for a walk").assertIsDisplayed()
        rule.onNodeWithContentDescription("Mark done: Go for a walk").performClick()
        rule.waitForIdle()
        assertEquals(1.0, app.repo.store.value.entry("t-walk", Repo.today())?.value ?: 0.0, 0.0)
        rule.onNodeWithContentDescription("Undo Go for a walk").performClick()
        rule.waitForIdle()
        assertEquals(0.0, app.repo.store.value.entry("t-walk", Repo.today())?.value ?: 0.0, 0.0)
    }

    @Test fun quickLogAddsUpKeepsTheTimeAndCheers() {
        val water = Habit(id = "t-water", name = "Drink water", area = "Health and body", kind = habits.core.Kind.AMOUNT, target = 2.0, unit = "litres", created = Repo.today() - 3)
        start(store = Store(habits = listOf(water)))
        rule.onNodeWithContentDescription("Log 0.5 litres of Drink water").performClick()
        rule.onNodeWithTag("celebration").assertExists()
        rule.onNodeWithContentDescription("Log 0.5 litres of Drink water").performClick()
        rule.waitForIdle()
        val e = app.repo.store.value.entry("t-water", Repo.today())!!
        assertEquals(1.0, e.value, 1e-9)
        assertEquals(2, e.logs.size)
        rule.onAllNodesWithText("1 of 2 litres", substring = true).onFirst().assertIsDisplayed()
        // The habit page lists today's logged times.
        rule.onNodeWithText("Drink water").performClick()
        rule.onNodeWithText("Today's log").performScrollTo().assertIsDisplayed()
    }

    @Test fun addAHabitFromTheLibrary() {
        start()
        rule.onNodeWithText("Add").performClick()
        rule.onNodeWithText("Save habit").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, app.repo.store.value.habits.size)
        rule.onNodeWithText(app.repo.store.value.habits[0].name).assertIsDisplayed()
    }

    @Test fun habitDetailOpensFromToday() {
        start(store = Store(habits = listOf(walk)))
        rule.onNodeWithText("Go for a walk").performClick()
        rule.onAllNodesWithText("Habit strength").onFirst().assertIsDisplayed()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Go for a walk").assertIsDisplayed()
    }

    @Test fun reportScreenShowsDetailsBeforeSending() {
        start()
        rule.onNodeWithContentDescription("Menu", substring = true).performClick()
        rule.onNodeWithText("Report a problem or suggest an idea").performClick()
        rule.onAllNodesWithText("BlueLiner.apps@protonmail.com", substring = true).onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test fun reminderCheckOpens() {
        start()
        rule.onNodeWithContentDescription("Menu", substring = true).performClick()
        rule.onNodeWithText("Reminder check").performClick()
        rule.onAllNodesWithText("Notifications", substring = true).onFirst().assertIsDisplayed()
    }

    @Test fun leavingReminderSettingsAsTheyAreClearsTheMenuDot() {
        app.settings.leftAsIs = emptySet()
        val remind = walk.copy(reminder = habits.core.Reminder(habits.core.RemindMode.ONCE))
        start(store = Store(habits = listOf(remind)))
        rule.onNodeWithContentDescription("Menu", substring = true).performClick()
        rule.onNodeWithText("Reminder check").performClick()
        // Leave every setting that is off as it is (the emulator may have any of them off).
        while (rule.onAllNodesWithText("Leave it as it is").fetchSemanticsNodes().isNotEmpty()) {
            rule.onAllNodesWithText("Leave it as it is").onFirst().performScrollTo().performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("To check").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Menu").assertExists()
        app.settings.leftAsIs = emptySet()
    }

    /** Nothing usable may sit under the phone's navigation bar; the BlueLiner band fills that space. */
    @Test fun tabsSitAboveTheNavigationBar() {
        start()
        val band = rule.onNodeWithTag("brand-band").assertExists().getBoundsInRoot()
        var navPx = 0
        var density = 1f
        scenario!!.onActivity {
            navPx = ViewCompat.getRootWindowInsets(it.window.decorView)!!.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            density = it.resources.displayMetrics.density
        }
        val bandHeight = (band.bottom - band.top).value
        assertTrue("band $bandHeight dp, nav bar ${navPx / density} dp", bandHeight + 0.5f >= navPx / density + 4f)
        listOf("Today", "Habits", "Goals").forEach { tab ->
            val b = rule.onNodeWithContentDescription(tab, substring = true).getBoundsInRoot()
            assertTrue("$tab bottom ${b.bottom} is below band top ${band.top}", b.bottom <= band.top)
        }
    }

    // ---- Faults found in the 28 Dec 2026 review ----

    @Test fun placeIsKeptWhenThePhoneRestartsTheApp() {
        start(store = Store(habits = listOf(walk)))
        rule.onNodeWithText("Go for a walk").performClick()
        rule.onAllNodesWithText("Habit strength").onFirst().assertIsDisplayed()
        scenario!!.recreate() // what Android does when dark mode switches on, or the text size changes
        rule.onAllNodesWithText("Habit strength").onFirst().assertIsDisplayed()
    }

    @Test fun reminderInsideQuietHoursIsFlaggedBeforeSaving() {
        val st = app.settings
        val was = Triple(st.quietOn, st.quietFrom, st.quietTo)
        try {
            st.quietOn = true; st.quietFrom = 7 * 60; st.quietTo = 9 * 60 // the default 08:00 reminder falls inside
            start()
            rule.onNodeWithText("Add").performClick()
            rule.onNodeWithText("Once a day").performScrollTo().performClick()
            rule.onNodeWithTag("quiet-warning").performScrollTo().assertIsDisplayed()
        } finally {
            st.quietOn = was.first; st.quietFrom = was.second; st.quietTo = was.third
        }
    }

    @Test fun resumingAHabitRecordsThePausedDays() {
        val today = Repo.today()
        start(store = Store(habits = listOf(walk.copy(paused = true, pausedFrom = today - 2))))
        rule.onNodeWithContentDescription("Habits").performClick()
        rule.onNodeWithText("Go for a walk").performClick()
        rule.onNodeWithText("Resume").performScrollTo().performClick()
        rule.waitForIdle()
        val h = app.repo.store.value.habits.single()
        assertEquals(false, h.paused)
        assertEquals(listOf(habits.core.Span(today - 2, today - 1)), h.pauses)
    }

    @Test fun raisingATargetKeepsEarlierDaysDone() {
        val today = Repo.today()
        val steps = Habit(id = "t-steps", name = "Walk", area = "Fitness", kind = habits.core.Kind.AMOUNT, target = 8000.0, unit = "steps", created = today - 3)
        start(store = Store(habits = listOf(steps), entries = listOf(habits.core.Entry("t-steps", today - 1, 8000.0))))
        rule.onNodeWithText("Walk").performClick()
        rule.onNodeWithText("Change settings").performScrollTo().performClick()
        rule.onNodeWithText("+").performClick()
        rule.onNodeWithText("Save changes").performScrollTo().performClick()
        rule.waitForIdle()
        val s = app.repo.store.value
        assertTrue(s.habits.single().target > 8000.0)
        assertTrue("yesterday stays done", habits.core.Progress.isDone(s.habits.single(), s.entry("t-steps", today - 1)))
    }
}
