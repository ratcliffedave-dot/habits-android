package habits.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import habits.core.Entry
import habits.core.Habit
import habits.core.Idea
import habits.core.Progress
import habits.core.Review
import habits.core.Tried
import kotlinx.coroutines.delay

/**
 * "What's getting in the way?" Asks why, digs one level deeper, offers two ideas that fit, and points to
 * trusted places to read up. Worked out on the phone from the built-in question tree: no AI, no internet.
 */
@Composable
fun ReviewScreen(a: AppState, id: String) {
    val store by a.repo.store.collectAsState()
    val h = store.habits.firstOrNull { it.id == id } ?: return
    val today = a.today.longValue
    val entries = store.entriesFor(h.id)
    val reasons = Review.reasons(h)
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var option by rememberSaveable { mutableIntStateOf(-1) }
    var askWhy by remember { mutableStateOf(false) }
    var askLimit by remember { mutableStateOf(false) }
    val patterns = Review.patterns(h, today, entries, store.remLog)
    val now = Progress.percent(Progress.strength(h, today, entries))
    val before = Progress.percent(Progress.strength(h, today - 7, entries))
    val context = LocalContext.current

    LaunchedEffect(h.id) { a.repo.update { it.copy(reviewed = it.reviewed + (h.id to today)) } }

    Column(Modifier.fillMaxSize()) {
        Header("Review: ${h.name}", if (now < before) "Strength $now%, down from $before%" else "Strength $now%", onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).testTag("review")) {
            Panel { Text("One missed day doesn't undo your progress. " + if (patterns.isEmpty()) "Let's look at what got in the way." else "Here's what we noticed on this phone:", fontSize = 15.sp) }
            patterns.forEach { p ->
                Surface(Modifier.padding(top = 8.dp).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                    Text(p, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp))
                }
            }
            if (h.why.isNotBlank()) Note("Your reason: ${h.why}", Modifier.padding(top = 8.dp))

            Label("What got in the way?")
            Choices { reasons.forEach { r -> Choice(r.label, reason == r.id) { reason = r.id; option = -1 } } }

            val path = reason?.let { Review.path(h, it) }
            if (path != null) {
                Label(path.q)
                Choices { path.options.forEachIndexed { i, o -> Choice(o.label, option == i) { option = i } } }
            }
            if (path != null && option >= 0) {
                Label("Ideas that tend to help")
                path.options[option].ideas.forEach { idea ->
                    val used = store.tried.any { it.habitId == h.id && it.ideaId == idea.id && it.helped == null }
                    Surface(
                        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(idea.t, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(idea.why, fontSize = 13.sp, color = Muted)
                            }
                            Button(
                                onClick = { if (used) unuse(a, h, idea) else use(a, h, idea, context, { askWhy = true }, { askLimit = true }) },
                                colors = if (used) ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy) else ButtonDefaults.buttonColors(),
                                modifier = Modifier.heightIn(min = 44.dp).padding(start = 8.dp),
                            ) { Text(if (used) "Undo" else "Use") }
                        }
                    }
                }
            }
            ReadUpCard(h, reason, context)
            Note("Ideas only change a habit when you tap Use. We'll ask in 2 weeks whether it helped. General tips, not medical advice.", Modifier.padding(top = 16.dp))
            VSpace(24)
        }
    }
    if (askWhy) WhyDialog(h, onSave = { w -> a.repo.update { it.withHabit(h.copy(why = w)) } }, onDismiss = { askWhy = false })
    if (askLimit) LimitDialog(h, onSave = { n, unit -> a.repo.update { it.changeHabit(Review.toLimit(h, n, unit), Repo.today()) }; a.say("${h.name} is now a daily limit of ${habits.core.Format.amount(n)} $unit. Lower it each week.") }, onDismiss = { askLimit = false })
}

private fun use(a: AppState, h: Habit, idea: Idea, context: Context, askWhy: () -> Unit, askLimit: () -> Unit) {
    val today = Repo.today()
    a.repo.update { s ->
        val cur = s.habits.first { it.id == h.id }
        val changed = when (idea.act) {
            "smaller" -> Review.smaller(cur).let { if (it == cur) cur.copy(plans = cur.plans + idea.t) else it }
            "pause7" -> cur // paused below, so the paused days are recorded
            null -> cur.copy(plans = (cur.plans - idea.t + idea.t).takeLast(3))
            else -> cur
        }
        val withSkip = if (idea.act == "rest") s.withEntry((s.entry(h.id, today) ?: Entry(h.id, today)).copy(skipped = true)) else s
        val saved = withSkip.changeHabit(changed, today).let { if (idea.act == "pause7") it.setPaused(h.id, true, today) else it }
        saved.copy(tried = saved.tried + Tried(h.id, idea.id, idea.t, today))
    }
    when (idea.act) {
        "move" -> a.go(Screen.Edit(h.id))
        "remcheck" -> a.go(Screen.RemCheck)
        "craving" -> a.go(Screen.Craving(h.id))
        "why" -> askWhy()
        "limit" -> askLimit()
        "pause7" -> a.say("${h.name} paused. Resume it from the habit when you're ready.")
        "smaller" -> a.say("Target lowered for now. Raise it again any time.")
        "rest" -> a.say("Today is a rest day. No penalty.")
        else -> a.say("Added to your plan for ${h.name}")
    }
}

private fun unuse(a: AppState, h: Habit, idea: Idea) = a.repo.update { s ->
    val cur = s.habits.first { it.id == h.id }
    s.withHabit(cur.copy(plans = cur.plans - idea.t)).copy(tried = s.tried.filterNot { it.habitId == h.id && it.ideaId == idea.id && it.helped == null })
}

/** Trusted links, a search phrase to copy, helplines and safety lines (safety first). */
@Composable
fun ReadUpCard(h: Habit, reason: String?, context: Context) {
    val r = Review.readUp(h, reason)
    var copied by remember { mutableStateOf<String?>(null) }
    VSpace(8)
    Panel {
        Column(Modifier.testTag("read-up")) {
            Text("Read up on it", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            r.safety.forEach { Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) { Text(it, fontSize = 14.sp, modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Medium) } }
            r.facts.forEach { Text("• $it", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
            r.links.forEach { l ->
                Surface(
                    onClick = { open(context, l.url) }, color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(l.t, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                        Text(l.d, fontSize = 13.sp, color = Muted)
                    }
                }
            }
            Text(if (r.links.isEmpty()) "Copy this into your browser to search:" else "Or copy this into your browser to search:", fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
            r.phrases.forEach { p ->
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                        Text(p, fontSize = 15.sp, modifier = Modifier.padding(10.dp))
                    }
                    Button(onClick = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Search", p))
                        copied = p
                    }, modifier = Modifier.heightIn(min = 44.dp)) { Text(if (copied == p) "Copied" else "Copy") }
                }
            }
            r.helplines.forEach { hl ->
                TextButton(onClick = { dial(context, hl.number) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("${hl.name}: ${hl.number}" + if (hl.hours.isNotBlank()) " (${hl.hours})" else "", fontSize = 14.sp)
                }
            }
            Note("Links checked ${Review.content.checked}. They open in your browser; nothing about you is sent.", Modifier.padding(top = 10.dp))
        }
    }
}

fun open(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun dial(context: Context, number: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.replace(" ", ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun WhyDialog(h: Habit, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(h.why) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Why does ${h.name} matter to you?") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onSave(text.trim()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun LimitDialog(h: Habit, onSave: (Double, String) -> Unit, onDismiss: () -> Unit) {
    var n by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(if ("smok" in h.name.lowercase()) "cigarettes" else if ("alcohol" in h.name.lowercase()) "drinks" else "") }
    val v = n.toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Cut down first") },
        text = {
            Column {
                Text("How many a day do you have now? Start your limit there, then lower it each week towards a stop date.")
                OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("A day now") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Of what") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = v != null && v > 0 && unit.isNotBlank(), onClick = { onSave(v!!, unit.trim()); onDismiss() }) { Text("Set limit") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "I'm having a craving": a 5-minute countdown, 4-5-6 breathing, quick distractions, then log what set it off. */
@Composable
fun CravingScreen(a: AppState, id: String) {
    val h = a.repo.store.value.habits.firstOrNull { it.id == id } ?: return
    var left by rememberSaveable { mutableIntStateOf(300) }
    var phase by remember { mutableIntStateOf(0) }
    var ended by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ended) {
        while (!ended && left > 0) {
            // 4-5-6 breathing: in for 4, hold for 5, out for 6 (15 seconds a round).
            val t = (300 - left) % 15
            phase = when { t < 4 -> 0; t < 9 -> 1; else -> 2 }
            delay(1000); left--
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header("Craving helper", h.name, onBack = { a.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Note("Cravings usually pass within a few minutes. Ride it out with this timer.")
            VSpace(12)
            Text("%d:%02d".format(left / 60, left % 60), fontSize = 56.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(if (left == 0) "You rode it out." else listOf("Breathe in… 4", "Hold… 5", "Breathe out… 6")[phase], fontSize = 22.sp)
            VSpace(16)
            Panel {
                Column {
                    Text("While you wait", fontWeight = FontWeight.Medium)
                    listOf("Walk briskly for 5 to 15 minutes: the best-evidenced quick fix", "Drink a glass of water, or have a mint", "Do a few push-ups or squats", "Text a friend or play a quick game")
                        .forEach { Text("• $it", fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                }
            }
            Label("What set it off?")
            val triggers = listOf("Coffee or tea", "After a meal", "Stress", "Boredom", "Drinking", "Being around others", "Something else")
            var picked by remember { mutableStateOf<String?>(null) }
            Choices { triggers.forEach { t -> Choice(t, picked == t) { picked = t } } }
            VSpace(16)
            BigButton("It passed") {
                ended = true
                log(a, h, picked, slip = false)
                a.back(); a.say("Well done. Every craving you ride out makes the next one easier.")
            }
            VSpace(8)
            LineButton("I gave in", Modifier.fillMaxWidth()) {
                ended = true
                log(a, h, picked, slip = true)
                a.back(); a.say("Logged. One slip doesn't undo your progress. Look at the review for ideas.")
            }
        }
    }
}

private fun log(a: AppState, h: Habit, trigger: String?, slip: Boolean) {
    val today = Repo.today()
    a.repo.update { s ->
        val e = s.entry(h.id, today) ?: Entry(h.id, today)
        val note = listOfNotNull(e.note.ifBlank { null }, trigger?.let { "Craving: $it" + if (slip) " (slipped)" else "" }).joinToString("; ")
        s.withEntry(e.copy(value = if (slip) e.value + 1 else e.value, note = note))
    }
}
