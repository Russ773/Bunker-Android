@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.getbunker.rcon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.getbunker.rcon.core.ServerSession
import app.getbunker.rcon.core.WipeMath
import app.getbunker.rcon.core.WipePlan
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale

/** The next wipe on the dashboard, with a countdown. Tap to set the server's own wipe schedule and warnings. */
@Composable
fun WipeCard(session: ServerSession) {
    val app = LocalApp.current
    val settings by app.settings.state.collectAsState()
    val plan = settings.wipePlans[session.profile.id] ?: WipePlan()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }

    val (wipe, forced) = WipeMath.next(plan, now)
    val whenText = SimpleDateFormat("EEE d MMM, HH:mm", Locale.UK).format(Date(wipe))
    Panel(Modifier.fillMaxWidth().clickable { editing = true }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EventRepeat, contentDescription = null, tint = B.c.accent)
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text("${if (forced) "Forced wipe" else "Next wipe"} in ${WipeMath.countdown(wipe - now)}", fontWeight = FontWeight.SemiBold)
                Text(
                    whenText + if (plan.warnPlayers) "  ·  players are warned" else "",
                    style = MaterialTheme.typography.bodySmall, color = B.c.muted,
                )
            }
            Text("Edit", color = B.c.accent, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (editing) WipeDialog(plan, onSave = { p -> app.settings.update { s -> s.copy(wipePlans = s.wipePlans + (session.profile.id to p)) } }, onDismiss = { editing = false })
}

@Composable
private fun WipeDialog(plan: WipePlan, onSave: (WipePlan) -> Unit, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    var custom by remember { mutableStateOf(plan.mode == WipePlan.CUSTOM) }
    val start = if (plan.customMillis > 0) Instant.ofEpochMilli(plan.customMillis).atZone(zone)
        else LocalDate.now(zone).plusDays(7).atTime(19, 0).atZone(zone)
    var date by remember { mutableStateOf(start.toLocalDate()) }
    var time by remember { mutableStateOf(start.toLocalTime().withSecond(0).withNano(0)) }
    var repeat by remember { mutableStateOf(plan.repeatDays) }
    var warn by remember { mutableStateOf(plan.warnPlayers) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wipe schedule") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Every server wipes on the forced wipe, the first Thursday of each month. Add your own if you wipe more often. Bunker only counts down and warns; your host does the wipe.", color = B.c.muted, style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!custom, { custom = false }, label = { Text("Forced wipe only") })
                    FilterChip(custom, { custom = true }, label = { Text("My own schedule") })
                }
                if (custom) {
                    Text("NEXT WIPE", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickDate = true }) { Text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))) }
                        OutlinedButton(onClick = { pickTime = true }) { Text(time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))) }
                    }
                    Text("REPEAT", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Just once", 7 to "Every week", 14 to "Every 2 weeks").forEach { (d, label) -> FilterChip(repeat == d, { repeat = d }, label = { Text(label) }) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Warn players in chat")
                        Text("\"Server wipe in 60 minutes!\", then at 30, 10, 5 and 1 minutes. Bunker must be connected.", color = B.c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(warn, { warn = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val millis = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                onSave(WipePlan(if (custom) WipePlan.CUSTOM else WipePlan.FORCED, if (custom) millis else plan.customMillis, if (custom) repeat else plan.repeatDays, warn))
                onDismiss()
            }) { Text("Save", color = B.c.accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = B.c.muted) } },
        containerColor = B.c.panel,
    )

    if (pickDate) {
        // The date picker works in UTC midnights; convert to and from a plain date so time zones cannot shift the day.
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK", color = B.c.accent) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel", color = B.c.muted) } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Wipe time") },
            text = { TimePicker(state) },
            confirmButton = { TextButton(onClick = { time = LocalTime.of(state.hour, state.minute); pickTime = false }) { Text("OK", color = B.c.accent) } },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel", color = B.c.muted) } },
            containerColor = B.c.panel,
        )
    }
}
