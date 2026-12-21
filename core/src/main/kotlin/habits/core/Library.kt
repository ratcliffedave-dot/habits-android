package habits.core

/**
 * The ready-made habits picked from two dropdowns (area, then habit). Names are generic and every amount
 * has a starting value the user changes to suit them (Dave, 21 Dec 2026: "let them put their own times in").
 * Sources: Coach.me top 101 habits, HabitNow presets, a keyword count of 2,510 habit-app Play reviews.
 * Period tracking is left to the Cycle app.
 */
data class LibHabit(
    val name: String,
    val area: String,
    val kind: Kind = Kind.YES_NO,
    val target: Double = 1.0,
    val unit: String = "",
    /** Step for the - and + buttons. */
    val step: Double = 1.0,
    /** Label above the target, such as "Time each day". */
    val label: String = "",
    val atMost: Boolean = false,
    val part: Part = Part.ANYTIME,
    val every: Every = Every.DAILY,
    val perWeek: Int = 3,
    val perDay: Int = 1,
)

object Library {
    const val FAITH = "Faith"

    private fun yes(n: String, a: String, part: Part = Part.ANYTIME, every: Every = Every.DAILY, perWeek: Int = 3, perDay: Int = 1) =
        LibHabit(n, a, part = part, every = every, perWeek = perWeek, perDay = perDay)

    private fun mins(n: String, a: String, m: Int, part: Part = Part.ANYTIME, every: Every = Every.DAILY, perWeek: Int = 3) =
        LibHabit(n, a, Kind.AMOUNT, m.toDouble(), "minutes", 5.0, "Time each day", part = part, every = every, perWeek = perWeek)

    private fun amount(n: String, a: String, t: Double, unit: String, step: Double, label: String, part: Part = Part.ANYTIME, every: Every = Every.DAILY) =
        LibHabit(n, a, Kind.AMOUNT, t, unit, step, label, part = part, every = every)

    private fun limit(n: String, a: String, t: Double, unit: String, step: Double) =
        LibHabit(n, a, Kind.AMOUNT, t, unit, step, "Limit each day", atMost = true)

    private fun quit(n: String, a: String) = LibHabit(n, a, Kind.QUIT, 0.0)

    val all: List<LibHabit> = buildList {
        val fit = "Fitness"
        add(amount("Walk", fit, 8000.0, "steps", 500.0, "Steps each day"))
        add(mins("Exercise", fit, 30))
        add(mins("Go to the gym", fit, 45, every = Every.PER_WEEK))
        add(LibHabit("Run", fit, Kind.AMOUNT, 5.0, "km", 0.5, "Distance each run", every = Every.PER_WEEK))
        add(mins("Walk for", fit, 30))
        add(mins("Swim", fit, 30, every = Every.PER_WEEK, perWeek = 2))
        add(LibHabit("Cycle", fit, Kind.AMOUNT, 10.0, "km", 1.0, "Distance each ride", every = Every.PER_WEEK))
        add(mins("Lift weights", fit, 45, every = Every.PER_WEEK))
        add(amount("Push-ups", fit, 20.0, "reps", 5.0, "Reps each day"))
        add(amount("Sit-ups or core", fit, 20.0, "reps", 5.0, "Reps each day"))
        add(mins("Stretch", fit, 10, part = Part.MORNING))
        add(mins("Yoga", fit, 20))
        add(mins("Sport or training session", fit, 60, every = Every.PER_WEEK, perWeek = 2))

        val hb = "Health and body"
        add(amount("Drink water", hb, 2.0, "litres", 0.25, "Amount each day"))
        add(yes("Take medication", hb, Part.MORNING))
        add(yes("Take vitamins", hb, Part.MORNING))
        add(yes("Brush teeth", hb, perDay = 2))
        add(yes("Floss", hb, Part.EVENING))
        add(yes("Skincare", hb, Part.EVENING))
        add(yes("Eat breakfast", hb, Part.MORNING))
        add(amount("Eat fruit and veg", hb, 5.0, "portions", 1.0, "Portions each day"))
        add(yes("Cook a meal", hb, Part.EVENING))
        add(yes("Bring lunch to work", hb, Part.MORNING, Every.DAYS))
        add(yes("Track food or calories", hb))
        add(yes("Weigh in", hb, Part.MORNING, Every.PER_WEEK, perWeek = 1))
        add(yes("Intermittent fasting", hb))
        add(yes("Good posture", hb))
        add(yes("Cold shower", hb, Part.MORNING))

        val sl = "Sleep"
        add(amount("Sleep", sl, 8.0, "hours", 0.5, "Hours each night"))
        add(yes("In bed by 11 pm", sl, Part.EVENING))
        add(yes("Wake up on time", sl, Part.MORNING))
        add(yes("Get up at the first alarm", sl, Part.MORNING))
        add(yes("No screens after 10 pm", sl, Part.EVENING))

        val mw = "Mind and wellbeing"
        add(mins("Meditate", mw, 10, part = Part.MORNING))
        add(mins("Breathing exercise", mw, 5))
        add(yes("Gratitude: 3 good things", mw, Part.EVENING))
        add(yes("Journal", mw, Part.EVENING))
        add(yes("Mood check-in", mw, Part.EVENING))
        add(yes("Affirmations", mw, Part.MORNING))
        add(mins("Time outside", mw, 20))
        add(yes("Stop and enjoy the moment", mw))
        add(mins("Phone-free time", mw, 60, part = Part.EVENING))

        val q = "Quit or cut down"
        add(quit("No alcohol", q))
        add(quit("No smoking or vaping", q))
        add(quit("No sweets or sugar", q))
        add(quit("No fizzy drinks", q))
        add(quit("No fast food or takeaway", q))
        add(limit("Less caffeine", q, 2.0, "cups at most", 1.0))
        add(quit("No nail biting", q))
        add(limit("Less social media", q, 30.0, "minutes at most", 5.0))
        add(quit("No gambling", q))
        add(quit("No porn", q))

        val lg = "Learning and growth"
        add(mins("Read", lg, 20, part = Part.EVENING))
        add(mins("Study", lg, 30))
        add(mins("Learn a language", lg, 15))
        add(mins("Practise an instrument", lg, 20))
        add(yes("Learn something new", lg))
        add(mins("Write", lg, 30))
        add(mins("Draw", lg, 20))
        add(mins("Listen to a podcast or audiobook", lg, 30))
        add(mins("Course or qualification work", lg, 30, every = Every.PER_WEEK))

        val wf = "Work and focus"
        add(yes("Plan the day: top 3", wf, Part.MORNING, Every.DAYS))
        add(yes("Write a to-do list", wf, Part.MORNING))
        add(yes("Inbox zero", wf, every = Every.DAYS))
        add(yes("No email before 9 am", wf, Part.MORNING, Every.DAYS))
        add(mins("Focus block", wf, 60, every = Every.DAYS))
        add(yes("Weekly review", wf, every = Every.PER_WEEK, perWeek = 1))
        add(yes("Tidy the desk", wf, Part.EVENING, Every.DAYS))

        val hc = "Home and chores"
        add(yes("Make the bed", hc, Part.MORNING))
        add(mins("Clean", hc, 15))
        add(yes("Declutter one thing", hc))
        add(yes("Laundry", hc, every = Every.PER_WEEK, perWeek = 2))
        add(yes("Washing up", hc, Part.EVENING))
        add(yes("Bins out", hc, Part.EVENING, Every.PER_WEEK, perWeek = 1))
        add(yes("Water the plants", hc, every = Every.EVERY_N))
        add(yes("Walk the dog", hc, perDay = 2))
        add(yes("Feed the pets", hc, perDay = 2))
        add(yes("Meal prep", hc, every = Every.PER_WEEK, perWeek = 1))

        val mo = "Money"
        add(amount("Save money", mo, 5.0, "pounds", 1.0, "Amount each day"))
        add(quit("No impulse buys", mo))
        add(yes("Track spending", mo, Part.EVENING))
        add(yes("Check the bank balance", mo, every = Every.PER_WEEK, perWeek = 1))
        add(quit("No takeaway coffee", mo))

        val pf = "People and family"
        add(yes("Call mum or dad", pf, every = Every.PER_WEEK, perWeek = 1))
        add(yes("Keep in touch with a friend", pf, every = Every.PER_WEEK, perWeek = 1))
        add(mins("Quality time with the children", pf, 30, part = Part.EVENING))
        add(yes("Tell my partner I love them", pf))
        add(yes("Family meal", pf, Part.EVENING))
        add(yes("Random act of kindness", pf))
        add(yes("Listen more than talk", pf))

        add(mins("Pray", FAITH, 10, part = Part.MORNING))
        add(mins("Read scripture", FAITH, 10))
        add(yes("Attend worship", FAITH, every = Every.PER_WEEK, perWeek = 1))
    }

    /** Area names in order. Faith is shown only if turned on in settings. */
    fun areas(faith: Boolean): List<String> = all.map { it.area }.distinct().filter { faith || it != FAITH }

    fun inArea(area: String) = all.filter { it.area == area }

    fun find(name: String): LibHabit? = all.firstOrNull { it.name == name }

    /** The name shown once the user has set their amount, such as "Walk 10,000 steps" or "Stretch 15 minutes". */
    fun fullName(l: LibHabit, target: Double): String = when {
        l.kind != Kind.AMOUNT -> l.name
        l.name == "Walk for" -> "Walk for ${Format.amount(target)} ${l.unit}"
        else -> "${l.name} ${Format.amount(target)} ${l.unit}"
    }
}

object Format {
    /** 8000 -> "8,000"; 2.5 -> "2.5"; 2.0 -> "2". */
    fun amount(x: Double): String {
        val r = Math.round(x * 100) / 100.0
        return if (r == Math.floor(r) && kotlin.math.abs(r) < 1e15) "%,d".format(java.util.Locale.UK, r.toLong())
        else "%,.2f".format(java.util.Locale.UK, r).trimEnd('0').trimEnd('.')
    }

    fun time(minute: Int): String = "%02d:%02d".format(java.util.Locale.UK, (minute / 60) % 24, minute % 60)
}
