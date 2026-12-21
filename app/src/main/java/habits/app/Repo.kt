package habits.app

import android.content.Context
import habits.core.Backup
import habits.core.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * All habit data, in one JSON file in the app's private storage (reliability rules K1, K2):
 * every change is saved straight away, written to a temporary file first and then swapped in,
 * and the last good copy is kept as a .bak, so a crash or a full disk never loses the data.
 */
class Repo(private val context: Context) {
    private val dir = context.filesDir
    private val file = File(dir, "habits.json")
    private val backup = File(dir, "habits.json.bak")
    private val lock = Any()

    private val _store = MutableStateFlow(load())
    val store: StateFlow<Store> = _store

    /** Set if the data file was damaged and the last good copy was used instead. */
    var recoveredFromBackup = false
        private set

    private fun load(): Store {
        for (f in listOf(file, backup)) {
            if (!f.exists()) continue
            try {
                val s = Backup.decode(f.readText())
                if (f == backup) recoveredFromBackup = true
                return s
            } catch (e: Exception) {
                // Try the next copy.
            }
        }
        return Store()
    }

    /** Changes the data, saves it, and sets the reminders again. */
    fun update(change: (Store) -> Store): Store = synchronized(lock) {
        val before = _store.value
        val after = change(before)
        if (after != before) {
            save(after)
            _store.value = after
            Alarms.rescheduleAll(context, after)
        }
        after
    }

    /** Replaces everything (restore from a backup). */
    fun replace(s: Store) = update { s }

    private fun save(s: Store) {
        val tmp = File(dir, "habits.json.tmp")
        tmp.writeText(Backup.encode(s))
        if (file.exists()) file.copyTo(backup, overwrite = true)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Could not save" }
        }
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString().take(8)
        fun today(): Long = LocalDate.now().toEpochDay()
        fun nowMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
    }
}
