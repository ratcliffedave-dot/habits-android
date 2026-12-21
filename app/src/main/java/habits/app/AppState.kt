package habits.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateListOf
import habits.core.Entry
import habits.core.Habit
import habits.core.Kind
import habits.core.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Today : Screen
    data object Habits : Screen
    data object Goals : Screen
    data class Detail(val id: String) : Screen
    /** Add (id null) or change a habit. */
    data class Edit(val id: String?) : Screen
    data object Menu : Screen
    data object RemCheck : Screen
    data class Review(val id: String) : Screen
    data class Craving(val id: String) : Screen
    data object Settings : Screen
    data object Backup : Screen
    data object Report : Screen
    data object Donate : Screen
    data object About : Screen
    data object Welcome : Screen
}

/** What the screens share: the data, settings, the screen stack and messages. */
class AppState(
    val app: HabitsApp,
    val scope: CoroutineScope,
    val billing: Billing,
) {
    val repo get() = app.repo
    val settings get() = app.settings
    val snackbar = SnackbarHostState()

    /** Set when a reminder is turned on, so the screen asks for notification permission (Android 13+). */
    val needsNotificationPermission = androidx.compose.runtime.mutableStateOf(false)

    val stack = mutableStateListOf<Screen>(Screen.Today)
    val screen: Screen get() = stack.last()

    /** Main tabs replace the stack; everything else goes on top of it. */
    fun go(s: Screen) {
        if (s == Screen.Today || s == Screen.Habits || s == Screen.Goals) { stack.clear(); stack.add(s) } else stack.add(s)
    }

    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }

    fun replaceTop(s: Screen) { stack[stack.lastIndex] = s }

    fun say(text: String) = scope.launch { snackbar.showSnackbar(text) }

    /** Shows a message with Undo that puts the data back as it was. */
    fun sayUndo(text: String, before: Store) = scope.launch {
        val r = snackbar.showSnackbar(text, actionLabel = "Undo", withDismissAction = true)
        if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) repo.replace(before)
    }

    // ---- Logging ----

    fun entry(id: String, day: Long): Entry? = repo.store.value.entry(id, day)

    /** One tap on the tick circle: yes/no adds a tick (or clears when full); amounts open the amount sheet. */
    fun tap(h: Habit, day: Long) {
        repo.update { s ->
            val e = s.entry(h.id, day) ?: Entry(h.id, day)
            val next = when (h.kind) {
                Kind.YES_NO -> if (e.value >= h.schedule.perDay) e.copy(value = 0.0) else e.copy(value = e.value + 1, skipped = false)
                Kind.QUIT -> if (e.value > 0) e.copy(value = 0.0) else e.copy(value = 1.0, skipped = false)
                Kind.AMOUNT -> e
            }
            s.withEntry(next)
        }
    }

    fun setAmount(h: Habit, day: Long, value: Double) = repo.update { s ->
        val e = s.entry(h.id, day) ?: Entry(h.id, day)
        s.withEntry(e.copy(value = maxOf(0.0, value), skipped = false))
    }

    fun skip(h: Habit, day: Long, on: Boolean) = repo.update { s ->
        val e = s.entry(h.id, day) ?: Entry(h.id, day)
        s.withEntry(e.copy(skipped = on))
    }

    fun note(h: Habit, day: Long, text: String) = repo.update { s ->
        val e = s.entry(h.id, day) ?: Entry(h.id, day)
        s.withEntry(e.copy(note = text.trim()))
    }

    fun deleteHabit(id: String) {
        val before = repo.store.value
        val name = before.habits.firstOrNull { it.id == id }?.name ?: "Habit"
        Alarms.cancel(app, id)
        repo.update { it.withoutHabit(id) }
        sayUndo("$name deleted", before)
    }
}
