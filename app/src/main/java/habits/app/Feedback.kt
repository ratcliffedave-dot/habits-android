package habits.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import habits.core.Reports
import habits.core.SentReport

/**
 * In-app "Report a problem": opens the user's own email app, so the app itself needs no internet.
 * Each report gets a reference such as HAB-7F3K, kept on the phone, so the app can tell the user
 * when an update fixes it (see res/raw/fixed_reports.txt).
 */
object Feedback {
    fun details(): String =
        "App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    fun sent(settings: Settings): List<SentReport> = Reports.decode(settings.sentReports)

    /** Opens the email app with the report. Returns the reference, or null if the phone has no email app. */
    fun send(context: Context, settings: Settings, kind: String, message: String, includeDetails: Boolean): String? {
        val history = sent(settings)
        val id = Reports.newId(taken = history.map { it.id })
        val address = context.getString(R.string.feedback_email)
        val body = buildString {
            append(message.trim())
            append("\n\n---\nReference: ").append(id)
            if (includeDetails) append("\n").append(details())
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
            putExtra(Intent.EXTRA_SUBJECT, "${context.getString(R.string.app_name)} ${kind.lowercase()} $id")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        return try {
            context.startActivity(intent)
            settings.sentReports = Reports.encode(history + SentReport(id, kind, System.currentTimeMillis(), Reports.summary(message)))
            id
        } catch (e: ActivityNotFoundException) {
            null
        }
    }

    /** Reports from this phone fixed in this version that the user has not been told about yet. */
    fun newlyFixed(context: Context, settings: Settings): List<SentReport> {
        val fixed = context.resources.openRawResource(R.raw.fixed_reports).bufferedReader().use { Reports.parseFixed(it.readLines()) }
        return Reports.newlyFixed(sent(settings), fixed)
    }

    fun markTold(settings: Settings, told: List<SentReport>) {
        settings.sentReports = Reports.encode(Reports.markTold(sent(settings), told))
    }
}
