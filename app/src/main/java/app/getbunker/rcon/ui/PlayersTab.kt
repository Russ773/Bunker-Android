@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.getbunker.rcon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.getbunker.rcon.core.ConnState
import app.getbunker.rcon.core.ServerSession
import app.getbunker.rcon.rcon.Cmd
import app.getbunker.rcon.rcon.Fmt
import app.getbunker.rcon.rcon.GroupAction
import app.getbunker.rcon.rcon.PlayerInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class PlayerSort(val label: String) { Name("Name"), Ping("Ping (lowest first)"), Time("Time online (longest first)"), Health("Health (lowest first)") }

@Composable
fun PlayersTab(session: ServerSession, notify: (String) -> Unit) {
    val players by session.players.collectAsState()
    val state by session.state.collectAsState()
    val notes by session.tracker.records.collectAsState()
    val watchList by LocalApp.current.settings.state.collectAsState()
    val watchedIds = remember(watchList.watchList) { watchList.watchList.map { it.steamId }.toSet() }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(PlayerSort.Name) }
    var sortMenu by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<PlayerTarget?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Select mode: long-press a player (or tap the tick button) to choose several, then act on them all at once.
    var selected by remember { mutableStateOf(setOf<String>()) }
    val selecting = selected.isNotEmpty()
    var groupDialog by remember { mutableStateOf<GroupDialog?>(null) }
    var sending by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val chosen = selected.filter { id -> players.any { it.steamId == id } }
    val chosenText = if (chosen.size == 1) players.first { it.steamId == chosen[0] }.name.ifBlank { chosen[0] } else "${chosen.size} players"

    fun runGroup(cmds: List<String>, done: String) {
        if (cmds.isEmpty()) return
        scope.launch {
            sending = 0 to cmds.size
            cmds.forEachIndexed { i, c -> session.command(c); sending = i + 1 to cmds.size; delay(150) }
            sending = null; selected = emptySet(); notify(done)
        }
    }

    val shown = remember(players, query, sort) {
        val q = query.trim()
        players.filter { q.isEmpty() || it.name.contains(q, true) || it.steamId.contains(q) }.let { list ->
            when (sort) {
                PlayerSort.Name -> list.sortedBy { it.name.lowercase() }
                PlayerSort.Ping -> list.sortedBy { it.ping }
                PlayerSort.Time -> list.sortedByDescending { it.connectedSeconds }
                PlayerSort.Health -> list.sortedBy { it.health }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (selecting) Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { selected = emptySet() }) { Icon(Icons.Filled.Close, contentDescription = "Stop selecting") }
            Text(sending?.let { (d, a) -> "Sending $d of $a..." } ?: "${chosen.size} selected", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { selected = shown.map { it.steamId }.filter(Cmd::isSteamId).toSet() }) { Text(if (query.isBlank()) "Select all" else "Select all shown", color = B.c.accent) }
        } else Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text("Search ${players.size} players") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") } },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { selected = shown.take(1).map { it.steamId }.filter(Cmd::isSteamId).toSet() }, enabled = shown.isNotEmpty() && state == ConnState.Connected) {
                Icon(Icons.Filled.Checklist, contentDescription = "Select players")
            }
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    PlayerSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label, color = if (s == sort) B.c.accent else B.c.text) }, onClick = { sort = s; sortMenu = false })
                    }
                }
            }
        }

        PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refreshing = true; scope.launch { session.refresh(); refreshing = false } }, modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (shown.isEmpty()) {
                EmptyState(
                    Icons.Filled.People,
                    if (state != ConnState.Connected) "Not connected" else if (players.isEmpty()) "Nobody is online" else "No matches",
                    if (state != ConnState.Connected) "Connect to a server to see who is online." else if (players.isEmpty()) "Players appear here as soon as they join. Pull down to refresh." else "Try a different name or Steam ID.",
                )
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(shown, key = { it.steamId.ifEmpty { it.name } }) { p ->
                        val id = p.steamId
                        fun toggle() { if (Cmd.isSteamId(id) && sending == null) selected = if (id in selected) selected - id else selected + id }
                        PlayerRow(
                            p, hasNote = notes[id]?.note?.isNotEmpty() == true, watched = watchedIds.contains(id),
                            checked = if (selecting) id in selected else null,
                            onLongClick = { if (state == ConnState.Connected) toggle() },
                        ) { if (selecting) toggle() else target = PlayerTarget(id, p.name, p.ping, true) }
                        HorizontalDivider(color = B.c.border, modifier = Modifier.padding(start = 72.dp))
                    }
                }
            }
        }

        if (selecting) {
            HorizontalDivider(color = B.c.border)
            val busy = sending != null || state != ConnState.Connected || chosen.isEmpty()
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GroupButton(Icons.Filled.ExitToApp, "Kick", !busy, B.c.err) { groupDialog = GroupDialog.Kick }
                GroupButton(Icons.Filled.VolumeOff, "Mute", !busy) { groupDialog = GroupDialog.Mute }
                GroupButton(Icons.Filled.VolumeUp, "Unmute", !busy) { runGroup(GroupAction.unmute(chosen), "Unmute sent for $chosenText") }
                GroupButton(Icons.Filled.NearMe, "Teleport", !busy && players.size > 1) { groupDialog = GroupDialog.Teleport }
                GroupButton(Icons.Filled.CardGiftcard, "Give", !busy) { groupDialog = GroupDialog.Give }
            }
        }
    }

    when (groupDialog) {
        GroupDialog.Kick -> InputDialog(
            title = "Kick $chosenText", label = "Reason (the players see this)", initial = "Kicked by admin", confirmText = "Kick",
            onConfirm = { r -> runGroup(GroupAction.kick(chosen, r), "Kick sent for $chosenText") }, onDismiss = { groupDialog = null },
        )
        GroupDialog.Mute -> ConfirmDialog("Mute players", "Mute $chosenText in chat?", "Mute",
            onConfirm = { runGroup(GroupAction.mute(chosen), "Mute sent for $chosenText") }, onDismiss = { groupDialog = null })
        GroupDialog.Give -> GiveItemDialog(
            title = "Give item to $chosenText",
            onGive = { item, amount -> runGroup(GroupAction.give(chosen, item, amount), "Gave $amount x $item to $chosenText") },
            onDismiss = { groupDialog = null },
        )
        GroupDialog.Teleport -> {
            val others = players.filter { Cmd.isSteamId(it.steamId) }.sortedBy { it.name.lowercase() }
            AlertDialog(
                onDismissRequest = { groupDialog = null },
                title = { Text("Teleport $chosenText to...") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(others, key = { it.steamId }) { o ->
                            Text(o.name.ifBlank { o.steamId } + if (o.steamId in chosen) "  (selected)" else "",
                                Modifier.fillMaxWidth().clickable {
                                    val cmds = GroupAction.teleportTo(chosen, o.steamId)
                                    val moved = if (cmds.size == 1) "1 player" else "${cmds.size} players"
                                    runGroup(cmds, "Teleport sent: $moved to ${o.name.ifBlank { o.steamId }}")
                                    groupDialog = null
                                }.padding(vertical = 12.dp))
                            HorizontalDivider(color = B.c.border)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { groupDialog = null }) { Text("Cancel", color = B.c.muted) } },
                containerColor = B.c.panel,
            )
        }
        null -> {}
    }
    PlayerActionsHost(session, target, onDismiss = { target = null }, notify = notify)
}

private enum class GroupDialog { Kick, Mute, Teleport, Give }

@Composable
private fun GroupButton(icon: ImageVector, label: String, enabled: Boolean, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val tint = if (!enabled) B.c.dim else if (color == Color.Unspecified) B.c.text else color
    Column(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun PlayerRow(p: PlayerInfo, hasNote: Boolean, watched: Boolean, checked: Boolean? = null, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (checked != null) Checkbox(checked, onCheckedChange = null, modifier = Modifier.size(42.dp)) else Avatar(p.name)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name.ifBlank { "(no name)" }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (watched) { Spacer(Modifier.size(8.dp)); Pill("watching", B.c.err) }
                if (hasNote) { Spacer(Modifier.size(8.dp)); Pill("note", B.c.warn) }
            }
            Text("${p.steamId}  ·  ${Fmt.duration(p.connectedSeconds)} online", style = MaterialTheme.typography.bodySmall, color = B.c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${p.ping} ms", color = pingTint(p.ping), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("${p.health.toInt()} hp", style = MaterialTheme.typography.bodySmall, color = B.c.muted)
        }
    }
}

@Composable
fun pingTint(ping: Int) = when {
    ping < 100 -> B.c.ok
    ping < 200 -> B.c.warn
    else -> B.c.err
}

@Composable
fun Avatar(name: String, size: Int = 42, online: Boolean? = null) {
    val letter = name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
    Box(Modifier.size(size.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().clip(CircleShape).background(B.c.selection)) {
            Text(letter, color = B.c.accent, fontWeight = FontWeight.Bold)
        }
        if (online != null) Box(
            Modifier.align(Alignment.BottomEnd).size(13.dp).clip(CircleShape).background(B.c.bg).padding(2.dp).clip(CircleShape).background(if (online) B.c.ok else B.c.dim),
        )
    }
}
