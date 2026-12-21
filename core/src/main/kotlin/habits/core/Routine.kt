package habits.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Timed logs and the user's routine (Dave, 21 Dec 2026): every log keeps its time, the app shows when the habit
 * was done ("yesterday 16:30, today 16:35"), learns the usual time, and can nudge when the user is later than usual.
 */
object Routine {
    /** Days looked back to learn the usual time. */
    const val LOOK_BACK = 28
    /** Done-times needed before the app says there is a routine. */
    const val MIN_DAYS = 4
    /** The middle half of done-times must sit within this many minutes, or it isn't a routine yet. */
    const val MAX_SPREAD = 120
    /** The smart nudge comes this long after the usual time. */
    const val MARGIN = 30

    private val NICE = listOf(0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 50.0, 100.0, 250.0, 500.0, 1000.0, 2500.0)

    /** Adds a log at [minute]: the day's total goes up and the time is kept. Logging clears a skip. */
    fun add(e: Entry, minute: Int, amount: Double): Entry =
        e.copy(value = e.value + amount, skipped = false, logs = (e.logs + Log(minute.coerceIn(0, 1439), amount)).sortedBy { it.minute })

    /** Removes the log at [index]; the total goes down by its amount. */
    fun remove(e: Entry, index: Int): Entry {
        val l = e.logs.getOrNull(index) ?: return e
        return e.copy(value = maxOf(0.0, e.value - l.amount), logs = e.logs.filterIndexed { i, _ -> i != index })
    }

    /** What one quick log adds: the user's own amount, else one reminder's share, else about a quarter of the target. */
    fun quickAmount(h: Habit): Double {
        if (h.kind != Kind.AMOUNT) return 1.0
        if (h.quick > 0) return h.quick
        if (h.atMost) return 1.0
        if (h.unit.startsWith("minute")) return h.target // a workout or session is logged in one go
        val n = Reminders.minutesOfDay(h.reminder).size
        val raw = if (n > 1) h.target / n else h.target / 4
        return NICE.minByOrNull { abs(it - raw) } ?: raw
    }

    /**
     * The time the habit was done that day: when the logs first reached the target (amount habits),
     * or the first tick. Null if not done, or done without a time (older data or a typed total).
     */
    fun doneMinute(h: Habit, e: Entry?): Int? {
        if (e == null || e.logs.isEmpty() || h.kind == Kind.QUIT || h.atMost) return null
        val need = if (h.kind == Kind.AMOUNT) h.target else h.schedule.perDay.toDouble()
        var sum = e.value - e.logs.sumOf { it.amount } // a typed total counts from the start of the day
        for (l in e.logs.sortedBy { it.minute }) {
            sum += l.amount
            if (sum >= need - 1e-9) return l.minute
        }
        return null
    }

    /** Recent done-times, newest first, as (day, minute), up to [LOOK_BACK] days before [today] (today included). */
    fun history(h: Habit, entries: Map<Long, Entry>, today: Long): List<Pair<Long, Int>> =
        (0..LOOK_BACK).mapNotNull { d -> val day = today - d; doneMinute(h, entries[day])?.let { day to it } }

    /**
     * The usual time the habit gets done, in minutes after midnight, from earlier days only.
     * Null until there are [MIN_DAYS] done-times that agree (middle half within [MAX_SPREAD] minutes).
     */
    fun usual(h: Habit, entries: Map<Long, Entry>, today: Long): Int? {
        val mins = history(h, entries, today).filter { it.first < today }.map { it.second }.sorted()
        if (mins.size < MIN_DAYS) return null
        val q1 = mins[mins.size / 4]
        val q3 = mins[(mins.size * 3) / 4]
        if (q3 - q1 > MAX_SPREAD) return null
        val mid = if (mins.size % 2 == 1) mins[mins.size / 2] else (mins[mins.size / 2 - 1] + mins[mins.size / 2]) / 2
        return (mid / 5.0).roundToInt() * 5
    }

    /** When the smart nudge would come: [MARGIN] minutes after the usual time, if there is one. */
    fun nudgeMinute(h: Habit, entries: Map<Long, Entry>, today: Long): Int? =
        usual(h, entries, today)?.let { minOf(it + MARGIN, 23 * 60 + 55) }

    /** "You usually do this around 16:30 (5 of the last 6 times within half an hour)." */
    fun usualText(h: Habit, entries: Map<Long, Entry>, today: Long): String? {
        val u = usual(h, entries, today) ?: return null
        val times = history(h, entries, today).filter { it.first < today }.map { it.second }
        val near = times.count { abs(it - u) <= MARGIN }
        return "You usually do this around ${Format.time(u)} ($near of the last ${times.size} times within half an hour)."
    }
}
