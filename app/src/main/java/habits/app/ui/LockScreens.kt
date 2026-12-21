package habits.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import habits.app.R
import habits.core.SentReport

/** Shown once after an update that fixes a report sent from this phone. */
@Composable
fun FixedDialog(fixed: List<SentReport>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (fixed.size == 1) "Your report is fixed" else "Your reports are fixed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fixed.forEach { Text("${it.id} (${it.summary}) is fixed in version ${it.fixedIn}.") }
                Text("Thank you for helping us improve the app.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** Shown instead of the app while it is locked. Habits are not drawn behind it. */
@Composable
fun LockScreen(onUnlock: () -> Unit, message: String?) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(64.dp))
            Text("${stringResource(R.string.app_name)} is locked", style = MaterialTheme.typography.headlineSmall)
            message?.let { Text(it) }
            Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth().height(Sizes.primaryAction)) {
                Text("Unlock", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
