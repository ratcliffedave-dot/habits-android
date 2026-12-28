package habits.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateListOf
import habits.core.Entry
import habits.core.Habit
import habits.core.Format
import habits.core.Kind
import habits.core.Progress
import habits.core.Reminders
import habits.core.Routine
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

    /** A short text for this screen, so the place in the app survives the phone restarting the app. */
    fun key(): String = when (this) {
        Today -> "today"; Habits -> "habits"; Goals -> "goals"; Menu -> "menu"; RemCheck -> "remcheck"
        Settings -> "settings"; Backup -> "backup"; Report -> "report"; Donate -> "donate"; About -> "about"; Welcome -> "welcome"
        is Detail -> "detail:$id"; is Edit -> "edit:" + (id ?: ""); is Review -> "review:$id"; is Craving -> "craving:$id"
    }

    companion object {
        fun of(key: String): Screen? {
            val id = key.substringAfter(':', "")
            return when (key.substringBefore(':')) {
                "today" -> Today; "habits" -> Habits; "goals" -> Goals; "menu" -> Menu; "remcheck" -> RemCheck
                "settings" -> Settings; "backup" -> Backup; "report" -> Report; "donate" -> Donate; "about" -> About; "welcome" -> Welcome
                "detail" -> Detail(id); "edit" -> Edit(id.ifEmpty { null }); "review" -> Review(id); "craving" -> Craving(id)
                else -> null
            }
        }
    }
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

    /**
     * Today's date as every screen sees it. Kept up to date when the app comes back or midnight passes while it is
     * open, so a tick made in the morning never lands on yesterday.
     */
    val today = androidx.compose.runtime.mutableLongStateOf(Repo.today())

    fun refreshToday() { val t = Repo.today(); if (today.longValue != t) today.longValue = t }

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

    /** The reward animation showing now, if any. */
    val celebration = androidx.compose.runtime.mutableStateOf<Celebration?>(null)

    /** The time kept with a log: now for today; no time for past days (unknown, so it can't skew the routine). */
    private fun minuteFor(day: Long): Int? = if (day == Repo.today()) Repo.nowMinute() else null

    private fun addLog(e: Entry, day: Long, amount: Double): Entry {
        val m = minuteFor(day)
        return if (m != null) Routine.add(e, m, amount) else e.copy(value = e.value + amount, skipped = false)
    }

    /** One tap on the tick circle: yes/no adds a timed tick (or clears when full); quit logs or clears a slip. */
    fun tap(h: Habit, day: Long) {
        val before = repo.store.value
        val e = before.entry(h.id, day) ?: Entry(h.id, day)
        val next = when (h.kind) {
            Kind.YES_NO -> if (e.value >= h.schedule.perDay) e.copy(value = 0.0, logs = emptyList()) else addLog(e, day, 1.0)
            Kind.QUIT -> if (e.value > 0) e.copy(value = 0.0, logs = emptyList()) else addLog(e, day, 1.0)
            Kind.AMOUNT -> return logQuick(h, day, Routine.quickAmount(h))
        }
        repo.update { it.withEntry(next) }
        if (next.value > e.value && h.kind == Kind.YES_NO) celebrateFor(h, next, 1.0, before)
        // Clearing ticks drops their times too, so an accidental tap can be put back.
        else if (next.value < e.value && h.kind == Kind.YES_NO) sayUndo("${h.name}: tick removed", before)
    }

    /** Logs an amount (one tap on "+0.5 litres", or from the log sheet), keeps the time, cheers, and offers Undo. */
    fun logQuick(h: Habit, day: Long, amount: Double, minute: Int? = minuteFor(day)) {
        if (amount <= 0) return
        val before = repo.store.value
        val e = before.entry(h.id, day) ?: Entry(h.id, day)
        val next = if (minute != null) Routine.add(e, minute, amount) else e.copy(value = e.value + amount, skipped = false)
        repo.update { it.withEntry(next) }
        celebrateFor(h, next, amount, before)
    }

    private fun celebrateFor(h: Habit, e: Entry, amount: Double, before: Store) {
        val done = !Progress.countsByDefault(h) && Progress.isDone(h, e)
        val wasDone = !Progress.countsByDefault(h) && Progress.isDone(h, before.entry(h.id, e.day))
        val at = e.logs.lastOrNull()?.minute?.let { " at " + Format.time(it) } ?: ""
        val line = when (h.kind) {
            Kind.AMOUNT -> "+${Format.amount(amount)} ${h.unit}$at · ${Reminders.progressText(h, e)}"
            else -> "Logged$at"
        }
        if (settings.celebrations && h.kind != Kind.QUIT) {
            celebration.value = Celebration(Rewards.kindFor(h), if (done && !wasDone) "Done for today!" else Rewards.cheer(h, e.value), line, done && !wasDone)
        }
        sayUndo("${h.name}: $line", before)
    }

    /** Removes one logged time from a day (from the log sheet or habit page). */
    fun removeLog(h: Habit, day: Long, index: Int) {
        val before = repo.store.value
        val e = before.entry(h.id, day) ?: return
        repo.update { it.withEntry(Routine.remove(e, index)) }
        sayUndo("Log removed", before)
    }

    /** Sets the day's total directly (typed), keeping the logged times. */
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

    fun setPaused(h: Habit, paused: Boolean) = repo.update { it.setPaused(h.id, paused, Repo.today()) }

    fun deleteHabit(id: String) {
        val before = repo.store.value
        val name = before.habits.firstOrNull { it.id == id }?.name ?: "Habit"
        Alarms.cancel(app, id)
        repo.update { it.withoutHabit(id) }
        sayUndo("$name deleted", before)
    }
}
