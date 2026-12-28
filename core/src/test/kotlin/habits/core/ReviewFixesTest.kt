package habits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Faults found in the 28 Dec 2026 review of the build. These tests pin the fixes. */
class ReviewFixesTest {
    // A Monday, so weeks line up.
    private val mon = LocalDate.of(2026, 11, 2).toEpochDay()

    private fun done(id: String, vararg days: Long) = days.map { Entry(id, it, 1.0) }

    // ---- "X times a week, any days": a day off is not a miss ----

    private val weekly = Habit("w", "Gym", schedule = Schedule(Every.PER_WEEK, perWeek = 3), created = mon)

    @Test fun weeklyHabitDoneThreeTimesHasNoMissedDays() {
        val e = (done("w", mon, mon + 2, mon + 4) + done("w", mon + 7, mon + 9, mon + 11)).associateBy { it.day }
        val today = mon + 14
        val states = (mon until today).map { Progress.state(weekly, it, today, e) }
        assertFalse("days off in a week that met its count are not misses", DayState.MISSED in states)
        assertEquals(6, Progress.bestRun(weekly, today, e))
        assertNull("a weekly habit on target has not slipped", Review.slip(weekly, today, e, null))
    }

    @Test fun weeklyHabitOneShortHasOneMissedDay() {
        val e = done("w", mon, mon + 2).associateBy { it.day }
        val today = mon + 7
        val missed = (mon until today).filter { Progress.state(weekly, it, today, e) == DayState.MISSED }
        assertEquals(listOf(mon + 6), missed)
    }

    @Test fun weeklyHabitIsNotMissedWhileTheWeekCanStillBeMet() {
        val e = done("w", mon).associateBy { it.day }
        val today = mon + 4 // Friday: Fri, Sat, Sun still open, 2 more needed
        assertTrue((mon..today).none { Progress.state(weekly, it, today, e) == DayState.MISSED })
        val late = mon + 6 // Sunday: only today left, 2 more needed, so one day is lost
        assertEquals(1, (mon..late).count { Progress.state(weekly, it, late, e) == DayState.MISSED })
    }

    // ---- Paused days never count against the habit ----

    @Test fun pausedDaysDoNotLowerStrengthOrCountAsMissed() {
        val h = Habit("p", "Read", created = mon)
        var s = Store(habits = listOf(h), entries = (0L..20).map { Entry("p", mon + it, 1.0) })
        val before = Progress.strength(h, mon + 20, s.entriesFor("p"))
        s = s.setPaused("p", true, mon + 21)
        s = s.setPaused("p", false, mon + 35)
        val back = s.habits.single()
        assertEquals(listOf(Span(mon + 21, mon + 34)), back.pauses)
        assertFalse(back.paused)
        val e = s.entriesFor("p")
        // The day after resuming, with the resume day done: nothing lost for the two weeks away.
        val e2 = e + (mon + 35 to Entry("p", mon + 35, 1.0))
        assertTrue(Progress.strength(back, mon + 36, e2) >= before - 0.03)
        assertTrue((mon + 21..mon + 34).all { Progress.state(back, it, mon + 36, e2) == DayState.NOT_DUE })
        assertEquals(22, Progress.bestRun(back, mon + 35, e2))
        // Without the pause the same gap would have cut the strength hard.
        assertTrue(Progress.strength(h, mon + 36, e2) < before - 0.2)
    }

    @Test fun pausingAndResumingTheSameDayRecordsNothing() {
        val s = Store(habits = listOf(Habit("p", "Read", created = mon))).setPaused("p", true, mon + 3).setPaused("p", false, mon + 3)
        assertTrue(s.habits.single().pauses.isEmpty())
    }

    @Test fun habitPausedByAnOlderVersionCountsThePauseFromItsLastLog() {
        val s = Store(habits = listOf(Habit("p", "Read", created = mon, paused = true)), entries = done("p", mon, mon + 1))
        assertEquals(listOf(Span(mon + 2, mon + 9)), s.setPaused("p", false, mon + 10).habits.single().pauses)
    }

    // ---- Changing a target keeps the progress so far ----

    @Test fun raisingATargetDoesNotUndoEarlierDays() {
        val h = Habit("s", "Walk 8,000 steps", kind = Kind.AMOUNT, target = 8000.0, unit = "steps", created = mon)
        val s = Store(habits = listOf(h), entries = (0L..9).map { Entry("s", mon + it, 8000.0) })
        val today = mon + 10
        val before = Progress.strength(h, today, s.entriesFor("s"))
        val s2 = s.changeHabit(h.copy(target = 10000.0), today)
        val h2 = s2.habits.single()
        assertEquals(before, Progress.strength(h2, today, s2.entriesFor("s")), 1e-9)
        assertEquals(10, Progress.daysDone(h2, today, s2.entriesFor("s")))
        // Today, and days from now on, use the new target.
        assertFalse(Progress.isDone(h2, Entry("s", today, 8000.0)))
        // A second change does not disturb the first record.
        val s3 = s2.changeHabit(h2.copy(target = 6000.0), today + 1)
        assertEquals(8000.0, s3.entry("s", mon)!!.target!!, 0.0)
    }

    @Test fun loweringATargetDoesNotTurnEarlierMissesIntoDoneDays() {
        val h = Habit("s", "Run", kind = Kind.AMOUNT, target = 30.0, unit = "minutes", created = mon)
        val s = Store(habits = listOf(h), entries = (0L..4).map { Entry("s", mon + it, 15.0) }).changeHabit(Review.smaller(h), mon + 5)
        assertEquals(0, Progress.daysDone(s.habits.single(), mon + 5, s.entriesFor("s")))
    }

    @Test fun quitHabitTurnedIntoALimitKeepsItsSlipDays() {
        val h = Habit("q", "Stop smoking", kind = Kind.QUIT, created = mon)
        val s = Store(habits = listOf(h), entries = listOf(Entry("q", mon + 1, 1.0))).changeHabit(Review.toLimit(h, 5.0, "cigarettes"), mon + 3)
        val e = s.entriesFor("q")
        assertFalse(Progress.isDone(s.habits.single(), e[mon + 1]))
        assertTrue(Progress.isDone(s.habits.single(), Entry("q", mon + 3, 4.0)))
    }

    @Test fun changesThatLeaveTheTargetAloneTouchNoEntries() {
        val h = Habit("s", "Read", created = mon)
        val s = Store(habits = listOf(h), entries = done("s", mon))
        assertEquals(s.entries, s.changeHabit(h.copy(name = "Read a book"), mon + 2).entries)
    }

    // ---- Backups ----

    @Test fun backupFromBeforeTheseFieldsStillOpens() {
        val old = """{"version":1,"habits":[{"id":"a","name":"Read","created":20000,"paused":true}],"entries":[{"habitId":"a","day":20001,"value":1.0}]}"""
        val s = Backup.decode(old)
        assertNull(s.habits.single().pausedFrom)
        assertNull(s.entries.single().target)
        assertEquals(s, Backup.decode(Backup.encode(s)))
    }

    @Test fun damagedNumbersInABackupArePutBackInRange() {
        val bad = """{"version":1,"habits":[{"id":"a","name":"Read","schedule":{"every":"DAYS","days":[],"perWeek":0,"everyDays":0,"perDay":0},"reminder":{"mode":"ONCE","times":[],"everyHours":0}}],"remLog":[{"habitId":"gone","day":1,"minute":1,"action":"DONE"}]}"""
        val h = Backup.decode(bad).habits.single()
        assertEquals(listOf(480), h.reminder.times)
        assertEquals(1, h.schedule.perWeek)
        assertEquals(7, h.schedule.days.size)
        assertTrue(Backup.decode(bad).remLog.isEmpty())
    }

    @Test fun spreadsheetExportCannotRunAHabitNameAsAFormula() {
        val s = Store(habits = listOf(Habit("a", "=HYPERLINK(\"http://x\")")), entries = listOf(Entry("a", mon, 1.0, note = "+1 more")))
        val row = Backup.entriesCsv(s).lines()[1]
        assertTrue(row, row.contains("\"'=HYPERLINK"))
        assertTrue(row, row.endsWith("'+1 more"))
    }
}
