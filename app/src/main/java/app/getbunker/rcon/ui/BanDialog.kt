package app.getbunker.rcon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.getbunker.rcon.rcon.BanLength
import app.getbunker.rcon.rcon.Cmd

/**
 * The ban box, used from a player's card and from the ban list. Asks for a reason and how long.
 * With [fixedId] the player is already known; without it the admin types a Steam ID and an optional name.
 * [onBan] gets (steamId, name, reason, days), days null meaning permanent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BanDialog(
    title: String,
    fixedId: String? = null,
    fixedName: String = "",
    onBan: (String, String, String, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var id by remember { mutableStateOf(fixedId.orEmpty()) }
    var name by remember { mutableStateOf(fixedName) }
    var reason by remember { mutableStateOf("Banned by admin") }
    var days by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (fixedId != null) Text(fixedId, color = B.c.muted, style = MaterialTheme.typography.bodyMedium)
                else {
                    OutlinedTextField(id, { id = it.filter(Char::isDigit).take(17) }, label = { Text("Steam ID (17 digits)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(reason, { reason = it }, label = { Text("Reason (the player sees this)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("HOW LONG", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BanLength.options.forEach { o ->
                        FilterChip(
                            selected = days == o.days, onClick = { days = o.days }, label = { Text(o.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = if (o.days == null) B.c.err.copy(alpha = 0.25f) else B.c.warn.copy(alpha = 0.25f)),
                        )
                    }
                }
                Text(BanLength.describe(days), color = if (days == null) B.c.err else B.c.warn, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = Cmd.isSteamId(id), onClick = { onBan(id, name.trim(), reason.trim(), days); onDismiss() }) {
                Text(if (days == null) "Ban" else "Ban for ${BanLength.options.first { it.days == days }.label}", color = B.c.err, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = B.c.muted) } },
        containerColor = B.c.panel,
    )
}
