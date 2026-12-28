package habits.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import habits.core.Entry
import habits.core.Format
import habits.core.Habit
import habits.core.Kind
import habits.core.Reminders
import habits.core.Store
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reminders that actually fire (the top complaint about rival apps). One alarm per habit, set for its next
 * reminder and set again after every reminder, tick, change, restart, update and clock change.
 * Exact alarms are used when the user has allowed them; otherwise Android's nearest allowed time.
 */
object Alarms {
    const val CHANNEL = "reminders"
    const val ACTION_FIRE = "habits.FIRE"
    const val ACTION_DONE = "habits.DONE"
    const val ACTION_SKIP = "habits.SKIP"
    const val ACTION_SNOOZE = "habits.SNOOZE"
    const val ACTION_DISMISS = "habits.DISMISS"
    const val ACTION_SLIP = "habits.SLIP"
    const val EXTRA_HABIT = "habit"
    const val EXTRA_AT = "at"
    const val EXTRA_MINUTE = "minute"

    fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    fun notificationsAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, "Habit reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Reminders for your habits, with Done, Skip and Snooze buttons"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun code(habitId: String, slot: Int) = habitId.hashCode() * 8 + slot

    fun pending(context: Context, action: String, habitId: String, slot: Int, extras: Intent.() -> Unit = {}): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_HABIT, habitId).apply(extras)
        return PendingIntent.getBroadcast(context, code(habitId, slot), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun millis(day: Long, minute: Int): Long =
        // By the clock, not minutes after midnight: on the days the clocks change, 08:00 must still mean 08:00.
        LocalDate.ofEpochDay(day).atTime((minute / 60).coerceIn(0, 23), minute % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun set(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        try {
            if (canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun rescheduleAll(context: Context, store: Store) {
        val settings = Settings(context)
        val am = context.getSystemService(AlarmManager::class.java)
        val today = Repo.today()
        val now = Repo.nowMinute()
        // Cancel alarms of deleted habits is handled by cancel() when deleting; here we (re)set every habit.
        for (h in store.habits) {
            val pi = pending(context, ACTION_FIRE, h.id, 0)
            val next = Reminders.next(h, today, now, store.entriesFor(h.id), settings.quiet)
            if (next == null) { am.cancel(pi); continue }
            val at = millis(next.first, next.second)
            set(context, at, pending(context, ACTION_FIRE, h.id, 0) { putExtra(EXTRA_AT, at); putExtra(EXTRA_MINUTE, next.second) })
        }
    }

    fun cancel(context: Context, habitId: String) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context, ACTION_FIRE, habitId, 0))
        am.cancel(pending(context, ACTION_FIRE, habitId, 1))
        NotificationManagerCompat.from(context).cancel(habitId.hashCode())
    }

    fun snooze(context: Context, habitId: String, minutes: Int) {
        val at = System.currentTimeMillis() + minutes * 60_000L
        set(context, at, pending(context, ACTION_FIRE, habitId, 1) { putExtra(EXTRA_AT, at); putExtra(EXTRA_MINUTE, Repo.nowMinute() + minutes) })
    }

    /** A test reminder in about a minute, from the reminder check screen. */
    fun test(context: Context) {
        val at = System.currentTimeMillis() + 60_000L
        set(context, at, pending(context, ACTION_FIRE, TEST_ID, 0) { putExtra(EXTRA_AT, at) })
    }

    const val TEST_ID = "test-reminder"

    /** The label on the Done button: "+ 0.25 litres" for amounts, "Done" otherwise. */
    fun doneLabel(h: Habit): String = when (h.kind) {
        Kind.AMOUNT -> if (h.atMost) "+ 1 ${h.unit.removeSuffix(" at most")}" else "+ ${Format.amount(habits.core.Routine.quickAmount(h))} ${h.unit}"
        Kind.QUIT -> "Still going"
        Kind.YES_NO -> "Done"
    }

    fun show(context: Context, h: Habit, e: Entry?) {
        if (!notificationsAllowed(context)) return
        val open = PendingIntent.getActivity(
            context, code(h.id, 2), Intent(context, MainActivity::class.java).putExtra(EXTRA_HABIT, h.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val minute = Repo.nowMinute()
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF1D3A6E.toInt())
            .setContentTitle(h.name)
            .setContentText(Reminders.progressText(h, e))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDeleteIntent(pending(context, ACTION_DISMISS, h.id, 3) { putExtra(EXTRA_MINUTE, minute) })
            .addAction(0, doneLabel(h), pending(context, ACTION_DONE, h.id, 4) { putExtra(EXTRA_MINUTE, minute) })
        if (h.kind == Kind.QUIT) b.addAction(0, "Log a slip", pending(context, ACTION_SLIP, h.id, 5) { putExtra(EXTRA_MINUTE, minute) })
        else b.addAction(0, "Skip today", pending(context, ACTION_SKIP, h.id, 5) { putExtra(EXTRA_MINUTE, minute) })
        b.addAction(0, "Snooze", pending(context, ACTION_SNOOZE, h.id, 6) { putExtra(EXTRA_MINUTE, minute) })
        try {
            NotificationManagerCompat.from(context).notify(h.id.hashCode(), b.build())
        } catch (e: SecurityException) {
            // Notifications were turned off between the check and now.
        }
    }

    fun showTest(context: Context) {
        if (!notificationsAllowed(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF1D3A6E.toInt())
            .setContentTitle("Test reminder")
            .setContentText("Reminders are working on this phone.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try { NotificationManagerCompat.from(context).notify(TEST_ID.hashCode(), n) } catch (e: SecurityException) {}
    }
}
