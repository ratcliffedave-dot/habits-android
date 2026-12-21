package habits.app

import android.content.Context
import habits.core.Reminders

/** User choices, kept on the phone only. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun bool(key: String, def: Boolean) = prefs.getBoolean(key, def)
    private fun setBool(key: String, v: Boolean) = prefs.edit().putBoolean(key, v).apply()
    private fun int(key: String, def: Int) = prefs.getInt(key, def)
    private fun setInt(key: String, v: Int) = prefs.edit().putInt(key, v).apply()
    private fun str(key: String): String? = prefs.getString(key, null)
    private fun setStr(key: String, v: String?) = prefs.edit().putString(key, v).apply()

    /** Reminder-check items the user chose to leave as they are: they no longer light the menu dot. */
    var leftAsIs: Set<String>
        get() = (str("left_as_is") ?: "").split(',').filter { it.isNotBlank() }.toSet()
        set(v) = setStr("left_as_is", v.joinToString(","))

    var appLock: Boolean get() = bool("app_lock", false); set(v) = setBool("app_lock", v)

    /** Show the optional Faith area in the habit library. */
    var faith: Boolean get() = bool("faith", false); set(v) = setBool("faith", v)

    /** Show the current run of days on habits (hidden by default: strength is the main measure). */
    /** The little reward animation after logging (Dave, 21 Dec 2026). Can be turned off. */
    var celebrations: Boolean get() = bool("celebrations", true); set(v) = setBool("celebrations", v)
    var showStreaks: Boolean get() = bool("show_streaks", false); set(v) = setBool("show_streaks", v)

    var quietOn: Boolean get() = bool("quiet_on", true); set(v) = setBool("quiet_on", v)
    var quietFrom: Int get() = int("quiet_from", 22 * 60); set(v) = setInt("quiet_from", v)
    var quietTo: Int get() = int("quiet_to", 7 * 60); set(v) = setInt("quiet_to", v)
    val quiet get() = Reminders.Quiet(quietFrom, quietTo, quietOn)

    /** Snooze length in minutes. */
    var snooze: Int get() = int("snooze", 15); set(v) = setInt("snooze", v)

    /** Has the user seen the first-run screens. */
    var welcomed: Boolean get() = bool("welcomed", false); set(v) = setBool("welcomed", v)

    /** Folder (document-tree address) for the daily automatic backup, and its name to show. */
    var backupFolder: String? get() = str("backup_folder"); set(v) = setStr("backup_folder", v)
    var backupFolderName: String? get() = str("backup_folder_name"); set(v) = setStr("backup_folder_name", v)
    var lastBackup: Long get() = prefs.getLong("last_backup", 0); set(v) = prefs.edit().putLong("last_backup", v).apply()
    var lastBackupError: String? get() = str("last_backup_error"); set(v) = setStr("last_backup_error", v)

    /** Reports sent from this phone (JSON), so the app can say when each one is fixed. */
    var sentReports: String? get() = str("sent_reports"); set(v) = setStr("sent_reports", v)

    var donated: Boolean get() = bool("donated", false); set(v) = setBool("donated", v)

    /** Days the app has been opened, and when the donation card was last shown, for a gentle, rare prompt. */
    var daysUsed: Int get() = int("days_used", 0); set(v) = setInt("days_used", v)
    var lastUsedDay: Long get() = prefs.getLong("last_used_day", 0); set(v) = prefs.edit().putLong("last_used_day", v).apply()
    var donationPromptAt: Int get() = int("donation_prompt_at", 0); set(v) = setInt("donation_prompt_at", v)
    var donationPromptOff: Boolean get() = bool("donation_prompt_off", false); set(v) = setBool("donation_prompt_off", v)

    /** One-time tips already shown, by id. */
    fun tipSeen(id: String) = bool("tip_$id", false)
    fun markTip(id: String) = setBool("tip_$id", true)
}
