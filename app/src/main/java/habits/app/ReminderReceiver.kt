package habits.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import habits.core.Entry
import habits.core.Kind
import habits.core.Progress
import habits.core.RemAction
import habits.core.RemLog
import habits.core.Reminders

/** Shows reminders when their alarm fires, and handles the buttons on them. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as HabitsApp
        val repo = app.repo
        val id = intent.getStringExtra(Alarms.EXTRA_HABIT) ?: return
        val today = Repo.today()
        val minute = intent.getIntExtra(Alarms.EXTRA_MINUTE, Repo.nowMinute())

        if (intent.action == Alarms.ACTION_FIRE) {
            val planned = intent.getLongExtra(Alarms.EXTRA_AT, 0)
            if (planned > 0) FireLog.record(context, planned, System.currentTimeMillis())
            if (id == Alarms.TEST_ID) { Alarms.showTest(context); return }
            val s = repo.store.value
            val h = s.habits.firstOrNull { it.id == id }
            if (h != null && !h.paused) {
                val e = s.entry(id, today)
                val done = !Progress.countsByDefault(h) && Progress.isDone(h, e)
                if (!done && e?.skipped != true) Alarms.show(context, h, e)
            }
            Alarms.rescheduleAll(context, s)
            return
        }

        val h = repo.store.value.habits.firstOrNull { it.id == id } ?: return
        val action = when (intent.action) {
            Alarms.ACTION_DONE -> RemAction.DONE
            Alarms.ACTION_SKIP -> RemAction.SKIP
            Alarms.ACTION_SNOOZE -> RemAction.SNOOZE
            Alarms.ACTION_SLIP -> RemAction.DONE
            else -> RemAction.DISMISS
        }
        if (intent.action != Alarms.ACTION_DISMISS) NotificationManagerCompat.from(context).cancel(id.hashCode())
        repo.update { s ->
            val e = s.entry(id, today) ?: Entry(id, today)
            val changed = when (intent.action) {
                Alarms.ACTION_DONE -> when (h.kind) {
                    Kind.QUIT -> null // "Still going": nothing to log
                    Kind.AMOUNT -> e.copy(value = e.value + if (h.atMost) 1.0 else Reminders.stepPerReminder(h), skipped = false)
                    Kind.YES_NO -> e.copy(value = minOf(e.value + 1, h.schedule.perDay.toDouble()), skipped = false)
                }
                Alarms.ACTION_SLIP -> e.copy(value = e.value + 1, skipped = false)
                Alarms.ACTION_SKIP -> e.copy(skipped = true)
                else -> null
            }
            val withEntry = if (changed != null) s.withEntry(changed) else s
            withEntry.logReminder(RemLog(id, today, minute, action))
        }
        if (intent.action == Alarms.ACTION_SNOOZE) Alarms.snooze(context, id, app.settings.snooze)
    }
}

/** Records when each reminder was due and when it actually fired, for the reminder check ("13 of 14 on time"). */
object FireLog {
    private const val KEY = "fires"
    private const val KEEP = 40
    const val LATE_MS = 3 * 60_000L

    fun record(context: Context, planned: Long, actual: Long) {
        val p = context.getSharedPreferences("firelog", Context.MODE_PRIVATE)
        val list = (p.getString(KEY, "") ?: "").split(';').filter { it.isNotBlank() } + "$planned:$actual"
        p.edit().putString(KEY, list.takeLast(KEEP).joinToString(";")).apply()
    }

    /** (planned, actual) for the last 7 days. */
    fun recent(context: Context): List<Pair<Long, Long>> {
        val since = System.currentTimeMillis() - 7 * 86_400_000L
        val p = context.getSharedPreferences("firelog", Context.MODE_PRIVATE)
        return (p.getString(KEY, "") ?: "").split(';').mapNotNull {
            val parts = it.split(':')
            if (parts.size == 2) parts[0].toLongOrNull()?.let { a -> parts[1].toLongOrNull()?.let { b -> a to b } } else null
        }.filter { it.first >= since }
    }
}

/** Sets every reminder again after a restart, update, clock change or exact-alarm permission change. */
class RescheduleReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in actions) return
        val app = context.applicationContext as HabitsApp
        Alarms.rescheduleAll(context, app.repo.store.value)
    }
}
