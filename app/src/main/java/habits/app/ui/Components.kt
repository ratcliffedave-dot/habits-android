package habits.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Soft @Composable get() = MaterialTheme.colorScheme.surfaceVariant

/** The navy header from the mock-up: Back (when needed), title and subtitle, an Add button, and the menu. */
@Composable
fun Header(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    menuDot: Boolean = false,
) {
    Surface(color = BandNavy, contentColor = Color.White) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 64.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Buff, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onAdd != null) {
                Button(
                    onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Buff, contentColor = InkNavy),
                    modifier = Modifier.height(44.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 10.dp, end = 14.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 15.sp)
                }
            }
            if (onMenu != null) Box {
                IconButton(onClick = onMenu, modifier = Modifier.size(48.dp).semantics { contentDescription = if (menuDot) "Menu, 1 thing to fix" else "Menu" }) {
                    Icon(Icons.Filled.Menu, contentDescription = null)
                }
                if (menuDot) Box(Modifier.padding(top = 10.dp, start = 30.dp).size(10.dp).clip(CircleShape).background(Color(0xFFE9A23B)))
            }
        }
    }
}

/** The 60 dp tick circle: ticks yes/no habits in one tap; amounts show their progress. */
@Composable
fun TickCircle(done: Boolean, text: String?, label: String, partly: Float = 0f, onClick: () -> Unit) {
    val navy = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(60.dp).clip(CircleShape)
            .background(if (done) navy else MaterialTheme.colorScheme.surface)
            .border(3.dp, navy, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = label; stateDescription = if (done) "Done" else "Not done" },
        contentAlignment = Alignment.Center,
    ) {
        when {
            done -> Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(30.dp))
            text != null -> Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = navy, maxLines = 1)
        }
    }
}

@Composable
fun StrengthBar(pct: Int, width: Int = 84) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(width.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(pct / 100f).height(6.dp).background(MaterialTheme.colorScheme.primary))
        }
        Spacer(Modifier.width(8.dp))
        Text("Strength $pct%", fontSize = 13.sp, color = Muted)
    }
}

/** A choice chip, 44 dp tall, with the buff fill when chosen. */
@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(22.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier.heightIn(min = 44.dp).semantics { stateDescription = if (selected) "Selected" else "Not selected" },
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun Label(text: String, top: Int = 18) {
    Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = top.dp, bottom = 8.dp))
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 14.sp, color = Muted, modifier = modifier, lineHeight = 19.sp)
}

/** A light buff panel for explanations and figures. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = Soft, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = color, modifier = modifier.fillMaxWidth()) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) { content() }
    }
}

/** Main action: full width, 60 dp tall. */
@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(30.dp)) {
        Text(text, fontSize = 18.sp)
    }
}

@Composable
fun LineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(24.dp),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
    ) { Text(text, fontSize = 15.sp) }
}

/** A row in a menu or list: title, optional subtitle, optional badge, whole row tappable, at least 64 dp. */
@Composable
fun MenuRow(title: String, sub: String? = null, badge: String? = null, trailing: (@Composable RowScope.() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            if (sub != null) Text(sub, fontSize = 13.sp, color = Muted)
        }
        if (badge != null) Surface(color = Color(0xFFFCEBCF), shape = RoundedCornerShape(12.dp)) {
            Text(badge, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8A5300), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
        }
        trailing?.invoke(this)
    }
    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun VSpace(h: Int = 16) = Spacer(Modifier.height(h.dp))
