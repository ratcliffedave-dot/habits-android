package habits.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Idea(val id: String, val t: String, val why: String, val act: String? = null)

@Serializable
data class PathOption(val label: String, val ideas: List<Idea>)

@Serializable
data class Path(val q: String, val options: List<PathOption>)

@Serializable
data class Reason(val id: String, val label: String, val `for`: String)

@Serializable
data class Link(val t: String, val d: String, val url: String)

@Serializable
data class Helpline(val name: String, val number: String, val hours: String = "")

@Serializable
data class Topic(
    val links: List<Link> = emptyList(),
    val phrases: List<String> = emptyList(),
    val helplines: List<Helpline> = emptyList(),
    val safety: List<String> = emptyList(),
    val facts: List<String> = emptyList(),
    /** Too specialist for the app: give a search phrase only, no tips (Dave, 21 Dec 2026). */
    val specialist: Boolean = false,
)

@Serializable
data class Content(
    val checked: String,
    val note: String = "",
    val reasons: List<Reason>,
    val paths: Map<String, Path>,
    val areaPaths: Map<String, Map<String, Path>> = emptyMap(),
    val topics: Map<String, Topic>,
)

/** What the "Read up on it" card shows. */
data class ReadUp(
    val links: List<Link>,
    val phrases: List<String>,
    val helplines: List<Helpline>,
    val safety: List<String>,
    val facts: List<String>,
)

/**
 * The smart review: notices when a habit slips, spots patterns in this phone's own data, asks "What got in the way?",
 * digs one level deeper, and offers ideas plus places to read up. Everything is worked out on the phone from a
 * question tree that ships with the app; no AI and no internet are needed.
 */
object Review {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Content = json.decodeFromString(Content.serializer(), text)

    /** The content that ships in the app. */
    val content: Content by lazy {
        val stream = Review::class.java.getResourceAsStream("/habits/content.json") ?: error("content.json missing")
        stream.bufferedReader().use { parse(it.readText()) }
    }

    fun isQuit(h: Habit) = h.kind == Kind.QUIT || (h.kind == Kind.AMOUNT && h.atMost)

    fun reasons(h: Habit, c: Content = content): List<Reason> =
        c.reasons.filter { it.`for` == "all" || (it.`for` == "quit") == isQuit(h) }

    fun path(h: Habit, reasonId: String, c: Content = content): Path? {
        val p = c.areaPaths[h.area]?.get(reasonId) ?: c.paths[reasonId] ?: return null
        val name = h.name.replaceFirstChar { it.lowercase() }
        return p.copy(options = p.options.map { o -> o.copy(ideas = o.ideas.map { it.copy(t = it.t.replace("{habit}", name), why = it.why.replace("{habit}", name)) }) })
    }

    /** Which signpost topic fits the habit. Quit habits go by what is being stopped; others by area. */
    fun topicFor(h: Habit): String {
        val n = (h.name + " " + h.area).lowercase()
        if (isQuit(h)) return when {
            "smok" in n || "vap" in n || "cigar" in n || "nicotine" in n -> "smoking"
            "alcohol" in n || "drink" in n && "fizzy" !in n -> "alcohol"
            "gambl" in n || "bet" in n -> "gambling"
            "social media" in n || "screen" in n || "phone" in n -> "screen"
            "sugar" in n || "sweet" in n || "fizzy" in n || "fast food" in n || "takeaway" in n && "coffee" !in n -> "sugar"
            "caffeine" in n || "coffee" in n -> "caffeine"
            "impulse" in n -> "money"
            else -> "quit"
        }
        return when (h.area) {
            "Fitness" -> "fitness"
            "Health and body" -> "health"
            "Sleep" -> "sleep"
            "Mind and wellbeing" -> "mind"
            "Learning and growth" -> "learning"
            "Work and focus" -> "focus"
            "Home and chores" -> "home"
            "Money" -> "money"
            "People and family" -> "people"
            Library.FAITH -> "faith"
            else -> when {
                "run" in n || "walk" in n || "gym" in n || "exercise" in n -> "fitness"
                "sleep" in n || "bed" in n -> "sleep"
                else -> "mind"
            }
        }
    }

    fun readUp(h: Habit, reasonId: String?, c: Content = content): ReadUp {
        val topics = buildList {
            if (reasonId == "mood") add("mood")
            add(topicFor(h))
            val n = h.name.lowercase()
            if (listOf("weigh", "calorie", "fasting", "track food").any { it in n }) add("eating")
        }.distinct().mapNotNull { c.topics[it] }
        val safety = topics.flatMap { it.safety }.distinct()
        return ReadUp(
            links = topics.flatMap { it.links }.distinctBy { it.url }.take(4),
            phrases = topics.flatMap { it.phrases }.distinct().take(3),
            helplines = topics.flatMap { it.helplines }.distinctBy { it.number },
            safety = safety,
            facts = topics.flatMap { it.facts }.distinct(),
        )
    }

    // ---- Noticing a slip ----

    /** Days a habit must have run before it can be reviewed, and days between reviews of the same habit. */
    const val MIN_AGE = 7
    const val QUIET_DAYS = 7

    data class Slip(val habit: Habit, val strengthNow: Int, val strengthBefore: Int, val missed: Int)

    /**
     * A habit has slipped when, over the last 7 days, it missed at least 2 due days, or its strength fell by
     * 5 points or more. Quit habits slip when 2 or more slips were logged. Paused, new and recently reviewed
     * habits are left alone.
     */
    fun slip(h: Habit, today: Long, entries: Map<Long, Entry>, reviewedOn: Long?): Slip? {
        if (h.paused || today - h.created < MIN_AGE) return null
        if (reviewedOn != null && today - reviewedOn < QUIET_DAYS) return null
        val days = (today - 7) until today
        val missed = if (isQuit(h)) days.count { Progress.fraction(h, entries[it]) < 1.0 && entries[it]?.skipped != true }
        else days.count { Progress.state(h, it, today, entries) == DayState.MISSED }
        val now = Progress.percent(Progress.strength(h, today - 1, entries))
        val before = Progress.percent(Progress.strength(h, today - 8, entries))
        return if (missed >= 2 || before - now >= 5) Slip(h, now, before, missed) else null
    }

    private val dayNames = listOf("Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays", "Saturdays", "Sundays")

    /** Plain-English patterns from this phone's own data, such as "You miss Run mostly on Mondays and Thursdays." */
    fun patterns(h: Habit, today: Long, entries: Map<Long, Entry>, log: List<RemLog>): List<String> {
        val out = ArrayList<String>()
        val from = maxOf(h.created, today - 42)
        val misses = IntArray(8)
        val due = IntArray(8)
        for (d in from until today) {
            val st = Progress.state(h, d, today, entries)
            val bad = if (isQuit(h)) Progress.fraction(h, entries[d]) < 1.0 && entries[d]?.skipped != true else st == DayState.MISSED
            if (st == DayState.MISSED || st == DayState.DONE || st == DayState.PARTLY || bad) due[d.weekday()]++
            if (bad) misses[d.weekday()]++
        }
        val worst = (1..7).filter { misses[it] >= 2 && due[it] > 0 && misses[it] * 2 >= due[it] }.sortedByDescending { misses[it] }.take(2).sorted()
        if (worst.isNotEmpty()) {
            val names = worst.joinToString(" and ") { dayNames[it - 1] }
            out += if (isQuit(h)) "Slips happen mostly on $names." else "You miss ${h.name} mostly on $names."
        }
        val recent = log.filter { it.habitId == h.id && it.day >= today - 7 }
        val dismissed = recent.count { it.action == RemAction.DISMISS || it.action == RemAction.SNOOZE }
        if (recent.size >= 3 && dismissed * 2 >= recent.size) {
            val minute = recent.groupBy { it.minute }.maxByOrNull { it.value.size }?.key
            val at = minute?.let { " at ${Format.time(it)}" } ?: ""
            out += "You put off the reminder$at on $dismissed of the last ${recent.size} times."
        }
        return out
    }

    // ---- Acting on an idea ----

    /** "Make it smaller": halves the target (or for yes/no, nothing to change), rounded to the habit's sensible step. */
    fun smaller(h: Habit): Habit = when {
        h.kind != Kind.AMOUNT || h.atMost -> h
        else -> {
            val step = Library.all.firstOrNull { h.name.startsWith(it.name) }?.step ?: 1.0
            val half = maxOf(step, Math.round(h.target / 2 / step) * step)
            h.copy(target = half, name = renameForTarget(h, half))
        }
    }

    /** Keeps names like "Walk 8,000 steps" in step with a new target. */
    fun renameForTarget(h: Habit, newTarget: Double): String {
        val old = Format.amount(h.target)
        return if (h.name.contains(old)) h.name.replace(old, Format.amount(newTarget)) else h.name
    }

    /** "Cut down first": turns a quit habit into a daily limit that the user lowers week by week. */
    fun toLimit(h: Habit, startLimit: Double, unit: String): Habit =
        h.copy(kind = Kind.AMOUNT, atMost = true, target = startLimit, unit = unit)

    /** Tried ideas due for "Did it help?": chosen 14 or more days ago and not yet answered. */
    fun dueCheck(tried: List<Tried>, today: Long): List<Tried> = tried.filter { it.helped == null && today - it.day >= 14 }
}
