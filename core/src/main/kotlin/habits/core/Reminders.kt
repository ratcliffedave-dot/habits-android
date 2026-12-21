package habits.core

/**
 * Works out when each habit's next reminder is due. The app sets one exact alarm per habit for the next time,
 * and works it out again after every reminder, tick, change, reboot, update or clock change.
 *
 * Rules (Dave, 21 Dec 2026): reminders only on days the habit is due, never once the day's target is met,
 * and never inside the user's quiet hours.
 */
object Reminders {
    const val DAY = 24 * 60

    data class Quiet(val from: Int = 22 * 60, val to: Int = 7 * 60, val on: Boolean = true) {
        fun contains(minute: Int): Boolean = on && if (from <= to) minute in from until to else minute >= from || minute < to
    }

    /** The reminder minutes (after midnight) for a day, before checking whether it's done. */
    fun minutesOfDay(r: Reminder): List<Int> = when (r.mode) {
        RemindMode.OFF -> emptyList()
        RemindMode.ONCE -> r.times.take(1)
        RemindMode.TIMES -> r.times.sorted().distinct()
        RemindMode.EVERY -> {
            val gap = r.everyHours.coerceIn(1, 12) * 60
            if (r.to < r.from) emptyList() else generateSequence(r.from) { it + gap }.takeWhile { it <= r.to }.toList()
        }
    }

    /**
     * The next reminder strictly after [nowDay] at [nowMinute], as (epoch day, minute), or null if none in the next 8 days.
     * [entries] are the habit's entries, so today's reminders stop once it's done.
     */
    fun next(h: Habit, nowDay: Long, nowMinute: Int, entries: Map<Long, Entry>, quiet: Quiet = Quiet()): Pair<Long, Int>? {
        if (h.paused || (h.reminder.mode == RemindMode.OFF && !h.reminder.smart)) return null
        // The smart nudge only helps habits with a target to reach (not limits or quit habits).
        val nudge = if (h.reminder.smart && !Progress.countsByDefault(h)) Routine.nudgeMinute(h, entries, nowDay) else null
        val mins = (minutesOfDay(h.reminder) + listOfNotNull(nudge)).distinct().sorted().filterNot { quiet.contains(it) }
        if (mins.isEmpty()) return null
        for (d in 0..8) {
            val day = nowDay + d
            if (day < h.created) continue
            if (!Progress.showOn(h, day, entries)) continue
            val e = entries[day]
            if (e?.skipped == true) continue
            // Limit and quit habits remind as a nudge; target habits stop once the target is met.
            if (!Progress.countsByDefault(h) && Progress.isDone(h, e)) continue
            val m = mins.firstOrNull { d > 0 || it > nowMinute } ?: continue
            return day to m
        }
        return null
    }

    /** How much one tap on the reminder logs for an amount habit: the target split across the day's reminders. */
    fun stepPerReminder(h: Habit): Double {
        if (h.kind != Kind.AMOUNT || h.atMost) return 1.0
        val n = minutesOfDay(h.reminder).size.coerceAtLeast(1)
        val raw = h.target / n
        val nice = listOf(0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0, 1000.0)
        return nice.minByOrNull { kotlin.math.abs(it - raw) } ?: raw
    }

    /** Text for the reminder, such as "1 of 2 litres so far today". */
    fun progressText(h: Habit, e: Entry?): String = when (h.kind) {
        Kind.AMOUNT -> if (h.atMost) "${Format.amount(e?.value ?: 0.0)} of ${Format.amount(h.target)} ${h.unit} today"
        else "${Format.amount(e?.value ?: 0.0)} of ${Format.amount(h.target)} ${h.unit} so far today"
        Kind.QUIT -> "Still going strong today?"
        Kind.YES_NO -> if (h.schedule.perDay > 1) "${(e?.value ?: 0.0).toInt()} of ${h.schedule.perDay} today" else "Time for this habit"
    }
}
