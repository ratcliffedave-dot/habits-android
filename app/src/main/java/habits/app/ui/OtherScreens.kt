package habits.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import habits.app.Alarms
import habits.app.AppState
import habits.app.BuildConfig
import habits.app.Feedback
import habits.app.FireLog
import habits.app.Folder
import habits.app.Repo
import habits.app.Screen
import habits.core.Backup
import habits.core.Format
import habits.core.Goal
import habits.core.Progress
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun GoalsScreen(a: AppState) {
    val store by a.repo.store.collectAsState()
    val today = a.today.longValue
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Goal?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Goals", "${store.goals.size} goals", onAdd = { adding = true }, onMenu = { a.go(Screen.Menu) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (store.goals.isEmpty()) {
                Note("A goal is optional. It groups the habits that build towards it, such as \"Run 10 km\" or \"Sleep better\", and shows how they add up. Tap Add to make one, then link habits to it when you add or change them.")
            }
            store.goals.forEach { g ->
                val linked = store.habits.filter { it.goalId == g.id }
                val avg = if (linked.isEmpty()) 0 else linked.map { Progress.percent(Progress.strength(it, today, store.entriesFor(it.id))) }.average().toInt()
                Panel(Modifier.padding(bottom = 12.dp)) {
                    Column {
                        Text("Goal" + (g.by?.let { " · by " + LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK)) } ?: " · ongoing"), fontSize = 13.sp, color = Muted)
                        Text(g.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("${linked.size} habits · average strength $avg%", fontSize = 14.sp, color = Muted)
                        linked.forEach { h ->
                            Surface(onClick = { a.go(Screen.Detail(h.id)) }, color = MaterialTheme.colorScheme.surface, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(h.name, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                    Text("${Progress.percent(Progress.strength(h, today, store.entriesFor(h.id)))}%", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        TextButton(onClick = { deleting = g }) { Text("Delete goal", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        BottomTabs(a)
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false }, title = { Text("New goal") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal, such as Run 10 km") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { a.repo.update { it.copy(goals = it.goals + Goal(Repo.newId(), name.trim())) }; adding = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
    deleting?.let { g ->
        ConfirmDialog("Delete ${g.name}?", "Its habits are kept; they're just no longer linked to it.", "Delete",
            onConfirm = { a.repo.update { s -> s.copy(goals = s.goals - g, habits = s.habits.map { if (it.goalId == g.id) it.copy(goalId = null) else it }) } },
            onDismiss = { deleting = null })
    }
}

data class Check(val id: String, val ok: Boolean, val name: String, val sub: String, val fix: (() -> Unit)? = null)

/** The reminder settings that are off, by id, leaving out any the user chose to leave as they are. */
fun reminderProblems(c: android.content.Context, left: Set<String>): List<String> = buildList {
    if (!Alarms.notificationsAllowed(c)) add("notify")
    if (!Alarms.canExact(c)) add("exact")
    if (!Alarms.batteryUnrestricted(c)) add("battery")
}.filterNot { it in left }

/**
 * Whether the menu shows the amber dot (Dave, 21 Dec 2026: dots drive people crazy). Only when a habit actually
 * has a reminder, and only for problems the user hasn't chosen to leave as they are.
 */
@Composable
fun remindersNeedFix(a: AppState): Boolean {
    val c = LocalContext.current
    val store by a.repo.store.collectAsState()
    var problems by remember { mutableStateOf(emptyList<String>()) }
    LifecycleResumeEffect(Unit) {
        problems = reminderProblems(c, emptySet())
        onPauseOrDispose {}
    }
    val anyReminders = store.habits.any { !it.paused && (it.reminder.mode != habits.core.RemindMode.OFF || it.reminder.smart) }
    val left = a.settings.leftAsIs // read each time, so leaving one clears the dot straight away
    return anyReminders && problems.any { it !in left }
}

/** Opens the screen where the user sets Habits' battery use to Unrestricted, with a fallback that always exists. */
private fun openBatterySettings(c: android.content.Context) {
    val tries = listOf(
        // Android 12+: the app's own page has "App battery usage" > Unrestricted.
        Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)),
        Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
    for (i in tries) {
        if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

@Composable
fun MenuScreen(a: AppState) {
    val fix = remindersNeedFix(a)
    Column(Modifier.fillMaxSize()) {
        Header("BlueLiner Habits", "Settings and help", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MenuRow("Reminder check", if (fix) "Something may delay your reminders" else "Reminder settings checked", badge = if (fix) "To check" else null) { a.go(Screen.RemCheck) }
            MenuRow("Backup and export", backupLine(a)) { a.go(Screen.Backup) }
            MenuRow("Settings", "Quiet hours, app lock, streaks, Faith area") { a.go(Screen.Settings) }
            MenuRow("Report a problem or suggest an idea", "You see exactly what is sent") { a.go(Screen.Report) }
            MenuRow("Support BlueLiner", "Optional £1 to £5 donation") { a.go(Screen.Donate) }
            MenuRow("About", "Version ${BuildConfig.VERSION_NAME} · no account · data stays on this phone") { a.go(Screen.About) }
        }
    }
}

private fun backupLine(a: AppState): String {
    val st = a.settings
    st.lastBackupError?.let { return it }
    if (st.backupFolder == null) return "Not set up: choose a folder for daily backups"
    if (st.lastBackup == 0L) return "Daily backup to ${st.backupFolderName ?: "your folder"}"
    val t = java.time.Instant.ofEpochMilli(st.lastBackup).atZone(java.time.ZoneId.systemDefault())
    return "Last backup " + t.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.UK)) + " to " + (st.backupFolderName ?: "your folder")
}

/** Checks every setting that stops reminders and goes straight to the one to fix (top complaint about rivals). */
@Composable
fun RemCheckScreen(a: AppState) {
    val c = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }
    var tested by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(a.settings.leftAsIs) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val checks = remember(tick) {
        val fires = FireLog.recent(c)
        val onTime = fires.count { it.second - it.first <= FireLog.LATE_MS }
        listOf(
            Check("notify", Alarms.notificationsAllowed(c), "Notifications allowed", if (Alarms.notificationsAllowed(c)) "Habits can show reminders." else "Reminders can't show until you allow notifications.") {
                if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
                else c.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, c.packageName))
            },
            Check("exact", Alarms.canExact(c), "Alarms and reminders allowed", if (Alarms.canExact(c)) "Reminders come at the exact time, even in sleep mode." else "Without this, Android may send reminders a few minutes late. Tap Fix, then allow it.") {
                if (Build.VERSION.SDK_INT >= 31) c.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + c.packageName)))
            },
            Check("battery", Alarms.batteryUnrestricted(c), "Battery: " + if (Alarms.batteryUnrestricted(c)) "Unrestricted" else "Optimised",
                if (Alarms.batteryUnrestricted(c)) "The phone won't pause Habits." else "Most reminders still arrive on time. If any come late, tap Fix, then Battery (or App battery usage) and choose Unrestricted.") {
                openBatterySettings(c)
            },
            Check("oem", true, "Your phone maker's sleeping apps", "Some phones (Samsung, Xiaomi, Huawei and others) have their own list of apps put to sleep. If reminders are late, check Habits isn't on it: dontkillmyapp.com has steps for each make.") { open(c, "https://dontkillmyapp.com") },
            Check("ontime", fires.isEmpty() || onTime == fires.size, if (fires.isEmpty()) "No reminders in the last 7 days yet" else "Last 7 days: $onTime of ${fires.size} on time",
                if (fires.isEmpty() || onTime == fires.size) "Habits checks every reminder against when it was due." else "${fires.size - onTime} came more than 3 minutes late. Fix the items above, then send a test."),
        )
    }
    Column(Modifier.fillMaxSize()) {
        val open = checks.take(3).count { !it.ok && it.id !in left }
        Header("Reminder check", if (open == 0) "All good" else "$open to check", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Note("Phones can stop reminders to save battery. This screen checks every setting that matters and takes you straight to the one to fix.")
            checks.forEach { ch ->
                Panel(Modifier.padding(top = 12.dp), color = if (ch.ok) Color(0xFFEEF4EC) else if (ch.id in left) Color(0xFFEDEEF1) else Color(0xFFFCEBCF)) {
                  Column {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                            Surface(shape = CircleShape, color = if (ch.ok) Color(0xFF2E6B3A) else Color(0xFF8A5300), modifier = Modifier.size(28.dp)) {
                                Box(contentAlignment = Alignment.Center) { Text(if (ch.ok) "✓" else "!", color = Color.White, fontWeight = FontWeight.Bold) }
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(ch.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF14213D))
                            Text(ch.sub, fontSize = 13.sp, color = Color(0xFF3D4659))
                        }
                        if (!ch.ok && ch.fix != null && ch.id !in left) Button(onClick = ch.fix, modifier = Modifier.heightIn(min = 44.dp)) { Text("Fix") }
                        else if (ch.ok && ch.fix != null && ch.id == "oem") TextButton(onClick = ch.fix) { Text("Steps") }
                    }
                    if (!ch.ok && ch.id in listOf("notify", "exact", "battery")) {
                        if (ch.id in left) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("You chose to leave this as it is.", fontSize = 13.sp, color = Color(0xFF3D4659), modifier = Modifier.weight(1f))
                            TextButton(onClick = { left = left - ch.id; a.settings.leftAsIs = left }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Show again") }
                        } else TextButton(onClick = { left = left + ch.id; a.settings.leftAsIs = left }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Leave it as it is", color = Color(0xFF14213D)) }
                    }
                  }
                }
            }
            VSpace(18)
            BigButton(if (tested) "Test reminder coming in about 1 minute" else "Send a test reminder in 1 minute") { Alarms.test(c); tested = true }
        }
    }
}

@Composable
fun SettingsScreen(a: AppState, lockAvailable: Boolean) {
    val st = a.settings
    val c = LocalContext.current
    var lock by remember { mutableStateOf(st.appLock) }
    var faith by remember { mutableStateOf(st.faith) }
    var streaks by remember { mutableStateOf(st.showStreaks) }
    var cheers by remember { mutableStateOf(st.celebrations) }
    var quiet by remember { mutableStateOf(st.quietOn) }
    var from by remember { mutableIntStateOf(st.quietFrom) }
    var to by remember { mutableIntStateOf(st.quietTo) }
    var snooze by remember { mutableIntStateOf(st.snooze) }
    fun resched() = Alarms.rescheduleAll(c, a.repo.store.value)
    fun pick(initial: Int, done: (Int) -> Unit) = android.app.TimePickerDialog(c, { _, h, m -> done(h * 60 + m) }, initial / 60, initial % 60, true).show()
    Column(Modifier.fillMaxSize()) {
        Header("Settings", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            SwitchRow("Quiet hours", "No reminders between ${Format.time(from)} and ${Format.time(to)}", quiet) { quiet = it; st.quietOn = it; resched() }
            if (quiet) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("From ${Format.time(from)}") { pick(from) { m -> from = m; st.quietFrom = m; resched() } }
                LineButton("Until ${Format.time(to)}") { pick(to) { m -> to = m; st.quietTo = m; resched() } }
            }
            VSpace(8)
            Label("Snooze for", 8)
            Choices { listOf(10, 15, 30, 60).forEach { m -> Choice("$m minutes", snooze == m) { snooze = m; st.snooze = m } } }
            VSpace(12)
            SwitchRow("App lock", if (lockAvailable) "Uses your phone's fingerprint, face, PIN or pattern" else "Set a screen lock on your phone first", lock, enabled = lockAvailable) { lock = it; st.appLock = it }
            SwitchRow("Celebrations", "A little picture and a cheer each time you log something", cheers) { cheers = it; st.celebrations = it }
            SwitchRow("Show runs of days", "Habit strength is the main measure. Turn this on to also see your current run.", streaks) { streaks = it; st.showStreaks = it }
            SwitchRow("Faith area", "Adds prayer, scripture and worship to the habit list", faith) { faith = it; st.faith = it }
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(sub, fontSize = 13.sp, color = Muted)
        }
        Switch(checked = on, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun BackupScreen(a: AppState) {
    val c = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var pendingRestore by remember { mutableStateOf<habits.core.Store?>(null) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            a.settings.backupFolder = uri.toString()
            a.settings.backupFolderName = uri.lastPathSegment?.substringAfterLast(':')?.ifBlank { null } ?: "chosen folder"
            if (a.repo.store.value.habits.isEmpty()) {
                // Nothing to back up yet (for example a new phone): don't write an empty backup over the ones already there.
                a.settings.lastBackupError = null
                a.say("Folder chosen. Daily backups start once you have habits. To bring habits back from this folder, tap Restore from a backup.")
            } else runCatching { Folder.write(c, uri); a.settings.lastBackup = System.currentTimeMillis(); a.settings.lastBackupError = null }
                .onFailure { a.say("Couldn't write to that folder. Try another.") }
                .onSuccess { a.say("Backed up. It will back up every day.") }
            a.app.scheduleBackup(); refresh++
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.encode(a.repo.store.value).toByteArray()) } }
            .onSuccess { a.say("Backup saved") }.onFailure { a.say("The backup couldn't be saved there. Try another place.") }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) runCatching { c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.entriesCsv(a.repo.store.value).toByteArray()) } }
            .onSuccess { a.say("Spreadsheet saved") }.onFailure { a.say("The file couldn't be saved there.") }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { Backup.decode(c.contentResolver.openInputStream(uri)!!.use { readCapped(it) }) }
            .onSuccess { pendingRestore = it }.onFailure { a.say(it.message ?: "That file couldn't be read.") }
    }
    Column(Modifier.fillMaxSize()) {
        Header("Backup and export", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            key(refresh) { Panel { Text(backupLine(a), fontSize = 15.sp) } }
            VSpace(8)
            Note("Choose a folder once (on the phone, an SD card, or a Google Drive folder) and Habits backs up there every day, keeping the last 7. If your phone is lost, install Habits again and restore.")
            VSpace(12)
            BigButton(if (a.settings.backupFolder == null) "Choose a backup folder" else "Change backup folder") { folder.launch(null) }
            VSpace(12)
            LineButton("Save a backup now", Modifier.fillMaxWidth()) { save.launch(Backup.fileName(Repo.today())) }
            VSpace(8)
            LineButton("Restore from a backup", Modifier.fillMaxWidth()) { restore.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }
            VSpace(8)
            LineButton("Export a spreadsheet (CSV)", Modifier.fillMaxWidth()) { csv.launch("BlueLiner-Habits-${LocalDate.now()}.csv") }
            VSpace(8)
            LineButton("Copy this week's summary", Modifier.fillMaxWidth()) {
                c.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Habits summary", Backup.weeklySummary(a.repo.store.value, Repo.today())))
                a.say("Summary copied. Paste it anywhere.")
            }
        }
    }
    pendingRestore?.let { s ->
        ConfirmDialog("Restore this backup?", "It has ${s.habits.size} habits. It replaces what's on this phone now. You can undo straight afterwards.", "Restore",
            onConfirm = { val before = a.repo.store.value; a.repo.replace(s); a.sayUndo("Restored ${s.habits.size} habits", before) }, onDismiss = { pendingRestore = null })
    }
}

/** Reads a file picked for restore, refusing anything far too big to be a habits backup rather than running out of memory. */
private fun readCapped(input: java.io.InputStream, max: Int = 25_000_000): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
        require(out.size() <= max) { "This file isn't a BlueLiner Habits backup: it's too big." }
    }
    return out.toByteArray().decodeToString()
}

@Composable
private fun key(k: Any, content: @Composable () -> Unit) = androidx.compose.runtime.key(k) { content() }

@Composable
fun ReportScreen(a: AppState) {
    val c = LocalContext.current
    var kind by remember { mutableStateOf("Problem") }
    var text by remember { mutableStateOf("") }
    var details by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        Header("Report a problem or idea", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Choices { listOf("Problem", "Idea").forEach { k -> Choice(k, kind == k) { kind = k } } }
            VSpace(12)
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(if (kind == "Problem") "What went wrong?" else "What would make it better?") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = details, onCheckedChange = { details = it })
                Text("Include app version and phone model")
            }
            if (details) Note(Feedback.details())
            Note("This opens your email app with the message ready, to ${c.getString(habits.app.R.string.feedback_email)}. Nothing is sent until you press send. We use your feedback to improve our service.", Modifier.padding(top = 8.dp))
            VSpace(16)
            BigButton("Write the email", enabled = text.isNotBlank()) {
                val ref = Feedback.send(c, a.settings, kind, text, details)
                if (ref == null) a.say("No email app found. Email ${c.getString(habits.app.R.string.feedback_email)}") else { a.back(); a.say("Reference $ref") }
            }
        }
    }
}

@Composable
fun DonateScreen(a: AppState, activity: android.app.Activity) {
    LaunchedEffect(Unit) { a.billing.connect() }
    a.billing.message?.let { m -> LaunchedEffect(m) { a.say(m); a.billing.message = null } }
    Column(Modifier.fillMaxSize()) {
        Header("Support BlueLiner", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("We want to keep this app free, with no ads, no subscriptions and nothing locked. If it's helped you, a small donation keeps us working and making more apps.", fontSize = 16.sp)
            VSpace(16)
            habits.app.Billing.DONATIONS.forEach { id ->
                BigButton("Donate ${a.billing.price(id)}") { a.billing.buy(activity, id) }
                VSpace(8)
            }
            Note("Payments go through Google Play. Donating changes nothing in the app: everything is already yours.")
        }
    }
}

@Composable
fun AboutScreen(a: AppState) {
    val c = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Header("About", null, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("BlueLiner Habits", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · by BlueLiner Apps", color = Muted)
            VSpace(12)
            Text("Free, with no ads, no subscriptions, no account and no limits on habits. Your habits stay on this phone. The app only goes online for optional Google Play donations, and links only open when you tap them.", fontSize = 15.sp)
            VSpace(12)
            Text("Habit strength is worked out like Loop Habit Tracker's score. Review questions and signposts come from NHS, NICE and other trusted sources, checked ${habits.core.Review.content.checked}. General tips, not medical advice.", fontSize = 15.sp)
            VSpace(12)
            Text("Open source under the GNU GPL version 3. The BlueLiner name and icons are not covered by that licence.", fontSize = 15.sp)
            TextButton(onClick = { open(c, "https://github.com/ratcliffedave-dot/habits-android") }) { Text("See the code") }
        }
    }
}

/** First run: three short screens, no manual needed (design decision: setup with no instruction manual). */
@Composable
fun WelcomeScreen(a: AppState) {
    var page by remember { mutableIntStateOf(0) }
    val pages = listOf(
        "Build habits that stick" to "Tick habits off in one tap. Pick from 93 ready-made habits or make your own, with your own amounts.",
        "Strength, not streaks" to "Your habit strength grows as you go. Miss a day and it dips a little; it never resets to zero. Skip or rest days never count against you.",
        "Private and free" to "No account, no ads, no subscriptions. Everything stays on this phone. Choose a backup folder so you never lose your progress.",
    )
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(pages[page].first, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        VSpace(12)
        Text(pages[page].second, fontSize = 18.sp, lineHeight = 26.sp)
        VSpace(32)
        BigButton(if (page < 2) "Next" else "Add your first habit") {
            if (page < 2) page++ else { a.settings.welcomed = true; a.stack.clear(); a.stack.add(Screen.Today); a.go(Screen.Edit(null)) }
        }
        TextButton(onClick = { a.settings.welcomed = true; a.stack.clear(); a.stack.add(Screen.Today) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
    }
}
