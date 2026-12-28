package habits.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import habits.app.AppState
import habits.app.Repo
import habits.app.Screen
import habits.core.DayState
import habits.core.Donations
import habits.core.Format
import habits.core.Habit
import habits.core.Kind
import habits.core.Part
import habits.core.Progress
import habits.core.Routine
import habits.core.Review
import habits.core.Store
import habits.core.Tried
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val longDate = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
private val shortDay = DateTimeFormatter.ofPattern("EEE", Locale.UK)

@Composable
fun TodayScreen(a: AppState, remindersNeedFix: Boolean) {
    val store by a.repo.store.collectAsState()
    val today = a.today.longValue
    // Null means "today", so the screen follows the date when midnight passes or the app is opened the next morning.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val day = picked?.takeIf { it in (today - 6)..today } ?: today
    var amountFor by remember { mutableStateOf<Habit?>(null) }
    val shown = store.habits.filter { Progress.showOn(it, day, store.entriesFor(it.id)) }.sortedBy { it.order }

    Column(Modifier.fillMaxSize()) {
        Header(
            "Today", if (day == today) LocalDate.ofEpochDay(day).format(longDate) else "Logging " + LocalDate.ofEpochDay(day).format(longDate),
            onAdd = { a.go(Screen.Edit(null)) }, onMenu = { a.go(Screen.Menu) }, menuDot = remindersNeedFix,
        )
        LazyColumn(Modifier.weight(1f).testTag("today-list")) {
            item { WeekStrip(today, day) { picked = it.takeIf { d -> d != today } } }
            if (store.habits.isEmpty()) {
                item { EmptyToday { a.go(Screen.Edit(null)) } }
            } else {
                item {
                    val done = shown.count { Progress.isDone(it, store.entry(it.id, day)) && (store.entry(it.id, day) != null || Progress.countsByDefault(it)) }
                    Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$done/${shown.size}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(if (day == today) "done today. One missed day never undoes your progress." else "done that day. Tap a circle to fix the record.", fontSize = 14.sp)
                        }
                    }
                }
                if (day == today) {
                    item { ReviewCards(a, store, today) }
                    item { DonationCard(a) }
                }
                Part.entries.forEach { part ->
                    val inPart = shown.filter { it.part == part }
                    if (inPart.isNotEmpty()) {
                        item { Text(part.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Muted, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)) }
                        items(inPart, key = { it.id }) { h -> HabitRow(a, store, h, day, today) { amountFor = h } }
                    }
                }
                val hidden = store.habits.count { !it.paused } - shown.size
                if (hidden > 0) item { Note("$hidden more not due ${if (day == today) "today" else "that day"}. See them all on Habits.", Modifier.padding(16.dp)) }
                item { VSpace(24) }
            }
        }
        BottomTabs(a)
    }
    amountFor?.let { h -> AmountSheet(a, h, day) { amountFor = null } }
}

@Composable
private fun WeekStrip(today: Long, selected: Long, onPick: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in today - 6..today) {
            val sel = d == selected
            val date = LocalDate.ofEpochDay(d)
            Surface(
                onClick = { onPick(d) }, shape = RoundedCornerShape(12.dp),
                color = if (sel) MaterialTheme.colorScheme.primary else Soft,
                contentColor = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = date.format(longDate) + if (sel) ", showing" else "" },
            ) {
                Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(shortDay), fontSize = 13.sp)
                    Text("${date.dayOfMonth}", fontSize = 17.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun EmptyToday(onAdd: () -> Unit) {
    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No habits yet", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        VSpace(8)
        Note("Pick from 93 ready-made habits, or make your own. Set your own amounts and reminders. Everything stays on this phone.")
        VSpace(20)
        BigButton("Add your first habit", onClick = onAdd)
    }
}

/** What a row says under the habit's name. */
fun subText(h: Habit, s: Store, day: Long, today: Long): String {
    val e = s.entry(h.id, day)
    val entries = s.entriesFor(h.id)
    if (e?.skipped == true) return "Skipped. No penalty."
    // When it was done (or last logged) today, else the usual time once a routine shows.
    val last = e?.logs?.lastOrNull()?.minute?.let { (if (h.kind == Kind.QUIT) " · slip at " else " · last at ") + Format.time(it) }
        ?: Routine.usual(h, entries, today)?.takeIf { day == today }?.let { " · usually ${Format.time(it)}" } ?: ""
    return when {
        h.kind == Kind.QUIT -> "${Progress.daysClear(h, today, entries)} days clear · record ${Progress.bestClear(h, today, entries)}"
        h.kind == Kind.AMOUNT -> "${Format.amount(e?.value ?: 0.0)} of ${Format.amount(h.target)} ${h.unit}"
        h.schedule.every == habits.core.Every.PER_WEEK -> "${Progress.doneThisWeek(h, day, entries)} of ${h.schedule.perWeek} this week, any days"
        h.schedule.perDay > 1 -> "${(e?.value ?: 0.0).toInt()} of ${h.schedule.perDay} today"
        else -> scheduleText(h)
    } + last
}

@Composable
private fun HabitRow(a: AppState, s: Store, h: Habit, day: Long, today: Long, onAmount: () -> Unit) {
    val entries = s.entriesFor(h.id)
    val e = entries[day]
    val state = Progress.state(h, day, today, entries)
    val done = state == DayState.DONE && (e != null || Progress.countsByDefault(h))
    val pct = Progress.percent(Progress.strength(h, today, entries))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).clickable { a.go(Screen.Detail(h.id)) }.padding(vertical = 6.dp)) {
            Text(h.name, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = if (done) Muted else MaterialTheme.colorScheme.onSurface)
            Text(subText(h, s, day, today), fontSize = 13.sp, color = Muted)
            h.plans.lastOrNull()?.let { Text("Plan: $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary) }
            VSpace(6)
            StrengthBar(pct)
        }
        val label = when (h.kind) {
            Kind.AMOUNT -> "${h.name}: log or see today's times"
            Kind.QUIT -> if (done) "${h.name}: good day. Tap to log a slip" else "${h.name}: slip logged. Tap to undo"
            Kind.YES_NO -> (if (done) "Undo " else "Mark done: ") + h.name
        }
        when (h.kind) {
            Kind.AMOUNT -> {
                val v = e?.value ?: 0.0
                val txt = if (h.atMost) Format.amount(v) else "${(Progress.fraction(h, e) * 100).toInt()}%"
                if (day == today || !h.atMost) {
                    val q = Routine.quickAmount(h)
                    QuickLog("+${Format.amount(q)} ${shortUnit(h.unit)}", "Log ${Format.amount(q)} ${h.unit} of ${h.name}") { a.logQuick(h, day, q) }
                }
                TickCircle(done && !h.atMost, if (done && !h.atMost) null else txt, label, onClick = onAmount)
            }
            Kind.QUIT -> TickCircle(done, if (done) null else "Slip", label) { a.tap(h, day) }
            Kind.YES_NO -> TickCircle(done, if (h.schedule.perDay > 1 && !done) "${(e?.value ?: 0.0).toInt()}/${h.schedule.perDay}" else null, label) { a.tap(h, day) }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
}

@Composable
private fun ReviewCards(a: AppState, s: Store, today: Long) {
    val checks = Review.dueCheck(s.tried, today)
    checks.firstOrNull()?.let { t -> HelpedCard(a, t) ; return }
    val slip = s.habits.sortedBy { it.order }.firstNotNullOfOrNull { Review.slip(it, today, s.entriesFor(it.id), s.reviewed[it.id]) } ?: return
    Surface(
        onClick = { a.go(Screen.Review(slip.habit.id)) }, shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, Buff), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${slip.habit.name} has slipped this week. Look at why?", fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("Review", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun HelpedCard(a: AppState, t: Tried) {
    val name = a.repo.store.value.habits.firstOrNull { it.id == t.habitId }?.name ?: return
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column {
            Text("Two weeks ago you tried \"${t.title}\" for $name. Did it help?", fontSize = 15.sp)
            Row {
                TextButton(onClick = { answer(a, t, true) }) { Text("Yes, keep it") }
                TextButton(onClick = { answer(a, t, false) }) { Text("No, try something else") }
            }
        }
    }
}

private fun answer(a: AppState, t: Tried, helped: Boolean) {
    a.repo.update { s ->
        val tried = s.tried.map { if (it == t) it.copy(helped = helped) else it }
        val habits = if (helped) s.habits else s.habits.map { h -> if (h.id == t.habitId) h.copy(plans = h.plans - t.title) else h }
        s.copy(tried = tried, habits = habits)
    }
    if (!helped) a.go(Screen.Review(t.habitId))
}

@Composable
private fun DonationCard(a: AppState) {
    val st = a.settings
    var shown by remember { mutableStateOf(Donations.shouldPrompt(st.daysUsed, st.donationPromptAt, st.donationPromptOff, st.donated)) }
    if (!shown) return
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column {
            Text("We want to keep this app free. If it's helped you, a small donation keeps us working and making more apps.", fontSize = 15.sp)
            Row {
                TextButton(onClick = { st.donationPromptAt = st.daysUsed; shown = false; a.go(Screen.Donate) }) { Text("Donate") }
                TextButton(onClick = { st.donationPromptAt = st.daysUsed; shown = false }) { Text("Not now") }
                TextButton(onClick = { st.donationPromptOff = true; shown = false }) { Text("Don't ask again") }
            }
        }
    }
}

@Composable
fun BottomTabs(a: AppState) {
    val tabs = listOf(Triple(Screen.Today, "Today", "✓"), Triple(Screen.Habits, "Habits", "≡"), Triple(Screen.Goals, "Goals", "◎"))
    val active = a.stack.firstOrNull()
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        tabs.forEach { (screen, name, icon) ->
            val on = active == screen
            Column(
                Modifier.weight(1f).heightIn(min = 64.dp).clickable { a.go(screen) }.semantics { contentDescription = name + if (on) ", selected" else "" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.width(56.dp).clip(RoundedCornerShape(14.dp)).background(if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    Text(icon, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text(name, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) MaterialTheme.colorScheme.onSurface else Muted)
            }
        }
    }
}

/** Short unit for the quick-log button: "L" for litres, "min" for minutes. */
fun shortUnit(u: String): String = when {
    u.startsWith("litre") -> "L"
    u.startsWith("minute") -> "min"
    u.startsWith("hour") -> "h"
    u.length > 8 -> u.take(6) + "."
    else -> u
}

/** The one-tap log button beside an amount habit, such as "+0.5 L" or "+30 min". */
@Composable
fun QuickLog(text: String, description: String, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
        modifier = Modifier.padding(end = 6.dp).heightIn(min = 48.dp).semantics { contentDescription = description },
    ) { Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
