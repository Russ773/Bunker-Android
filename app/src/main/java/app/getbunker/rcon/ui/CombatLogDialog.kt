package app.getbunker.rcon.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.getbunker.rcon.core.ServerSession
import app.getbunker.rcon.rcon.CombatLogParser
import app.getbunker.rcon.rcon.Fmt

/**
 * The player's recent combat: who they hit and who hit them, with weapon, body part, distance and health.
 * Uses the server's own `combatlog <steamid>` command. The server hides the last few seconds (server.combatlogdelay).
 */
@Composable
fun CombatLogDialog(session: ServerSession, steamId: String, name: String, onDismiss: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var hits by remember { mutableStateOf<List<CombatLogParser.Hit>?>(null) }
    var raw by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    val app = LocalApp.current
    // "rifle.ak" reads better as "Assault Rifle": use the item list Bunker already has.
    val nameOf: (String) -> String = { code -> app.items.find(code)?.name ?: code }

    LaunchedEffect(reload) {
        loading = true
        raw = try { session.query("combatlog \"$steamId\"", 8000) } catch (e: Exception) { "Could not get the combat log: ${e.message}" }
        hits = CombatLogParser.parse(raw)?.reversed()   // newest first
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Combat log: $name") },
        text = {
            Column {
                val list = hits
                when {
                    loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = B.c.accent) }
                    list == null -> {
                        // Not a table we understand: show what the server said, as it said it.
                        Text("The server replied:", color = B.c.muted, style = MaterialTheme.typography.bodySmall)
                        Box(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                            Text(raw.ifBlank { "(nothing)" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    list.isEmpty() -> Text("No hits recorded for $name yet. The server keeps only the last few, and hides the most recent seconds.", color = B.c.muted)
                    else -> {
                        val heads = list.count { it.headshot }
                        Text(
                            "${list.size} hits, newest first" + if (heads > 0) "  ·  $heads to the head" else "",
                            color = B.c.muted, style = MaterialTheme.typography.bodySmall,
                        )
                        LazyColumn(Modifier.heightIn(max = 420.dp)) {
                            itemsIndexed(list) { _, h -> HitRow(h, steamId, nameOf); HorizontalDivider(color = B.c.border) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { reload++ }, enabled = !loading) { Text("Refresh", color = B.c.accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = B.c.muted) } },
        containerColor = B.c.panel,
    )
}

@Composable
private fun HitRow(h: CombatLogParser.Hit, playerId: String, nameOf: (String) -> String) {
    val outgoing = h.attackerId == playerId
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(if (outgoing) "hit" else "hit by", if (outgoing) B.c.warn else B.c.muted)
            Text(if (outgoing) h.target.ifBlank { "?" } else h.attacker.ifBlank { "?" }, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            if (h.headshot) Pill("head", B.c.err)
        }
        val far = (h.metres ?: 0.0) >= 150
        Text(
            listOf(nameOf(h.weapon), h.ammo.takeIf { it.isNotBlank() && it != "N/A" }?.let(nameOf), h.area.takeIf { it.isNotBlank() }, h.distance).filterNotNull().joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall, color = if (far) B.c.warn else B.c.text,
        )
        Text(
            "HP ${h.oldHp} to ${h.newHp}" + (h.secondsAgo?.let { "  ·  ${Fmt.duration(it.toLong())} ago" } ?: "") + if (h.info.isNotBlank()) "  ·  ${h.info}" else "",
            style = MaterialTheme.typography.bodySmall, color = B.c.dim,
        )
    }
}
