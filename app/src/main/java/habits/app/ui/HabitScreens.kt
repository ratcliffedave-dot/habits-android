package habits.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import habits.app.AppState
import habits.app.Repo
import habits.app.Screen
import habits.core.DayState
import habits.core.Every
import habits.core.Format
import habits.core.Entry
import habits.core.Habit
import habits.core.Kind
import habits.core.Progress
import habits.core.Reminders
import habits.core.RemindMode
import habits.core.Review
import habits.core.Routine
import habits.core.weekStart
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

fun scheduleText(h: Habit): String = when (h.schedule.every) {
    Every.DAILY -> if (h.schedule.perDay > 1) "${h.schedule.perDay} times a day" else "Every day"
    Every.DAYS -> if (h.schedule.days == setOf(1, 2, 3, 4, 5)) "Weekdays" else h.schedule.days.sorted().joinToString(", ") { dayNames[it - 1] }
    Every.PER_WEEK -> "${h.schedule.perWeek} times a week"
    Every.EVERY_N -> "Every ${h.schedule.everyDays} days"
}

fun reminderText(h: Habit): String = when (h.reminder.mode) {
    RemindMode.OFF -> "No reminder"
    RemindMode.ONCE -> "Reminder ${Format.time(h.reminder.times.first())}"
    RemindMode.TIMES -> "Reminders " + h.reminder.times.sorted().joinToString(", ") { Format.time(it) }
    RemindMode.EVERY -> "Every ${h.reminder.everyHours} hours, ${Format.time(h.reminder.from)} to ${Format.time(h.reminder.to)}"
}

@Composable
fun HabitsScreen(a: AppState) {
    val store by a.repo.store.collectAsState()
    val today = a.today.longValue
    val list = store.habits.sortedWith(compareBy({ it.paused }, { it.order }))
    Column(Modifier.fillMaxSize()) {
        Header("Habits", "${store.habits.size} habits", onAdd = { a.go(Screen.Edit(null)) }, onMenu = { a.go(Screen.Menu) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (list.isEmpty()) Note("No habits yet. Tap Add to pick one.", Modifier.padding(16.dp))
            list.forEachIndexed { i, h ->
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { a.go(Screen.Detail(h.id)) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        Text(h.name, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                        Text((if (h.paused) "Paused · " else "") + scheduleText(h) + " · " + h.part.label, fontSize = 13.sp, color = Muted)
                    }
                    Text("${Progress.percent(Progress.strength(h, today, store.entriesFor(h.id)))}%", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    IconButton(onClick = { move(a, h, -1) }, enabled = i > 0, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.KeyboardArrowUp, "Move ${h.name} up") }
                    IconButton(onClick = { move(a, h, 1) }, enabled = i < list.lastIndex, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "Move ${h.name} down") }
                }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            }
            Note("Use the arrows to change the order. Paused habits sit at the bottom.", Modifier.padding(16.dp))
        }
        BottomTabs(a)
    }
}

private fun move(a: AppState, h: Habit, by: Int) = a.repo.update { s ->
    val list = s.habits.sortedWith(compareBy({ it.paused }, { it.order })).toMutableList()
    val i = list.indexOfFirst { it.id == h.id }
    val j = i + by
    if (i < 0 || j !in list.indices) return@update s
    list.add(j, list.removeAt(i))
    val order = list.mapIndexed { n, x -> x.id to n }.toMap()
    s.copy(habits = s.habits.map { it.copy(order = order.getValue(it.id)) })
}

@Composable
fun DetailScreen(a: AppState, id: String) {
    val store by a.repo.store.collectAsState()
    val h = store.habits.firstOrNull { it.id == id } ?: return
    val today = a.today.longValue
    val entries = store.entriesFor(h.id)
    val strength = Progress.percent(Progress.strength(h, today, entries))
    var amount by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header(h.name, scheduleText(h), onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column {
                    Text("Habit strength", fontSize = 13.sp, color = Muted)
                    Text("$strength%", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(16.dp))
                Note("A missed day dips the score a little. It never resets to zero, and skips don't count against you.", Modifier.weight(1f))
            }
            VSpace(12)
            // Logging sits at the top so it's never confused with changing the habit's settings.
            if (!h.paused) when (h.kind) {
                Kind.AMOUNT -> BigButton("Log ${h.unit.ifBlank { "an amount" }}", Modifier.fillMaxWidth()) { amount = true }
                Kind.YES_NO -> if ((store.entry(h.id, today)?.value ?: 0.0) < h.schedule.perDay) BigButton("Log it: done now", Modifier.fillMaxWidth()) { a.tap(h, today) }
                Kind.QUIT -> LineButton("Log a slip", Modifier.fillMaxWidth()) { a.tap(h, today) }
            }
            LogList(a, h, today, store.entry(h.id, today))
            RoutinePanel(a, h, entries, today)
            if (h.why.isNotBlank()) { VSpace(12); Panel { Text("Why it matters: ${h.why}", fontSize = 15.sp) } }
            if (h.plans.isNotEmpty()) { VSpace(8); Panel { Column { Text("Your plans", fontWeight = FontWeight.Medium); h.plans.forEach { Text("• $it", fontSize = 15.sp) } } } }
            Label("Last 5 weeks")
            HeatMap(h, entries, today)
            VSpace(8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val stats = if (h.kind == Kind.QUIT) listOf(
                    "${Progress.daysClear(h, today, entries)}" to "days clear", "${Progress.bestClear(h, today, entries)}" to "record", "${Progress.daysDone(h, today, entries)}" to "good days",
                ) else listOf(
                    weekText(h, entries, today) to "this week", "${Progress.bestRun(h, today, entries)}" to "best run of days", "${Progress.daysDone(h, today, entries)}" to "days done",
                )
                stats.forEach { (v, k) -> Panel(Modifier.weight(1f)) { Column { Text(v, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary); Text(k, fontSize = 13.sp, color = Muted) } } }
            }
            if (a.settings.showStreaks && h.kind != Kind.QUIT) Note("Current run: ${Progress.currentRun(h, today, entries)} days", Modifier.padding(top = 8.dp))
            VSpace(12)
            Note(reminderText(h) + (h.goalId?.let { g -> store.goals.firstOrNull { it.id == g }?.let { " · part of goal: ${it.name}" } } ?: ""))
            VSpace(16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LineButton("Change settings", Modifier.weight(1f)) { a.go(Screen.Edit(h.id)) }
                LineButton(if (h.paused) "Resume" else "Pause", Modifier.weight(1f)) {
                    a.setPaused(h, !h.paused)
                    a.say(if (h.paused) "${h.name} resumed" else "${h.name} paused. No penalty while it's paused.")
                }
            }
            VSpace(8)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val skipped = store.entry(h.id, today)?.skipped == true
                LineButton(if (skipped) "Undo skip" else "Skip today", Modifier.weight(1f)) { a.skip(h, today, !skipped) }
                LineButton("Review", Modifier.weight(1f)) { a.go(Screen.Review(h.id)) }
            }
            VSpace(8)
            if (Review.isQuit(h)) { LineButton("I'm having a craving", Modifier.fillMaxWidth()) { a.go(Screen.Craving(h.id)) }; VSpace(8) }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete habit", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (amount) AmountSheet(a, h, today) { amount = false }
    if (confirmDelete) ConfirmDialog("Delete ${h.name}?", "Its history is deleted too. You can undo straight afterwards.", "Delete", onConfirm = { a.back(); a.deleteHabit(h.id) }, onDismiss = { confirmDelete = false })
}

/** When the habit gets done: the last week's times, the usual time once there is one, and the smart nudge. */
@Composable
private fun RoutinePanel(a: AppState, h: Habit, entries: Map<Long, Entry>, today: Long) {
    if (h.kind == Kind.QUIT || h.atMost) return
    val hist = Routine.history(h, entries, today).take(7)
    if (hist.isEmpty()) return
    VSpace(12)
    Panel {
        Column {
            Text("When you've done it", fontWeight = FontWeight.Medium)
            hist.forEach { (day, m) ->
                val d = LocalDate.ofEpochDay(day)
                val name = when (day) { today -> "Today"; today - 1 -> "Yesterday"; else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)) }
                Text("$name at ${Format.time(m)}", fontSize = 15.sp)
            }
            val usual = Routine.usualText(h, entries, today)
            VSpace(6)
            if (usual == null) Note("Log it a few more times and the app will learn your usual time.")
            else {
                Text(usual, fontSize = 15.sp)
                val nudge = Routine.nudgeMinute(h, entries, today)
                if (nudge != null) {
                    VSpace(6)
                    if (h.reminder.smart) {
                        Note("Smart nudge is on: if it isn't done by about ${Format.time(nudge)}, you get a reminder.")
                        TextButton(onClick = { a.repo.update { it.withHabit(h.copy(reminder = h.reminder.copy(smart = false))) }; a.say("Smart nudge off") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Turn the smart nudge off") }
                    } else LineButton("Remind me if I haven't by ${Format.time(nudge)}", Modifier.fillMaxWidth()) {
                        a.repo.update { it.withHabit(h.copy(reminder = h.reminder.copy(smart = true))) }
                        a.needsNotificationPermission.value = true
                        a.say("Smart nudge on. It moves if your routine changes.")
                    }
                }
            }
        }
    }
}

private fun weekText(h: Habit, entries: Map<Long, habits.core.Entry>, today: Long): String {
    val start = today.weekStart()
    val done = (start..today).count { Progress.state(h, it, today, entries) == DayState.DONE && entries[it] != null }
    val due = when (h.schedule.every) {
        Every.PER_WEEK -> h.schedule.perWeek
        Every.DAYS -> h.schedule.days.size
        Every.EVERY_N -> (7 + h.schedule.everyDays - 1) / h.schedule.everyDays
        Every.DAILY -> 7
    }
    return "$done/$due"
}

@Composable
private fun HeatMap(h: Habit, entries: Map<Long, habits.core.Entry>, today: Long) {
    val start = today.weekStart() - 28
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { dayNames.forEach { Text(it.take(1), fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
    for (w in 0 until 5) {
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in 0 until 7) {
                val day = start + w * 7 + d
                val st = Progress.state(h, day, today, entries)
                val logged = entries[day] != null || Progress.countsByDefault(h)
                val (bg, mark) = when {
                    st == DayState.DONE && logged -> MaterialTheme.colorScheme.primary to ""
                    st == DayState.SKIPPED -> Buff to "–"
                    st == DayState.PARTLY -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) to ""
                    st == DayState.FUTURE || st == DayState.BEFORE_START -> Color.Transparent to ""
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f) to ""
                }
                val desc = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)) + ": " + st.name.lowercase().replace('_', ' ')
                Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(bg).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
                    Text(if (day == today) "•" else mark, fontSize = 13.sp, color = if (st == DayState.DONE) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Key(MaterialTheme.colorScheme.primary, "Done"); Key(Buff, "Skipped or rest day"); Key(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), "Not done")
    }
}

@Composable
private fun Key(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c)); Spacer(Modifier.width(4.dp)); Text(t, fontSize = 13.sp, color = Muted)
    }
}

/**
 * Logging an amount (Dave, 21 Dec 2026): one big "Log 0.5 litres now" button, or a different amount, now or at
 * an earlier time. Every log keeps its time and shows in today's list, where a wrong one can be removed.
 */
@Composable
fun AmountSheet(a: AppState, h: Habit, day: Long, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val store by a.repo.store.collectAsState()
    val e = store.entry(h.id, day)
    val lib = habits.core.Library.all.firstOrNull { h.name.startsWith(it.name) }
    val step = lib?.step ?: if (h.target >= 100) 10.0 else 1.0
    val quick = Routine.quickAmount(h)
    var text by remember { mutableStateOf(Format.amount(quick).replace(",", "")) }
    var note by remember { mutableStateOf(e?.note ?: "") }
    var at by remember { mutableStateOf<Int?>(null) } // null = now (today) / no time (past day)
    val value = text.replace(",", "").toDoubleOrNull()
    val isToday = day == Repo.today()
    fun minute(): Int? = at ?: if (isToday) Repo.nowMinute() else null
    fun saveNote() { if (note.trim() != (e?.note ?: "")) a.note(h, day, note) }
    fun close() { saveNote(); onDone() }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text(h.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(Reminders.progressText(h, e), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                VSpace(12)
                BigButton("Log ${Format.amount(quick)} ${h.unit}" + if (at == null && isToday) " now" else "", Modifier.fillMaxWidth()) {
                    saveNote(); a.logQuick(h, day, quick, minute()); onDone()
                }
                VSpace(12)
                Text("Or a different amount", color = Muted)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LineButton("−") { text = Format.amount(maxOf(0.0, (value ?: 0.0) - step)).replace(",", "") }
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = value == null,
                        label = { Text(h.unit.ifBlank { "Amount" }) },
                    )
                    LineButton("+") { text = Format.amount((value ?: 0.0) + step).replace(",", "") }
                }
                VSpace(6)
                LineButton("Log ${Format.amount(value ?: 0.0)} ${h.unit}", Modifier.fillMaxWidth()) {
                    if ((value ?: 0.0) > 0) { saveNote(); a.logQuick(h, day, value!!, minute()); onDone() }
                }
                TextButton(
                    onClick = {
                        val m = at ?: Repo.nowMinute()
                        android.app.TimePickerDialog(ctx, { _, hh, mm -> at = hh * 60 + mm }, m / 60, m % 60, true).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(if (at != null) "Time: ${Format.time(at!!)} (change)" else if (isToday) "Did it earlier? Set the time" else "Add the time it was done") }
                LogList(a, h, day, e)
                VSpace(8)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { close() }) { Text("Close") } },
        dismissButton = { TextButton(onClick = { saveNote(); a.skip(h, day, true); onDone() }) { Text(if (isToday) "Skip today" else "Skip that day") } },
    )
}

/** The day's logged times, newest last, each with a remove button. */
@Composable
fun LogList(a: AppState, h: Habit, day: Long, e: Entry?) {
    val logs = e?.logs.orEmpty()
    if (logs.isEmpty()) return
    VSpace(8)
    Text(if (day == Repo.today()) "Today's log" else "That day's log", fontWeight = FontWeight.Medium)
    logs.forEachIndexed { i, l ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(Format.time(l.minute), fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
            Text(
                when (h.kind) { Kind.AMOUNT -> "+${Format.amount(l.amount)} ${h.unit}"; Kind.QUIT -> "Slip"; Kind.YES_NO -> "Done" },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { a.removeLog(h, day, i) }) {
                Icon(Icons.Filled.Close, contentDescription = "Remove the ${Format.time(l.minute)} log")
            }
        }
    }
}
