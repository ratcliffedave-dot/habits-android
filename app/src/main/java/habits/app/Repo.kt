package habits.app

import android.content.Context
import habits.core.Store
import habits.core.StoreFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * All habit data, in one JSON file in the app's private storage (reliability rules K1, K2):
 * every change is saved straight away, written to a temporary file first and then swapped in,
 * and the last good copy is kept as a .bak, so a crash or a full disk never loses the data.
 * A file that can't be read is never thrown away or written over (see [StoreFile]).
 */
class Repo(private val context: Context) {
    private val files = StoreFile(context.filesDir)
    private val lock = Any()

    private val _store = MutableStateFlow(files.load())
    val store: StateFlow<Store> = _store

    /** What to tell the user once after a start where the data file had a problem, or null. */
    fun startNotice(): String? = when {
        files.unreadable -> "Your habits couldn't be read on this start, so the list is empty. Nothing has been deleted: the file is kept on the phone. " +
            "If you have a backup, restore it from Menu > Backup and export. Otherwise please report this from the menu."
        files.recoveredFromBackup -> "The habits file was damaged, so the copy saved just before it was used. Please check your most recent tick or log."
        else -> null
    }

    /** Changes the data, saves it, and sets the reminders again. */
    fun update(change: (Store) -> Store): Store = synchronized(lock) {
        val before = _store.value
        val after = change(before)
        if (after != before) {
            files.save(after)
            _store.value = after
            Alarms.rescheduleAll(context, after)
        }
        after
    }

    /** Replaces everything (restore from a backup). */
    fun replace(s: Store) = update { s }

    companion object {
        fun newId(): String = UUID.randomUUID().toString().take(8)
        fun today(): Long = LocalDate.now().toEpochDay()
        fun nowMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
    }
}
