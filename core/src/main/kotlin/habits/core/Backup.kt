package habits.core

import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Backups and exports. The backup is the whole [Store] as JSON (lifetime format: new fields are added with
 * defaults, nothing is ever renamed). Restoring checks the file before anything on the phone is replaced.
 */
object Backup {
    const val FORMAT = "blueliner-habits"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    fun encode(s: Store): String = json.encodeToString(Store.serializer(), s)

    /** Reads a backup. Throws [IllegalArgumentException] with a plain-English message if it isn't one. */
    fun decode(text: String): Store {
        val s = try {
            json.decodeFromString(Store.serializer(), text)
        } catch (e: Exception) {
            throw IllegalArgumentException("This file isn't a BlueLiner Habits backup, or it's damaged.")
        }
        val ids = s.habits.map { it.id }
        require(ids.size == ids.toSet().size) { "This backup is damaged: two habits share an id." }
        require(s.version <= CURRENT) { "This backup is from a newer version of the app. Update the app, then try again." }
        val known = ids.toSet()
        return s.copy(
            habits = s.habits.map(::tidy),
            entries = s.entries.filter { it.habitId in known }.map {
                it.copy(value = it.value.coerceAtLeast(0.0), logs = it.logs.map { l -> l.copy(minute = l.minute.coerceIn(0, 1439)) })
            },
            remLog = s.remLog.filter { it.habitId in known },
            tried = s.tried.filter { it.habitId in known },
            reviewed = s.reviewed.filterKeys { it in known },
        )
    }

    /** Puts out-of-range numbers from a hand-edited or damaged file back in range, so no screen can trip on them. */
    private fun tidy(h: Habit): Habit {
        val sc = h.schedule
        val r = h.reminder
        val times = r.times.map { it.coerceIn(0, 1439) }.ifEmpty { listOf(8 * 60) }
        return h.copy(
            target = h.target.coerceAtLeast(0.0),
            quick = h.quick.coerceAtLeast(0.0),
            schedule = sc.copy(
                days = sc.days.filter { it in 1..7 }.toSet().ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) },
                perWeek = sc.perWeek.coerceIn(1, 7), everyDays = sc.everyDays.coerceIn(1, 365), perDay = sc.perDay.coerceIn(1, 24),
            ),
            reminder = r.copy(times = times, everyHours = r.everyHours.coerceIn(1, 12), from = r.from.coerceIn(0, 1439), to = r.to.coerceIn(0, 1439)),
        )
    }

    const val CURRENT = 1

    /** File name such as "BlueLiner-Habits-backup-2026-12-21.json". */
    fun fileName(day: Long) = "BlueLiner-Habits-backup-${LocalDate.ofEpochDay(day)}.json"

    /** Quotes a cell, and stops a name or note that starts like a formula from running as one in a spreadsheet. */
    private fun csv(text: String): String {
        val s = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
        return quoted(s)
    }

    private fun quoted(s: String): String = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** One row per habit per day with anything logged, for spreadsheets. */
    fun entriesCsv(s: Store): String = buildString {
        append("date,habit,area,value,unit,done,skipped,note\n")
        val byId = s.habits.associateBy { it.id }
        s.entries.sortedWith(compareBy({ it.day }, { byId[it.habitId]?.order ?: 0 })).forEach { e ->
            val h = byId[e.habitId] ?: return@forEach
            append(LocalDate.ofEpochDay(e.day)).append(',')
            append(csv(h.name)).append(',').append(csv(h.area)).append(',')
            append(Format.amount(e.value).replace(",", "")).append(',').append(csv(h.unit)).append(',')
            append(if (Progress.isDone(h, e)) "yes" else "no").append(',')
            append(if (e.skipped) "yes" else "no").append(',')
            append(csv(e.note)).append('\n')
        }
    }

    /** A plain-text weekly summary that can be pasted anywhere (for example into Dave's Brain). */
    fun weeklySummary(s: Store, today: Long): String = buildString {
        val start = today - 6
        append("Habits, ").append(LocalDate.ofEpochDay(start)).append(" to ").append(LocalDate.ofEpochDay(today)).append('\n')
        s.habits.filterNot { it.paused }.sortedBy { it.order }.forEach { h ->
            val e = s.entriesFor(h.id)
            val done = (start..today).count { Progress.state(h, it, today, e) == DayState.DONE }
            val str = Progress.percent(Progress.strength(h, today, e))
            append("- ").append(h.name).append(": ").append(done).append(" of 7 days, strength ").append(str).append("%\n")
        }
    }
}
