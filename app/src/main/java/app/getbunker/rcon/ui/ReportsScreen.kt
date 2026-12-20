package app.getbunker.rcon.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.getbunker.rcon.core.ServerSession
import app.getbunker.rcon.rcon.Cmd
import app.getbunker.rcon.rcon.PlayerReport

/**
 * F7 reports from players on this server, newest first. Tapping a report opens the reported player's card, so the admin
 * can look at them, spectate, kick or ban straight away.
 */
@Composable
fun ReportsScreen(session: ServerSession, nav: NavController) {
    val reports by session.reports.reports.collectAsState()
    val players by session.players.collectAsState()
    var target by remember { mutableStateOf<PlayerTarget?>(null) }
    var showFeedback by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { session.reports.markRead(); onDispose { session.reports.markRead() } }

    val shown = remember(reports, showFeedback) { reports.filter { it.aboutPlayer || showFeedback } }
    val feedbackCount = remember(reports) { reports.count { !it.aboutPlayer } }
    // How often each player has been reported, so repeat names stand out.
    val counts = remember(reports) { reports.filter { it.aboutPlayer }.groupingBy { it.targetId }.eachCount() }

    ToolScreen("Player reports", nav, actions = {
        if (reports.isNotEmpty()) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear reports") }
    }) { pad, notify ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (feedbackCount > 0) Row(Modifier.padding(horizontal = 16.dp)) {
                FilterChip(selected = showFeedback, onClick = { showFeedback = !showFeedback }, label = { Text("Show feedback too ($feedbackCount)") })
            }
            if (shown.isEmpty()) EmptyState(
                Icons.Filled.Flag, "No reports yet",
                "When a player presses F7 and reports someone on this server, it shows up here and you get a notification. " +
                    "Reports are kept on this phone, the last ${app.getbunker.rcon.core.ReportStore.MAX}.",
            ) else LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { "${it.timeMillis}-${it.reporterId}-${it.targetId}-${it.subject.hashCode()}" }) { r ->
                    ReportRow(r, counts[r.targetId] ?: 0, online = players.any { it.steamId == r.targetId }) {
                        if (r.aboutPlayer && Cmd.isSteamId(r.targetId)) target = PlayerTarget(r.targetId, r.targetName, online = players.any { it.steamId == r.targetId })
                    }
                    HorizontalDivider(color = B.c.border)
                }
            }
        }
        if (confirmClear) ConfirmDialog("Clear reports", "Remove all ${reports.size} reports for this server from this phone?", "Clear",
            onConfirm = { session.reports.clear(); notify("Reports cleared") }, onDismiss = { confirmClear = false })
        PlayerActionsHost(session, target, onDismiss = { target = null }, notify = notify)
    }
}

@Composable
private fun ReportRow(r: PlayerReport, timesReported: Int, online: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(enabled = r.aboutPlayer, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(r.typeLabel.replaceFirstChar { it.uppercase() }, if (r.type == "cheat" || r.typeLabel == "cheat") B.c.err else B.c.warn)
            Text(
                if (r.aboutPlayer) r.targetName.ifBlank { r.targetId } else "Feedback",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (online) Pill("online", B.c.ok)
        }
        if (r.subject.isNotBlank()) Text(r.subject, style = MaterialTheme.typography.bodyLarge)
        if (r.message.isNotBlank() && r.message != r.subject) Text(r.message, color = B.c.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.size(2.dp))
        Text(
            "by ${r.reporterName.ifBlank { r.reporterId }}  ·  ${relativeTime(r.timeMillis)}" +
                if (timesReported > 1) "  ·  reported $timesReported times" else "",
            color = if (timesReported > 2) B.c.warn else B.c.dim, style = MaterialTheme.typography.bodySmall,
        )
    }
}
