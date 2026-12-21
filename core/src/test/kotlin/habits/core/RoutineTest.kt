package habits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineTest {
    private val start = LocalDate.of(2026, 12, 1).toEpochDay()
    private val water = Habit("w", "Drink water", "Health and body", Kind.AMOUNT, 2.0, "litres", created = start)
    private val gym = Habit("g", "Work out for 30 minutes", "Fitness", Kind.AMOUNT, 30.0, "minutes", created = start)
    private val tick = Habit("t", "Stretch", "Fitness", created = start)

    @Test fun logsAddUpAndKeepTimes() {
        var e = Entry("w", start)
        e = Routine.add(e, 11 * 60 + 15, 0.5)
        e = Routine.add(e, 9 * 60, 0.5)
        assertEquals(1.0, e.value, 1e-9)
        assertEquals(listOf(540, 675), e.logs.map { it.minute })
        e = Routine.remove(e, 0)
        assertEquals(0.5, e.value, 1e-9)
        assertEquals(listOf(675), e.logs.map { it.minute })
    }

    @Test fun quickAmountsFitTheHabit() {
        assertEquals(0.5, Routine.quickAmount(water), 1e-9) // about a quarter of 2 litres
        assertEquals(30.0, Routine.quickAmount(gym), 1e-9)  // a workout is logged in one go
        assertEquals(0.25, Routine.quickAmount(water.copy(quick = 0.25)), 1e-9) // the user's own glass size
        val every2h = water.copy(reminder = Reminder(RemindMode.EVERY, everyHours = 2, from = 8 * 60, to = 20 * 60))
        assertEquals(0.25, Routine.quickAmount(every2h), 1e-9) // 2 litres over 7 reminders
    }

    @Test fun doneTimeIsWhenTheTargetWasReached() {
        var e = Entry("w", start)
        listOf(9 * 60 to 1.0, 13 * 60 to 0.5, 16 * 60 + 30 to 0.5, 19 * 60 to 0.5).forEach { (m, a) -> e = Routine.add(e, m, a) }
        assertEquals(16 * 60 + 30, Routine.doneMinute(water, e))
        assertNull(Routine.doneMinute(water, Routine.add(Entry("w", start), 600, 0.5)))
        assertEquals(7 * 60, Routine.doneMinute(tick, Routine.add(Entry("t", start), 7 * 60, 1.0)))
    }

    private fun gymDays(times: List<Int?>): Map<Long, Entry> =
        times.mapIndexedNotNull { i, m -> m?.let { (start + i) to Routine.add(Entry("g", start + i), it, 30.0) } }.toMap()

    @Test fun learnsTheUsualTimeOnlyFromARealRoutine() {
        val today = start + 6
        assertNull("too few days", Routine.usual(gym, gymDays(listOf(990, 995, 1000)), today))
        val steady = gymDays(listOf(990, 995, 985, 1000, 990, 1010)) // about 16:30
        assertEquals(16 * 60 + 30, Routine.usual(gym, steady, today))
        assertEquals(17 * 60, Routine.nudgeMinute(gym, steady, today))
        assertTrue(Routine.usualText(gym, steady, today)!!.startsWith("You usually do this around 16:30"))
        val scattered = gymDays(listOf(420, 1200, 600, 1300, 480, 1100))
        assertNull("no routine yet", Routine.usual(gym, scattered, today))
        // Today's log doesn't move the usual time it is compared with.
        val withToday = steady + ((today) to Routine.add(Entry("g", today), 7 * 60, 30.0))
        assertEquals(16 * 60 + 30, Routine.usual(gym, withToday, today))
    }

    @Test fun smartNudgeComesWhenLaterThanUsualAndStopsOnceDone() {
        val h = gym.copy(reminder = Reminder(RemindMode.OFF, smart = true))
        val today = start + 6
        val days = gymDays(listOf(990, 995, 985, 1000, 990, 1010))
        val quiet = Reminders.Quiet(on = false)
        assertEquals(today to 17 * 60, Reminders.next(h, today, 12 * 60, days, quiet))
        val doneToday = days + (today to Routine.add(Entry("g", today), 16 * 60, 30.0))
        assertEquals(today + 1, Reminders.next(h, today, 12 * 60, doneToday, quiet)!!.first)
        // Without the smart nudge and no reminder: nothing.
        assertNull(Reminders.next(gym, today, 12 * 60, days, quiet))
    }

    @Test fun oldDataWithoutLogsStillLoads() {
        val json = """{"version":1,"habits":[{"id":"a","name":"Walk"}],"entries":[{"habitId":"a","day":20000,"value":1.0}]}"""
        val s = Backup.decode(json)
        assertTrue(s.entries.single().logs.isEmpty())
    }
}
