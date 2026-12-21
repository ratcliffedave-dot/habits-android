package habits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreTest {
    // Monday 7 Dec 2026.
    private val mon = LocalDate.of(2026, 12, 7).toEpochDay()

    private fun daily(id: String = "h", created: Long = mon) = Habit(id, "Stretch", "Fitness", created = created)
    private fun done(h: Habit, vararg days: Long, v: Double = 1.0) = days.associateWith { Entry(h.id, it, v) }

    @Test fun weekdayAndWeekStart() {
        assertEquals(1, mon.weekday())
        assertEquals(mon, (mon + 6).weekStart())
        assertEquals(mon + 7, (mon + 7).weekStart())
    }

    @Test fun amountFractionAndLimits() {
        val water = Habit("w", "Water", kind = Kind.AMOUNT, target = 2.0, unit = "litres")
        assertEquals(0.5, Progress.fraction(water, Entry("w", 0, 1.0)), 1e-9)
        assertTrue(Progress.isDone(water, Entry("w", 0, 2.5)))
        val caffeine = Habit("c", "Less caffeine", kind = Kind.AMOUNT, target = 2.0, atMost = true)
        assertTrue(Progress.isDone(caffeine, null))
        assertTrue(Progress.isDone(caffeine, Entry("c", 0, 2.0)))
        assertFalse(Progress.isDone(caffeine, Entry("c", 0, 3.0)))
        val quit = Habit("q", "No alcohol", kind = Kind.QUIT)
        assertTrue(Progress.isDone(quit, null))
        assertFalse(Progress.isDone(quit, Entry("q", 0, 1.0)))
        val teeth = Habit("t", "Brush teeth", schedule = Schedule(perDay = 2))
        assertEquals(0.5, Progress.fraction(teeth, Entry("t", 0, 1.0)), 1e-9)
    }

    @Test fun weeklyHabitShowsUntilTargetMet() {
        val run = Habit("r", "Run", schedule = Schedule(Every.PER_WEEK, perWeek = 2), created = mon - 30)
        val e = done(run, mon, mon + 1)
        assertTrue(Progress.showOn(run, mon + 1, e)) // done today still shows (ticked)
        assertFalse(Progress.showOn(run, mon + 2, e)) // week's target met
        assertTrue(Progress.showOn(run, mon + 7, e)) // new week
    }

    @Test fun chosenDaysAndEveryN() {
        val h = Habit("d", "Gym", schedule = Schedule(Every.DAYS, days = setOf(1, 3)), created = mon - 10)
        assertTrue(Progress.showOn(h, mon, emptyMap()))
        assertFalse(Progress.showOn(h, mon + 1, emptyMap()))
        val plants = Habit("p", "Water plants", schedule = Schedule(Every.EVERY_N, everyDays = 3), created = mon)
        val e = done(plants, mon)
        assertFalse(Progress.showOn(plants, mon + 1, e))
        assertTrue(Progress.showOn(plants, mon + 3, e))
    }

    @Test fun strengthGrowsAndOneMissOnlyDips() {
        val h = daily(created = mon)
        val all = done(h, *(mon until mon + 60).toList().toLongArray())
        val high = Progress.strength(h, mon + 59, all)
        assertTrue("60 days done should be strong: $high", high > 0.9)
        val missOne = all - (mon + 59)
        val after = Progress.strength(h, mon + 60, missOne + done(h, mon + 60))
        assertTrue(after > 0.85)
        val oneMiss = Progress.strength(h, mon + 59, all - (mon + 58))
        assertTrue(oneMiss > 0.8 && oneMiss < high)
    }

    @Test fun skipsDoNotMoveStrength() {
        val h = daily(created = mon)
        val base = done(h, *(mon until mon + 20).toList().toLongArray())
        val s20 = Progress.strength(h, mon + 19, base)
        val withSkip = base + ((mon + 20) to Entry(h.id, mon + 20, skipped = true))
        assertEquals(s20, Progress.strength(h, mon + 20, withSkip + done(h, mon + 21)) - 0.0, 0.1)
        val series = Progress.strengthSeries(h, mon + 20, withSkip)
        assertEquals(series[19].second, series[20].second, 1e-12)
    }

    @Test fun todayNotDoneDoesNotLowerStrength() {
        val h = daily(created = mon)
        val e = done(h, mon, mon + 1)
        assertEquals(Progress.strength(h, mon + 1, e), Progress.strength(h, mon + 2, e), 1e-12)
    }

    @Test fun weeklyHabitNotPenalisedForRestDays() {
        val h = Habit("r", "Run", schedule = Schedule(Every.PER_WEEK, perWeek = 3), created = mon)
        // Mon, Wed, Fri every week for 8 weeks.
        val days = (0 until 8).flatMap { w -> listOf(0, 2, 4).map { mon + w * 7 + it } }
        val s = Progress.strength(h, mon + 55, done(h, *days.toLongArray()))
        assertTrue("3 a week done should be strong: $s", s > 0.8)
    }

    @Test fun runsAndQuitCounters() {
        val h = daily(created = mon)
        val e = done(h, mon, mon + 1, mon + 2, mon + 4, mon + 5)
        assertEquals(3, Progress.bestRun(h, mon + 5, e))
        assertEquals(2, Progress.currentRun(h, mon + 5, e))
        val q = Habit("q", "No alcohol", kind = Kind.QUIT, created = mon)
        val slips = mapOf((mon + 3) to Entry("q", mon + 3, 1.0))
        assertEquals(7, Progress.daysClear(q, mon + 10, slips))
        assertEquals(7, Progress.bestClear(q, mon + 10, slips))
    }

    @Test fun remindersSkipDoneDaysAndQuietHours() {
        val water = Habit("w", "Water", kind = Kind.AMOUNT, target = 2.0, unit = "litres", created = mon,
            reminder = Reminder(RemindMode.EVERY, everyHours = 2, from = 8 * 60, to = 20 * 60))
        assertEquals(7, Reminders.minutesOfDay(water.reminder).size)
        assertEquals(mon to 10 * 60, Reminders.next(water, mon, 9 * 60, emptyMap()))
        // After 20:00, the next is tomorrow at 08:00.
        assertEquals((mon + 1) to 8 * 60, Reminders.next(water, mon, 20 * 60, emptyMap()))
        // Target met today: no more today.
        val e = mapOf(mon to Entry("w", mon, 2.0))
        assertEquals((mon + 1) to 8 * 60, Reminders.next(water, mon, 9 * 60, e))
        // Quiet hours remove 21:30.
        val late = water.copy(reminder = Reminder(RemindMode.ONCE, times = listOf(21 * 60 + 30)))
        assertNull(Reminders.next(late, mon, 0, emptyMap(), Reminders.Quiet(21 * 60, 7 * 60)))
        assertEquals(0.25, Reminders.stepPerReminder(water), 1e-9)
    }

    @Test fun remindersOnlyOnDueDays() {
        val gym = Habit("g", "Gym", created = mon - 7, schedule = Schedule(Every.DAYS, days = setOf(3)),
            reminder = Reminder(RemindMode.ONCE, times = listOf(18 * 60)))
        assertEquals((mon + 2) to 18 * 60, Reminders.next(gym, mon, 0, emptyMap()))
        assertNull(Reminders.next(gym.copy(paused = true), mon, 0, emptyMap()))
    }

    @Test fun libraryHas93HabitsWithUniqueNames() {
        assertEquals(93, Library.all.size)
        assertEquals(93, Library.all.map { it.name }.toSet().size)
        assertEquals(10, Library.areas(faith = false).size)
        assertEquals(11, Library.areas(faith = true).size)
        val walk = Library.find("Walk")!!
        assertEquals("Walk 10,000 steps", Library.fullName(walk, 10000.0))
        assertEquals("Drink water 1.5 litres", Library.fullName(Library.find("Drink water")!!, 1.5))
        Library.all.filter { it.kind == Kind.AMOUNT }.forEach { assertTrue(it.name, it.unit.isNotBlank() && it.step > 0) }
    }

    @Test fun formats() {
        assertEquals("8,000", Format.amount(8000.0))
        assertEquals("2.5", Format.amount(2.5))
        assertEquals("0.25", Format.amount(0.25))
        assertEquals("07:05", Format.time(7 * 60 + 5))
    }

    @Test fun contentIsCompleteAndSafe() {
        val c = Review.content
        c.reasons.forEach { r -> val p = c.paths[r.id]; assertNotNull(r.id, p); assertEquals(2, p!!.options.size) }
        val allPaths = c.paths.values + c.areaPaths.values.flatMap { it.values }
        allPaths.forEach { p -> p.options.forEach { o -> assertEquals(p.q + " / " + o.label, 2, o.ideas.size) } }
        val acts = setOf(null, "move", "remcheck", "smaller", "pause7", "rest", "why", "craving", "limit")
        allPaths.flatMap { p -> p.options.flatMap { it.ideas } }.forEach { assertTrue(it.act, it.act in acts) }
        c.topics.values.flatMap { it.links }.forEach { assertTrue(it.url, it.url.startsWith("https://")) }
        c.areaPaths.keys.forEach { assertTrue(it, it in Library.areas(true)) }
        c.topics.forEach { (k, t) -> assertTrue("topic $k needs a phrase", t.phrases.isNotEmpty()) }
    }

    @Test fun everyLibraryHabitGetsAPathAndSignposts() {
        Library.all.forEach { l ->
            val h = Habit("x", Library.fullName(l, l.target), l.area, l.kind, l.target, l.unit, l.atMost)
            val reasons = Review.reasons(h)
            assertTrue(l.name, reasons.size >= 6)
            reasons.forEach { assertNotNull(l.name + "/" + it.id, Review.path(h, it.id)) }
            val r = Review.readUp(h, reasons.first().id)
            assertTrue(l.name, r.phrases.isNotEmpty())
        }
    }

    @Test fun signpostsMatchTheHabit() {
        assertEquals("smoking", Review.topicFor(Habit("a", "No smoking or vaping", kind = Kind.QUIT)))
        assertEquals("alcohol", Review.topicFor(Habit("a", "No alcohol", kind = Kind.QUIT)))
        assertEquals("sugar", Review.topicFor(Habit("a", "No fizzy drinks", kind = Kind.QUIT)))
        assertEquals("gambling", Review.topicFor(Habit("a", "No gambling", kind = Kind.QUIT)))
        assertEquals("fitness", Review.topicFor(Habit("a", "Run", "Fitness")))
        val alcohol = Review.readUp(Habit("a", "No alcohol", kind = Kind.QUIT), "craving")
        assertTrue(alcohol.safety.any { "don't stop suddenly" in it })
        val mood = Review.readUp(Habit("a", "Run", "Fitness"), "mood")
        assertTrue(mood.helplines.any { it.number == "116 123" })
        val weigh = Review.readUp(Habit("a", "Weigh in", "Health and body"), "feel")
        assertTrue(weigh.phrases.contains("eating disorder support UK"))
        val fitFeel = Review.path(Habit("a", "Run", "Fitness"), "feel")!!
        assertTrue(fitFeel.options[0].ideas[0].t.contains("kit on"))
        assertTrue(Review.path(Habit("a", "Read", "Learning and growth"), "life")!!.options[1].ideas[1].t.isNotBlank())
    }

    @Test fun slipIsNoticedAndPatternsFound() {
        val h = daily(created = mon - 42)
        val today = mon + 14
        // Done every day except Mondays and Thursdays.
        val days = (mon - 42 until today).filter { it.weekday() !in setOf(1, 4) }
        val e = done(h, *days.toLongArray())
        val slip = Review.slip(h, today, e, null)
        assertNotNull(slip)
        assertNull(Review.slip(h, today, e, today - 3)) // reviewed recently
        val p = Review.patterns(h, today, e, emptyList())
        assertEquals("You miss Stretch mostly on Mondays and Thursdays.", p.first())
        val log = (1..4).map { RemLog(h.id, today - it, 17 * 60 + 30, RemAction.DISMISS) }
        assertTrue(Review.patterns(h, today, e, log).last().contains("17:30"))
        // A habit done every day hasn't slipped.
        assertNull(Review.slip(h, today, done(h, *(mon - 42 until today).toList().toLongArray()), null))
    }

    @Test fun smallerHalvesTargetAndRenames() {
        val walk = Habit("w", "Walk 8,000 steps", "Fitness", Kind.AMOUNT, 8000.0, "steps")
        val s = Review.smaller(walk)
        assertEquals(4000.0, s.target, 1e-9)
        assertEquals("Walk 4,000 steps", s.name)
    }

    @Test fun backupRoundTripAndBadFiles() {
        val h = daily()
        val s = Store(habits = listOf(h), entries = listOf(Entry(h.id, mon, 1.0, note = "felt, good")))
        val back = Backup.decode(Backup.encode(s))
        assertEquals(s, back)
        try { Backup.decode("not json"); throw AssertionError("should fail") } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("isn't")) }
        val csv = Backup.entriesCsv(s)
        assertTrue(csv.lines()[1].startsWith("2026-12-07,Stretch,Fitness,1,,yes,no,\"felt, good\""))
        assertTrue(Backup.weeklySummary(s, mon + 6).contains("Stretch: 1 of 7 days"))
    }

    @Test fun storeEditing() {
        val h = daily()
        var s = Store(habits = listOf(h))
        s = s.withEntry(Entry(h.id, mon, 1.0))
        assertEquals(1, s.entries.size)
        s = s.withEntry(Entry(h.id, mon, 0.0))
        assertEquals(0, s.entries.size)
        s = s.withEntry(Entry(h.id, mon, 1.0)).withoutHabit(h.id)
        assertTrue(s.habits.isEmpty() && s.entries.isEmpty())
    }

    @Test fun donationTiming() {
        assertFalse(Donations.shouldPrompt(5, 0, off = false, donated = false))
        assertTrue(Donations.shouldPrompt(14, 0, off = false, donated = false))
        assertFalse(Donations.shouldPrompt(30, 14, off = false, donated = false))
        assertTrue(Donations.shouldPrompt(44, 14, off = false, donated = false))
        assertFalse(Donations.shouldPrompt(44, 0, off = false, donated = true))
    }

    @Test fun reportIds() {
        val id = Reports.newId()
        assertTrue(Reports.isId(id) && id.startsWith("HAB-"))
    }
}
