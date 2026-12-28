package habits.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import habits.core.Backup

/**
 * Daily automatic backup to a folder the user chose (on the phone, an SD card, or a cloud drive's folder),
 * so a lost or broken phone never means lost habits. Keeps the 7 newest backups and deletes older ones.
 */
class AutoBackup(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as HabitsApp
        val folder = app.settings.backupFolder ?: return Result.success()
        // Never let an empty list (a fresh install, or a data file that couldn't be read) push the real backups
        // out of the folder: with only the 7 newest kept, a week of empty ones would leave nothing to restore.
        if (app.repo.store.value.habits.isEmpty()) return Result.success()
        return try {
            Folder.write(applicationContext, Uri.parse(folder))
            app.settings.lastBackup = System.currentTimeMillis()
            app.settings.lastBackupError = null
            Result.success()
        } catch (e: Exception) {
            app.settings.lastBackupError = "The last automatic backup didn't work. Choose the backup folder again."
            Result.retry()
        }
    }

    companion object {
        const val NAME = "auto-backup"
    }
}

object Folder {
    private const val KEEP = 7

    /**
     * Writes today's backup into the folder and tidies old ones. The new file is written in full before today's
     * earlier one is removed (rule K2: never replace a good copy with one that might not finish).
     */
    fun write(context: Context, tree: Uri) {
        val app = context.applicationContext as HabitsApp
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = Backup.fileName(Repo.today())
        val stem = name.removeSuffix(".json")
        val earlierToday = children(context, tree).filter { it.second.startsWith(stem) }
        var doc = DocumentsContract.createDocument(resolver, parent, "application/json", name) ?: error("Could not create the backup file")
        try {
            resolver.openOutputStream(doc, "wt")!!.use { it.write(Backup.encode(app.repo.store.value).toByteArray()) }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, doc) } // don't leave half a file behind
            throw e
        }
        earlierToday.filter { it.first != doc }.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.first) } }
        // The folder may have named the new file "... (1).json" while the earlier one was still there: put the plain name back.
        runCatching { DocumentsContract.renameDocument(resolver, doc, name)?.let { doc = it } }
        val old = children(context, tree).filter { it.second.startsWith("BlueLiner-Habits-backup-") }.sortedByDescending { it.second }.drop(KEEP)
        old.forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.first) } }
    }

    private fun children(context: Context, tree: Uri): List<Pair<Uri, String>> {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = ArrayList<Pair<Uri, String>>()
        context.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) out += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)) to (c.getString(1) ?: "")
        }
        return out
    }
}
