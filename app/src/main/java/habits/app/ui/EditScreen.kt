package habits.app.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import habits.app.AppState
import habits.app.Repo
import habits.app.Screen
import habits.core.Every
import habits.core.Format
import habits.core.Habit
import habits.core.Kind
import habits.core.LibHabit
import habits.core.Library
import habits.core.Part
import habits.core.Reminder
import habits.core.Reminders
import habits.core.Routine
import habits.core.RemindMode
import habits.core.Schedule

private const val OWN = "My own habit"

/** Add a habit (pick area, then habit, then adjust) or change one. Three choices, then save; the rest is optional. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(a: AppState, id: String?) {
    val existing = id?.let { i -> a.repo.store.value.habits.firstOrNull { it.id == i } }
    val areas = Library.areas(a.settings.faith)
    var area by rememberSaveable { mutableStateOf(existing?.area?.takeIf { it in areas } ?: areas[1]) }
    var pick by rememberSaveable { mutableStateOf(if (existing != null) OWN else Library.inArea(areas[1]).first().name) }
    val lib: LibHabit? = if (pick == OWN) null else Library.find(pick)
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: lib?.kind ?: Kind.YES_NO) }
    var atMost by rememberSaveable { mutableStateOf(existing?.atMost ?: lib?.atMost ?: false) }
    var target by rememberSaveable { mutableStateOf(Format.amount(existing?.target ?: lib?.target ?: 1.0).replace(",", "")) }
    var unit by rememberSaveable { mutableStateOf(existing?.unit ?: lib?.unit ?: "") }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: lib?.let { Library.fullName(it, it.target) } ?: "") }
    var nameTyped by rememberSaveable { mutableStateOf(existing != null) }
    var every by rememberSaveable { mutableStateOf(existing?.schedule?.every ?: lib?.every ?: Every.DAILY) }
    var days by rememberSaveable(stateSaver = DaysSaver) { mutableStateOf(existing?.schedule?.days ?: setOf(1, 2, 3, 4, 5)) }
    var perWeek by rememberSaveable { mutableStateOf(existing?.schedule?.perWeek ?: lib?.perWeek ?: 3) }
    var everyDays by rememberSaveable { mutableStateOf(existing?.schedule?.everyDays ?: 2) }
    var perDay by rememberSaveable { mutableStateOf(existing?.schedule?.perDay ?: lib?.perDay ?: 1) }
    var part by rememberSaveable { mutableStateOf(existing?.part ?: lib?.part ?: Part.ANYTIME) }
    var rem by rememberSaveable(stateSaver = ReminderSaver) { mutableStateOf(existing?.reminder ?: Reminder()) }
    var why by rememberSaveable { mutableStateOf(existing?.why ?: "") }
    var quick by rememberSaveable { mutableStateOf(existing?.quick?.takeIf { it > 0 }?.let { Format.amount(it).replace(",", "") } ?: "") }
    var goal by rememberSaveable { mutableStateOf(existing?.goalId) }
    var more by rememberSaveable { mutableStateOf(existing != null) }
    val step = lib?.step ?: Library.all.firstOrNull { existing?.name?.startsWith(it.name) == true }?.step ?: 1.0
    val t = target.replace(",", "").trim().toDoubleOrNull()
    val context = LocalContext.current

    fun choose(l: LibHabit?) {
        if (l == null) { pick = OWN; return }
        pick = l.name; kind = l.kind; atMost = l.atMost; target = Format.amount(l.target).replace(",", ""); unit = l.unit
        every = l.every; perWeek = l.perWeek; perDay = l.perDay; part = l.part; name = Library.fullName(l, l.target); nameTyped = false
        rem = if (l.name == "Drink water") Reminder(RemindMode.EVERY) else Reminder()
    }
    fun setTarget(v: Double) {
        target = Format.amount(v).replace(",", "")
        if (!nameTyped && lib != null) name = Library.fullName(lib, v)
    }
    fun pickTime(initial: Int, done: (Int) -> Unit) {
        TimePickerDialog(context, { _, hh, mm -> done(hh * 60 + mm) }, initial / 60, initial % 60, true).show()
    }

    // A limit can be 0 ("none at all"); a target has to be more than 0 or the habit could never be measured.
    val targetOk = kind != Kind.AMOUNT || (t != null && if (atMost) t >= 0 else t > 0)
    val valid = name.isNotBlank() && targetOk && (every != Every.DAYS || days.isNotEmpty())

    Column(Modifier.fillMaxSize()) {
        Header(if (existing == null) "New habit" else "Change habit", if (existing == null) "Pick one, set your amount, save" else existing.name, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).testTag("edit-form")) {
            if (existing == null) {
                Note("Pick from the list to fill everything in, or choose \"$OWN\".")
                Label("Area", 12)
                Dropdown(area, areas.map { it to "$it (${Library.inArea(it).size})" }) { area = it; choose(Library.inArea(it).first()) }
                Label("Habit", 12)
                Dropdown(pick, Library.inArea(area).map { it.name to it.name } + (OWN to OWN)) { p -> choose(Library.find(p)) }
            }
            if (pick == OWN && existing == null) {
                Label("What kind of habit?")
                Choices {
                    Choice("Tick when done", kind == Kind.YES_NO) { kind = Kind.YES_NO }
                    Choice("An amount", kind == Kind.AMOUNT && !atMost) { kind = Kind.AMOUNT; atMost = false }
                    Choice("A limit", kind == Kind.AMOUNT && atMost) { kind = Kind.AMOUNT; atMost = true }
                    Choice("Something to stop", kind == Kind.QUIT) { kind = Kind.QUIT }
                }
            }
            if (kind == Kind.AMOUNT) {
                Label(lib?.label?.ifBlank { null } ?: if (atMost) "Limit each day" else "Target each day")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    LineButton("−") { setTarget(maxOf(step, (t ?: 0.0) - step)) }
                    OutlinedTextField(
                        value = target, onValueChange = { target = it; it.replace(",", "").trim().toDoubleOrNull()?.let { v -> if (!nameTyped && lib != null) name = Library.fullName(lib, v) } },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = !targetOk,
                        modifier = Modifier.width(120.dp), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    )
                    if (lib != null) Text(unit, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    else OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit") }, singleLine = true, modifier = Modifier.weight(1f))
                    LineButton("+") { setTarget((t ?: 0.0) + step) }
                }
                if (!targetOk) Text(if (atMost) "Type a number, such as 2" else "Type a number more than 0, such as 2 or 8000", fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                Note("This is the daily goal, not a log. Type any number or use − and +. You can change it later, and progress so far is kept.", Modifier.padding(top = 6.dp))
                if (!atMost) {
                    Label("Each quick log adds", 14)
                    val auto = Routine.quickAmount(Habit("p", "", kind = kind, target = t ?: 1.0, unit = unit, reminder = rem))
                    OutlinedTextField(
                        value = quick, onValueChange = { quick = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        placeholder = { Text("${Format.amount(auto)} ${unit} (worked out for you)") },
                        supportingText = { Text("The amount the + button on Today logs in one tap, such as one glass.") },
                    )
                }
            }
            Label("Name", 20)
            OutlinedTextField(value = name, onValueChange = { name = it; nameTyped = true }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                isError = name.isBlank(), supportingText = { if (name.isBlank()) Text("Give it a name") })

            Label("How often")
            Choices {
                Choice("Every day", every == Every.DAILY && perDay == 1) { every = Every.DAILY; perDay = 1 }
                Choice("Chosen days", every == Every.DAYS) { every = Every.DAYS }
                Choice("X times a week", every == Every.PER_WEEK) { every = Every.PER_WEEK }
                Choice("Every few days", every == Every.EVERY_N) { every = Every.EVERY_N }
                if (kind == Kind.YES_NO) Choice("Several times a day", every == Every.DAILY && perDay > 1) { every = Every.DAILY; if (perDay < 2) perDay = 2 }
            }
            VSpace(8)
            when {
                every == Every.DAYS -> Choices { (1..7).forEach { d -> Choice(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[d - 1], d in days) { days = if (d in days) days - d else days + d } } }
                every == Every.PER_WEEK -> Stepper("$perWeek times a week, any days count", { perWeek = maxOf(1, perWeek - 1) }, { perWeek = minOf(7, perWeek + 1) })
                every == Every.EVERY_N -> Stepper("Every $everyDays days", { everyDays = maxOf(2, everyDays - 1) }, { everyDays = minOf(30, everyDays + 1) })
                every == Every.DAILY && perDay > 1 -> Stepper("$perDay times a day, each gets its own tick", { perDay = maxOf(2, perDay - 1) }, { perDay = minOf(12, perDay + 1) })
            }

            Label("Reminder")
            Choices {
                Choice("Off", rem.mode == RemindMode.OFF) { rem = rem.copy(mode = RemindMode.OFF) }
                Choice("Once a day", rem.mode == RemindMode.ONCE) { rem = rem.copy(mode = RemindMode.ONCE) }
                Choice("At set times", rem.mode == RemindMode.TIMES) { rem = rem.copy(mode = RemindMode.TIMES, times = if (rem.times.size > 1) rem.times else listOf(8 * 60, 12 * 60 + 30, 18 * 60)) }
                Choice("Every few hours", rem.mode == RemindMode.EVERY) { rem = rem.copy(mode = RemindMode.EVERY) }
            }
            VSpace(8)
            Panel {
                Column {
                    when (rem.mode) {
                        RemindMode.OFF -> Note("No reminders. The habit still shows on Today.")
                        RemindMode.ONCE -> TimeRow("Time", rem.times.first()) { pickTime(rem.times.first()) { m -> rem = rem.copy(times = listOf(m) + rem.times.drop(1)) } }
                        RemindMode.TIMES -> {
                            rem.times.sorted().forEach { tm ->
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) { TimeRow("Time", tm) { pickTime(tm) { m -> rem = rem.copy(times = (rem.times - tm + m).distinct()) } } }
                                    if (rem.times.size > 1) androidx.compose.material3.TextButton(onClick = { rem = rem.copy(times = rem.times - tm) }) { Text("Remove") }
                                }
                            }
                            androidx.compose.material3.TextButton(onClick = { pickTime(20 * 60) { m -> rem = rem.copy(times = (rem.times + m).distinct()) } }) { Text("+ Add a time") }
                        }
                        RemindMode.EVERY -> {
                            Stepper("Every ${rem.everyHours} hours", { rem = rem.copy(everyHours = maxOf(1, rem.everyHours - 1)) }, { rem = rem.copy(everyHours = minOf(12, rem.everyHours + 1)) })
                            TimeRow("From", rem.from) { pickTime(rem.from) { m -> rem = rem.copy(from = m) } }
                            TimeRow("Until", rem.to) { pickTime(rem.to) { m -> rem = rem.copy(to = m) } }
                            Note("Reminders stop once you reach today's target, and never come in quiet hours.")
                        }
                    }
                }
            }
            // A reminder inside quiet hours is never sent, so say so here instead of letting it silently not arrive.
            val quietHours = a.settings.quiet
            val blocked = Reminders.minutesOfDay(rem).filter { quietHours.contains(it) }
            if (blocked.isNotEmpty()) {
                val all = blocked.size == Reminders.minutesOfDay(rem).size
                val which = if (all) (if (blocked.size == 1) "This reminder is" else "These reminders are")
                else (if (blocked.size == 1) "The ${Format.time(blocked[0])} reminder is" else "${blocked.size} of these reminders (${blocked.take(4).joinToString(", ") { Format.time(it) }}) are")
                Text(
                    "$which inside your quiet hours (${Format.time(quietHours.from)} to ${Format.time(quietHours.to)}), so ${if (blocked.size == 1) "it" else "they"} won't come. Pick another time, or change quiet hours in Menu > Settings.",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp).testTag("quiet-warning"),
                )
            }
            if (kind != Kind.QUIT && !(kind == Kind.AMOUNT && atMost)) {
                VSpace(8)
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Smart nudge", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text("Once the app learns your usual time, it reminds you if you're later than usual.", fontSize = 13.sp, color = Muted)
                    }
                    androidx.compose.material3.Switch(checked = rem.smart, onCheckedChange = { rem = rem.copy(smart = it) })
                }
            }
            if (rem.mode != RemindMode.OFF) {
                VSpace(10)
                val preview = Habit("p", name.ifBlank { "Habit" }, kind = kind, target = t ?: 1.0, unit = unit, atMost = atMost, reminder = rem, schedule = Schedule(every, days, perWeek, everyDays, perDay))
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 2.dp, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Notification preview", fontSize = 13.sp, color = Muted)
                        Text(preview.name, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(Reminders.progressText(preview, null), fontSize = 14.sp)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            listOf(habits.app.Alarms.doneLabel(preview), if (kind == Kind.QUIT) "Log a slip" else "Skip today", "Snooze").forEach {
                                Text(it, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }

            VSpace(12)
            if (!more) LineButton("More options: time of day, goal, your reason", Modifier.fillMaxWidth()) { more = true }
            if (more) {
                Label("Time of day")
                Choices { Part.entries.forEach { p -> Choice(p.label, part == p) { part = p } } }
                val goals = a.repo.store.collectAsState().value.goals
                if (goals.isNotEmpty()) {
                    Label("Part of a goal")
                    Choices {
                        Choice("None", goal == null) { goal = null }
                        goals.forEach { g -> Choice(g.name, goal == g.id) { goal = g.id } }
                    }
                }
                Label("Why it matters to you (optional)")
                OutlinedTextField(value = why, onValueChange = { why = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("For example: to keep up with the kids") })
                Note("Shown on the habit when it gets hard going.", Modifier.padding(top = 4.dp))
            }
            VSpace(20)
            BigButton(if (existing == null) "Save habit" else "Save changes", enabled = valid) {
                val s = a.repo.store.value
                val h = Habit(
                    id = existing?.id ?: Repo.newId(), name = name.trim(), area = if (existing == null) area else existing.area,
                    kind = kind, target = if (kind == Kind.AMOUNT) t ?: 1.0 else if (kind == Kind.QUIT) 0.0 else 1.0,
                    unit = if (kind == Kind.AMOUNT) unit.trim() else "", atMost = kind == Kind.AMOUNT && atMost,
                    schedule = Schedule(every, days, perWeek, everyDays, if (every == Every.DAILY) perDay else 1),
                    reminder = rem, part = part, goalId = goal, paused = existing?.paused ?: false,
                    order = existing?.order ?: ((s.habits.maxOfOrNull { it.order } ?: -1) + 1),
                    created = existing?.created ?: Repo.today(), why = why.trim(), plans = existing?.plans ?: emptyList(),
                    autoSource = existing?.autoSource, quick = quick.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 } ?: 0.0,
                )
                a.repo.update { it.changeHabit(h, Repo.today()) }
                if (rem.mode != RemindMode.OFF || rem.smart) a.needsNotificationPermission.value = true
                a.back()
                a.say(if (existing == null) "${h.name} added" else "Saved")
            }
            VSpace(24)
        }
    }
}

/** Keep the chosen days and the reminder being set up if the phone restarts the app part-way through the form. */
private val DaysSaver = androidx.compose.runtime.saveable.Saver<Set<Int>, ArrayList<Int>>(save = { ArrayList(it) }, restore = { it.toSet() })
private val ReminderSaver = androidx.compose.runtime.saveable.Saver<Reminder, String>(
    save = { kotlinx.serialization.json.Json.encodeToString(Reminder.serializer(), it) },
    restore = { runCatching { kotlinx.serialization.json.Json.decodeFromString(Reminder.serializer(), it) }.getOrDefault(Reminder()) },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dropdown(value: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == value }?.second ?: value, onValueChange = {}, readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { onPick(k); open = false }) }
        }
    }
}

@Composable
fun Stepper(text: String, minus: () -> Unit, plus: () -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LineButton("−", onClick = minus)
        Text(text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        LineButton("+", onClick = plus)
    }
}

@Composable
private fun TimeRow(label: String, minute: Int, onClick: () -> Unit) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(label, fontSize = 15.sp, modifier = Modifier.width(64.dp))
        androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.padding(vertical = 2.dp)) {
            Text(Format.time(minute), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
