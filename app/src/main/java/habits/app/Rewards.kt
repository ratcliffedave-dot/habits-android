package habits.app

import habits.core.Habit

/** The reward animation shown after logging (Dave, 21 Dec 2026): a picture that fits the activity, and a cheer. */
data class Celebration(val kind: RewardKind, val title: String, val line: String, val done: Boolean, val id: Long = System.nanoTime())

enum class RewardKind { WATER, RUN, WALK, SWIM, CYCLE, GYM, STRETCH, SLEEP, MIND, READ, LEARN, MUSIC, CREATE, FOOD, MEDS, CARE, CLEAN, PET, MONEY, PEOPLE, FAITH, WORK, STAR }

object Rewards {
    /** Picks the picture from the habit's name first, then its area. */
    fun kindFor(h: Habit): RewardKind {
        val n = h.name.lowercase()
        fun has(vararg w: String) = w.any { it in n }
        return when {
            has("water", "drink") -> RewardKind.WATER
            has("run", "jog") -> RewardKind.RUN
            has("dog") -> RewardKind.PET
            has("walk", "steps", "time outside") -> RewardKind.WALK
            has("swim") -> RewardKind.SWIM
            has("cycl", "bike") -> RewardKind.CYCLE
            has("gym", "weights", "push-up", "sit-up", "core", "workout", "exercise", "sport", "training") -> RewardKind.GYM
            has("stretch", "yoga", "posture") -> RewardKind.STRETCH
            has("sleep", "bed", "wake", "alarm") -> RewardKind.SLEEP
            has("meditat", "breath", "gratitude", "mood", "affirmation", "enjoy the moment") -> RewardKind.MIND
            has("read", "podcast", "audiobook") -> RewardKind.READ
            has("study", "learn", "course", "language") -> RewardKind.LEARN
            has("instrument", "music") -> RewardKind.MUSIC
            has("draw", "write", "journal") -> RewardKind.CREATE
            has("eat", "fruit", "cook", "meal", "lunch", "breakfast", "food") -> RewardKind.FOOD
            has("medication", "vitamin") -> RewardKind.MEDS
            has("teeth", "floss", "skin", "shower") -> RewardKind.CARE
            has("tidy", "clean", "laundry", "washing", "bins", "declutter", "make the bed", "plants") -> RewardKind.CLEAN
            has("pet", "feed the") -> RewardKind.PET
            has("money", "save", "spend", "bank", "buys", "coffee") -> RewardKind.MONEY
            has("pray", "scripture", "worship") -> RewardKind.FAITH
            has("focus", "inbox", "plan", "to-do", "review", "email") -> RewardKind.WORK
            else -> when (h.area) {
                "Fitness" -> RewardKind.GYM
                "Sleep" -> RewardKind.SLEEP
                "Mind and wellbeing" -> RewardKind.MIND
                "Learning and growth" -> RewardKind.LEARN
                "Work and focus" -> RewardKind.WORK
                "Home and chores" -> RewardKind.CLEAN
                "Money" -> RewardKind.MONEY
                "People and family" -> RewardKind.PEOPLE
                "Faith" -> RewardKind.FAITH
                "Health and body" -> RewardKind.CARE
                else -> RewardKind.STAR
            }
        }
    }

    private val cheers = listOf("Nice one!", "Logged. Keep it up!", "Every bit counts!", "Good work!", "That's the way!", "Brilliant!")

    /** A short cheer that changes as the day goes on, so it doesn't feel canned. */
    fun cheer(h: Habit, total: Double): String = cheers[((total * 4).toInt() + h.name.length) % cheers.size]
}
