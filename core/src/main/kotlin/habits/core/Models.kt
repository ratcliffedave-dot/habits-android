package habits.core

import kotlinx.serialization.Serializable

/** How a habit is counted. */
@Serializable
enum class Kind {
    /** Done or not done (several ticks a day if [Schedule.perDay] is more than 1). */
    YES_NO,

    /** An amount towards a target, such as 8,000 steps or 2 litres. With [Habit.atMost] it is a limit instead. */
    AMOUNT,

    /** Something to stop. A day is good unless a slip is logged. */
    QUIT,
}

/** Time of day the habit is grouped under on the Today screen. */
@Serializable
enum class Part(val label: String) { MORNING("Morning"), ANYTIME("Anytime"), EVENING("Evening") }

@Serializable
enum class Every {
    /** Every day. */
    DAILY,

    /** Chosen weekdays only. */
    DAYS,

    /** X times a week, any days (weeks start on Monday). */
    PER_WEEK,

    /** Every N days. */
    EVERY_N,
}

@Serializable
data class Schedule(
    val every: Every = Every.DAILY,
    /** For [Every.DAYS]: 1 = Monday ... 7 = Sunday. */
    val days: Set<Int> = setOf(1, 2, 3, 4, 5),
    val perWeek: Int = 3,
    val everyDays: Int = 2,
    /** Ticks a day for a yes/no habit, such as brushing teeth twice a day. */
    val perDay: Int = 1,
)

@Serializable
enum class RemindMode { OFF, ONCE, TIMES, EVERY }

@Serializable
data class Reminder(
    val mode: RemindMode = RemindMode.OFF,
    /** Minutes after midnight. ONCE uses the first; TIMES uses them all. */
    val times: List<Int> = listOf(8 * 60),
    /** For EVERY: the gap in hours between reminders, from [from] to [to]. */
    val everyHours: Int = 2,
    val from: Int = 8 * 60,
    val to: Int = 20 * 60,
    /** Smart nudge: remind once if the habit isn't done by the user's usual time (plus a margin). */
    val smart: Boolean = false,
)

@Serializable
data class Habit(
    val id: String,
    val name: String,
    val area: String = "",
    val kind: Kind = Kind.YES_NO,
    /** Target per day for AMOUNT habits (or the limit when [atMost]). */
    val target: Double = 1.0,
    val unit: String = "",
    val atMost: Boolean = false,
    val schedule: Schedule = Schedule(),
    val reminder: Reminder = Reminder(),
    val part: Part = Part.ANYTIME,
    val goalId: String? = null,
    val paused: Boolean = false,
    val order: Int = 0,
    /** Epoch day the habit was made. Strength is counted from here. */
    val created: Long = 0,
    /** The user's own reason, shown when motivation dips. */
    val why: String = "",
    /** Plans the user chose in a review ("Put my kit by the door"), shown on the habit. */
    val plans: List<String> = emptyList(),
    /** Where the steps, sleep or exercise come from, if ticked automatically (Health Connect). */
    val autoSource: String? = null,
    /** How much one quick log adds for amount habits (0 = worked out from the target). */
    val quick: Double = 0.0,
)

/** What happened on one day. Missing days count as not done (or, for limits and quit habits, as good days). */
@Serializable
data class Entry(
    val habitId: String,
    val day: Long,
    /** Ticks, amount, or slips (quit habits). */
    val value: Double = 0.0,
    /** A skip or rest day: never counts against the habit. */
    val skipped: Boolean = false,
    val note: String = "",
    /** Each time something was logged that day, with the time, so the app can show and learn the routine. */
    val logs: List<Log> = emptyList(),
)

/** One logged moment: [minute] after midnight and how much it added (1 for a tick). */
@Serializable
data class Log(val minute: Int, val amount: Double = 1.0)

@Serializable
data class Goal(
    val id: String,
    val name: String,
    /** Optional end date (epoch day). */
    val by: Long? = null,
    val note: String = "",
)

/** What the user did with a reminder, so the review can spot patterns. */
@Serializable
enum class RemAction { DONE, SKIP, SNOOZE, DISMISS }

@Serializable
data class RemLog(val habitId: String, val day: Long, val minute: Int, val action: RemAction)

/** An idea the user chose in a review, checked after two weeks ("Did it help?"). */
@Serializable
data class Tried(val habitId: String, val ideaId: String, val title: String, val day: Long, val helped: Boolean? = null)

/** Everything the app stores. One JSON file on the phone. */
@Serializable
data class Store(
    val version: Int = 1,
    val habits: List<Habit> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val goals: List<Goal> = emptyList(),
    val remLog: List<RemLog> = emptyList(),
    val tried: List<Tried> = emptyList(),
    /** Habit id to the day its review card was last dismissed or done. */
    val reviewed: Map<String, Long> = emptyMap(),
) {
    fun entry(habitId: String, day: Long): Entry? = entries.firstOrNull { it.habitId == habitId && it.day == day }

    fun entriesFor(habitId: String): Map<Long, Entry> = entries.filter { it.habitId == habitId }.associateBy { it.day }

    /** Replaces (or adds) the entry for that habit and day. An empty, unskipped entry is removed. */
    fun withEntry(e: Entry): Store {
        val rest = entries.filterNot { it.habitId == e.habitId && it.day == e.day }
        val keep = e.value != 0.0 || e.skipped || e.note.isNotBlank()
        return copy(entries = if (keep) rest + e else rest)
    }

    fun withHabit(h: Habit): Store =
        if (habits.any { it.id == h.id }) copy(habits = habits.map { if (it.id == h.id) h else it }) else copy(habits = habits + h)

    fun withoutHabit(id: String): Store =
        copy(habits = habits.filterNot { it.id == id }, entries = entries.filterNot { it.habitId == id },
            remLog = remLog.filterNot { it.habitId == id }, tried = tried.filterNot { it.habitId == id }, reviewed = reviewed - id)

    fun logReminder(l: RemLog): Store = copy(remLog = (remLog + l).takeLast(MAX_LOG))

    companion object {
        const val MAX_LOG = 600
    }
}
