package habits.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class HabitsApp : Application() {
    lateinit var repo: Repo
        private set
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        repo = Repo(this)
        Alarms.createChannel(this)
        Alarms.rescheduleAll(this, repo.store.value)
        scheduleBackup()
    }

    /** The daily automatic backup to the user's chosen folder (only runs once a folder is chosen). */
    fun scheduleBackup() {
        val wm = WorkManager.getInstance(this)
        if (settings.backupFolder == null) {
            wm.cancelUniqueWork(AutoBackup.NAME)
            return
        }
        val req = PeriodicWorkRequestBuilder<AutoBackup>(1, TimeUnit.DAYS).build()
        wm.enqueueUniquePeriodicWork(AutoBackup.NAME, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
