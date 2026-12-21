package habits.core

/** When to show the gentle donation card: rarely, never before the app has proved useful, never after a donation. */
object Donations {
    const val FIRST_AFTER = 14
    const val THEN_EVERY = 30

    fun shouldPrompt(uses: Int, lastPromptAt: Int, off: Boolean, donated: Boolean): Boolean = when {
        off || donated -> false
        uses < FIRST_AFTER -> false
        lastPromptAt == 0 -> true
        else -> uses - lastPromptAt >= THEN_EVERY
    }
}
