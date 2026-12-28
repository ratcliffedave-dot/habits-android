package habits.core

import java.io.File
import java.io.FileOutputStream

/**
 * The habits file on the phone and its last good copy (reliability rules K1, K2). Every save is written to a
 * temporary file, forced onto the disk and then swapped in, with the copy before it kept as a .bak.
 * A file that can't be read is never thrown away or written over: it is kept aside under another name,
 * so a damaged file, or one from a newer version of the app, can still be recovered.
 */
class StoreFile(private val dir: File, private val now: () -> Long = System::currentTimeMillis) {
    private val file = File(dir, NAME)
    private val backup = File(dir, "$NAME.bak")

    /** Set by [load] if the data file was damaged and the last good copy was used instead. */
    var recoveredFromBackup = false
        private set

    /** Set by [load] if habit data was found but neither copy could be read. */
    var unreadable = false
        private set

    /** Whether the file on disk is one this class read or wrote successfully (only then may it replace the .bak). */
    private var mainIsGood = false

    fun load(): Store {
        recoveredFromBackup = false; unreadable = false; mainIsGood = false
        var found = false
        for (f in listOf(file, backup)) {
            if (!f.exists()) continue
            found = true
            try {
                val s = Backup.decode(f.readText())
                if (f == backup) recoveredFromBackup = true else mainIsGood = true
                return s
            } catch (e: Exception) {
                keepAside(f)
            }
        }
        unreadable = found
        return Store()
    }

    /** Copies a file that couldn't be read to "habits-unreadable-<time>-<name>", keeping the newest few. */
    private fun keepAside(f: File) {
        runCatching {
            f.copyTo(File(dir, "$KEPT${now()}-${f.name}"), overwrite = true)
            kept().drop(KEEP_ASIDE).forEach { it.delete() }
        }
    }

    /** Unreadable files kept aside, newest first. */
    fun kept(): List<File> = dir.listFiles { x -> x.name.startsWith(KEPT) }?.sortedByDescending { it.name }.orEmpty()

    fun save(s: Store) {
        val tmp = File(dir, "$NAME.tmp")
        // Force the bytes onto the disk before the swap, so a power cut can't leave an empty file under the real name.
        FileOutputStream(tmp).use { out ->
            out.write(Backup.encode(s).toByteArray())
            out.fd.sync()
        }
        // Only a copy known to be good may replace the last good copy.
        if (mainIsGood && file.exists()) file.copyTo(backup, overwrite = true)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Could not save" }
        }
        mainIsGood = true
    }

    companion object {
        const val NAME = "habits.json"
        private const val KEPT = "habits-unreadable-"
        private const val KEEP_ASIDE = 4
    }
}
