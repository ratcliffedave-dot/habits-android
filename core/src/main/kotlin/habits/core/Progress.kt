package habits.core

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How one day went for a habit. */
enum class DayState { DONE, PARTLY, SKIPPED, MISSED, NOT_DUE, FUTURE, BEFORE_START }

fun Long.weekday(): Int = LocalDate.ofEpochDay(this).dayOfWeek.value

/** Monday of the week the day is in. */
fun Long.weekStart(): Long = this - (weekday() - 1)

object Progress {

    /** 0..1: how complete the day is, from its entry alone. */
    fun fraction(h: Habit, e: Entry?): Double {
        val v = e?.value ?: 0.0
        val need = need(h, e)
        return when (h.kind) {
            Kind.QUIT -> if (v > 0) 0.0 else 1.0
            Kind.AMOUNT -> when {
                h.atMost -> if (v <= need) 1.0 else 0.0
                need <= 0 -> if (v > 0) 1.0 else 0.0
                else -> min(1.0, v / need)
            }
            Kind.YES_NO -> min(1.0, v / max(1.0, need))
        }
    }

    /**
     * What a day needs to count as done: the amount, the limit, or the ticks a day. A day logged before the
     * target was changed keeps the target it was logged against ([Entry.target]).
     */
    fun need(h: Habit, e: Entry?): Double = e?.target ?: when (h.kind) {
        Kind.AMOUNT -> h.target
        Kind.YES_NO -> max(1, h.schedule.perDay).toDouble()
        Kind.QUIT -> 0.0
    }

    fun isDone(h: Habit, e: Entry?): Boolean = fraction(h, e) >= 1.0 - 1e-9

    /** True for limit and quit habits, where a day is good unless something is logged. */
    fun countsByDefault(h: Habit) = h.kind == Kind.QUIT || (h.kind == Kind.AMOUNT && h.atMost)

    /** Whether the habit is planned for this day (ignores what has been done). */
    fun scheduledOn(h: Habit, day: Long, entries: Map<Long, Entry>): Boolean {
        if (day < h.created) return false
        return when (h.schedule.every) {
            Every.DAILY, Every.PER_WEEK -> true
            Every.DAYS -> day.weekday() in h.schedule.days
            Every.EVERY_N -> {
                val n = max(1, h.schedule.everyDays)
                // Due on the first day, then N days after the last time it was done.
                val last = entries.values.filter { it.day < day && isDone(h, it) }.maxOfOrNull { it.day }
                last == null || day - last >= n
            }
        }
    }

    /** Ticks done this week (Monday start) for a weekly habit, up to and including [day]. */
    fun doneThisWeek(h: Habit, day: Long, entries: Map<Long, Entry>): Int {
        val start = day.weekStart()
        return (start..day).count { isDone(h, entries[it]) }
    }

    /** Whether the habit shows on Today for [day]. Weekly habits show until the week's target is met. */
    fun showOn(h: Habit, day: Long, entries: Map<Long, Entry>): Boolean {
        if (h.paused || day < h.created) return false
        if (h.schedule.every == Every.PER_WEEK) {
            val before = doneThisWeek(h, day - 1, entries).takeIf { day.weekday() > 1 } ?: 0
            return before < h.schedule.perWeek || isDone(h, entries[day])
        }
        return scheduledOn(h, day, entries)
    }

    fun state(h: Habit, day: Long, today: Long, entries: Map<Long, Entry>): DayState {
        if (day < h.created) return DayState.BEFORE_START
        if (day > today) return DayState.FUTURE
        val e = entries[day]
        if (e?.skipped == true) return DayState.SKIPPED
        val f = fraction(h, e)
        if (h.pausedOn(day)) return if (f >= 1.0 - 1e-9 && e != null) DayState.DONE else DayState.NOT_DUE
        if (f >= 1.0 - 1e-9 && (e != null || countsByDefault(h))) return DayState.DONE
        if (!scheduledOn(h, day, entries) && h.schedule.every != Every.PER_WEEK) return DayState.NOT_DUE
        if (day == today) return if (f > 0) DayState.PARTLY else DayState.NOT_DUE
        if (h.schedule.every == Every.PER_WEEK && day !in missedInWeek(h, day, today, entries)) return if (f > 0) DayState.PARTLY else DayState.NOT_DUE
        return if (f > 0) DayState.PARTLY else DayState.MISSED
    }

    /**
     * For an "X times a week, any days" habit: which days of [day]'s week count as missed. A day off is not a
     * miss while the week's count was met or can still be met; only when the week falls short are that many of
     * its last free days marked. A first week, or a week with skipped or paused days, needs proportionally fewer.
     */
    fun missedInWeek(h: Habit, day: Long, today: Long, entries: Map<Long, Entry>): Set<Long> {
        val start = day.weekStart()
        val week = (start..start + 6).filter { it >= h.created && entries[it]?.skipped != true && !h.pausedOn(it) }
        val need = min(week.size, h.schedule.perWeek.coerceIn(1, 7) * week.size / 7)
        val done = week.count { it <= today && isDone(h, entries[it]) }
        val stillOpen = week.count { it >= today && !isDone(h, entries[it]) }
        val short = need - done - stillOpen
        if (short <= 0) return emptySet()
        return week.filter { it < today && !isDone(h, entries[it]) }.takeLast(short).toSet()
    }

    /**
     * Habit strength, 0..1, worked out like Loop Habit Tracker's score: each day moves the score a step
     * towards how complete that day was, so one missed day dips it a little and it never resets to zero.
     * The step is smaller for habits that come round less often. Skips, rest days and paused days don't move it.
     * Weekly and every-N-days habits use a rolling window, so a day off between runs is not a miss.
     */
    fun strength(h: Habit, today: Long, entries: Map<Long, Entry>, pausedDays: Set<Long> = emptySet()): Double =
        strengthSeries(h, today, entries, pausedDays).lastOrNull()?.second ?: 0.0

    /** Strength at the end of each day from the habit's start to [today]. Today only counts once it is done. */
    fun strengthSeries(h: Habit, today: Long, entries: Map<Long, Entry>, pausedDays: Set<Long> = emptySet()): List<Pair<Long, Double>> {
        val out = ArrayList<Pair<Long, Double>>()
        if (today < h.created) return out
        val (num, den) = frequency(h)
        val m = 0.5.pow(sqrt(num.toDouble() / den) / 13.0)
        var score = 0.0
        for (day in h.created..today) {
            val e = entries[day]
            val skip = e?.skipped == true || day in pausedDays || h.pausedOn(day)
            val counted = when {
                skip -> null
                day == today && !isDone(h, e) -> null // the day isn't over yet
                h.schedule.every == Every.DAYS && day.weekday() !in h.schedule.days -> null
                den > 1 -> {
                    val window = ((day - den + 1)..day).filter { it >= h.created }
                    val sum = window.sumOf { if (isDoneOrDefault(h, entries[it])) 1.0 else 0.0 }
                    val skipped = window.count { entries[it]?.skipped == true || h.pausedOn(it) || it in pausedDays }
                    // A window still filling at the start, or with skipped days, needs proportionally less.
                    val need = num.toDouble() * (window.size - skipped).coerceAtLeast(1) / den
                    min(1.0, sum / need)
                }
                else -> fraction(h, e)
            }
            if (counted != null) score = score * m + counted * (1 - m)
            out += day to score
        }
        return out
    }

    private fun isDoneOrDefault(h: Habit, e: Entry?) = isDone(h, e)

    /** Times per period: daily = 1/1, chosen days = n/7, weekly = n/7, every N days = 1/N. */
    fun frequency(h: Habit): Pair<Int, Int> = when (h.schedule.every) {
        Every.DAILY -> 1 to 1
        Every.DAYS -> 1 to 1 // only the chosen days are counted, so each one is a full step
        Every.PER_WEEK -> h.schedule.perWeek.coerceIn(1, 7) to 7
        Every.EVERY_N -> 1 to max(1, h.schedule.everyDays)
    }

    fun percent(x: Double): Int = (x * 100).roundToInt().coerceIn(0, 100)

    /** Longest run of done days (not counting skips, which neither break nor extend it). */
    fun bestRun(h: Habit, today: Long, entries: Map<Long, Entry>): Int {
        var best = 0
        var run = 0
        for (day in h.created..today) {
            when (state(h, day, today, entries)) {
                DayState.DONE -> { run++; best = max(best, run) }
                DayState.MISSED, DayState.PARTLY -> run = 0
                else -> {}
            }
        }
        return best
    }

    /** Current run of done days ending today or yesterday. */
    fun currentRun(h: Habit, today: Long, entries: Map<Long, Entry>): Int {
        var run = 0
        var day = today
        if (state(h, day, today, entries) != DayState.DONE) day--
        while (day >= h.created) {
            when (state(h, day, today, entries)) {
                DayState.DONE -> run++
                DayState.SKIPPED, DayState.NOT_DUE -> {}
                else -> return run
            }
            day--
        }
        return run
    }

    fun daysDone(h: Habit, today: Long, entries: Map<Long, Entry>): Int =
        (h.created..today).count { state(h, it, today, entries) == DayState.DONE }

    /** For quit habits: days since the last logged slip (or since the start). */
    fun daysClear(h: Habit, today: Long, entries: Map<Long, Entry>): Long {
        val lastSlip = entries.values.filter { it.value > 0 && !it.skipped && it.day <= today }.maxOfOrNull { it.day }
        return if (lastSlip == null) today - h.created else today - lastSlip
    }

    /** Longest stretch without a slip, for quit habits. */
    fun bestClear(h: Habit, today: Long, entries: Map<Long, Entry>): Long {
        val slips = entries.values.filter { it.value > 0 && !it.skipped && it.day <= today }.map { it.day }.sorted()
        var prev = h.created - 1
        var best = 0L
        for (s in slips) { best = max(best, s - prev - 1); prev = s }
        return max(best, today - prev)
    }
}
