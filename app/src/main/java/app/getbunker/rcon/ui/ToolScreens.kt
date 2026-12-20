@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.getbunker.rcon.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.getbunker.rcon.core.ConnState
import app.getbunker.rcon.core.ItemInfo
import app.getbunker.rcon.core.ServerSession
import app.getbunker.rcon.data.CommandShortcut
import app.getbunker.rcon.data.GiveKit
import app.getbunker.rcon.data.KitItem
import app.getbunker.rcon.rcon.Cmd
import app.getbunker.rcon.rcon.Fmt
import app.getbunker.rcon.rcon.MassGive
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The frame every tool screen shares: a title bar with a back button, a snackbar, and a `notify` function for results. */
@Composable
fun ToolScreen(
    title: String,
    nav: NavController,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    content: @Composable (PaddingValues, (String) -> Unit) -> Unit,
) {
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(msg) } }
    Scaffold(
        containerColor = B.c.bg,
        topBar = { BunkerTopBar(title, onBack = { nav.popBackStack() }, actions = actions) },
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = fab,
    ) { pad -> content(pad, notify) }
}

// -------------------------------------------------------------------------------------------------------- quick actions

@Composable
fun QuickActionsScreen(session: ServerSession, nav: NavController) {
    val scope = rememberCoroutineScope()
    val state by session.state.collectAsState()
    val connected = state == ConnState.Connected
    var confirmRestart by remember { mutableStateOf<Int?>(null) }
    var customTime by remember { mutableStateOf(false) }
    var customRestart by remember { mutableStateOf(false) }

    ToolScreen("Quick actions", nav) { pad, notify ->
        fun run(cmd: String, done: String) = scope.launch { val r = session.run(cmd); notify(r?.lineSequence()?.firstOrNull()?.take(100)?.let { "$done: $it" } ?: done) }

        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!connected) Text("Connect to a server to use these.", color = B.c.warn, modifier = Modifier.padding(vertical = 8.dp))

            Text("SERVER", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { run("server.save", "World save requested") }, enabled = connected, colors = ButtonDefaults.buttonColors(containerColor = B.c.accent)) { Text("Save world") }
                OutlinedButton(onClick = { run("server.writecfg", "Config written") }, enabled = connected) { Text("Write config") }
            }

            Text("SET THE TIME OF DAY", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Morning 8:00" to 8, "Noon 12:00" to 12, "Evening 18:00" to 18, "Midnight 0:00" to 0).forEach { (label, hour) ->
                    AssistChip(onClick = { run("env.time $hour", "Time set to $label") }, enabled = connected, label = { Text(label) })
                }
                AssistChip(onClick = { customTime = true }, enabled = connected, label = { Text("Other hour...") })
            }

            Text("SHUT DOWN WITH A COUNTDOWN", style = MaterialTheme.typography.labelMedium, color = B.c.muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 5, 10, 15, 30).forEach { m ->
                    AssistChip(onClick = { confirmRestart = m }, enabled = connected, label = { Text("In $m min") })
                }
                AssistChip(onClick = { customRestart = true }, enabled = connected, label = { Text("Other...") })
            }
            Text(
                "Players are warned first. Rust's restart command stops the server, so your host must start it again, and it cannot be cancelled from here.",
                style = MaterialTheme.typography.bodySmall, color = B.c.muted, modifier = Modifier.padding(top = 8.dp),
            )
            Spacer(Modifier.size(24.dp))
        }

        confirmRestart?.let { m ->
            ConfirmDialog(
                "Restart server", "Shut the server down in $m minute${if (m == 1) "" else "s"}?\n\nPlayers are warned first. Your host must start it again.",
                "Restart", destructive = true,
                onConfirm = { run("restart ${m * 60} \"Server restarting\"", "Restart in $m minute${if (m == 1) "" else "s"} requested") },
                onDismiss = { confirmRestart = null },
            )
        }
        if (customTime) InputDialog("Set the time", "Hour (0 to 24)", "12", numeric = true, allowEmpty = false, confirmText = "Set",
            onConfirm = { h -> h.toIntOrNull()?.takeIf { it in 0..24 }?.let { run("env.time $it", "Time set to $it:00") } ?: notify("Enter an hour from 0 to 24") },
            onDismiss = { customTime = false })
        if (customRestart) InputDialog("Restart countdown", "Minutes (1 to 120)", "5", numeric = true, allowEmpty = false, confirmText = "Next",
            onConfirm = { m -> m.toIntOrNull()?.takeIf { it in 1..120 }?.let { confirmRestart = it } ?: notify("Enter 1 to 120 minutes") },
            onDismiss = { customRestart = false })
    }
}

// -------------------------------------------------------------------------------------------------------- announce

@Composable
fun AnnounceScreen(session: ServerSession, nav: NavController) {
    val app = LocalApp.current
    val settings by app.settings.state.collectAsState()
    val state by session.state.collectAsState()
    val connected = state == ConnState.Connected
    var text by remember { mutableStateOf("") }

    ToolScreen("Announce", nav) { pad, notify ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Spacer(Modifier.size(8.dp))
            OutlinedTextField(text, { text = it }, label = { Text("Message for all players") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5)
            Spacer(Modifier.size(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { session.command("say " + Cmd.quote(text)); notify("Sent to everyone"); },
                    enabled = connected && text.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = B.c.accent),
                ) { Icon(Icons.Filled.Campaign, contentDescription = null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Send to everyone") }
                OutlinedButton(
                    onClick = {
                        val t = text.trim()
                        if (t !in settings.savedAnnouncements) app.settings.update { it.copy(savedAnnouncements = it.savedAnnouncements + t) }
                        notify("Message saved")
                    },
                    enabled = text.isNotBlank() && text.trim() !in settings.savedAnnouncements,
                ) { Text("Save") }
            }
            if (!connected) Text("Connect to a server to send messages.", color = B.c.warn, modifier = Modifier.padding(top = 8.dp))

            SectionHeader("Saved messages", Modifier.padding(start = 0.dp))
            if (settings.savedAnnouncements.isEmpty()) Text("Messages you save show up here so you can reuse them with one tap.", color = B.c.muted, style = MaterialTheme.typography.bodySmall)
            settings.savedAnnouncements.forEach { m ->
                Row(Modifier.fillMaxWidth().clickable { text = m }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(m, Modifier.weight(1f))
                    IconButton(onClick = { app.settings.update { it.copy(savedAnnouncements = it.savedAnnouncements - m) } }) { Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = B.c.muted) }
                }
                HorizontalDivider(color = B.c.border)
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

// -------------------------------------------------------------------------------------------------------- shortcuts

@Composable
fun ShortcutsScreen(session: ServerSession, nav: NavController) {
    val app = LocalApp.current
    val settings by app.settings.state.collectAsState()
    val state by session.state.collectAsState()
    val connected = state == ConnState.Connected
    var editing by remember { mutableStateOf<CommandShortcut?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<CommandShortcut?>(null) }

    ToolScreen("Shortcuts", nav, fab = {
        FloatingActionButton(onClick = { adding = true }, containerColor = B.c.accent, contentColor = androidx.compose.ui.graphics.Color.White) { Icon(Icons.Filled.Add, contentDescription = "Add shortcut") }
    }) { pad, notify ->
        if (settings.shortcuts.isEmpty()) {
            Box(Modifier.padding(pad)) { EmptyState(Icons.Filled.TouchApp, "No shortcuts yet", "Make a button for any console command. Shortcuts also appear on the Dashboard.") }
        } else {
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(settings.shortcuts, key = { it.id }) { sc ->
                    var menu by remember { mutableStateOf(false) }
                    Panel(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(sc.label.ifBlank { sc.command }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sc.command, style = MaterialTheme.typography.bodySmall, color = B.c.muted, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = { if (sc.confirm) confirm = sc else { session.command(sc.command); notify("Ran: ${sc.command}") } },
                                enabled = connected,
                            ) { Icon(Icons.Filled.PlayArrow, contentDescription = "Run", tint = if (connected) B.c.accent else B.c.dim) }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; editing = sc })
                                    DropdownMenuItem(text = { Text("Delete", color = B.c.err) }, onClick = { menu = false; app.settings.update { it.copy(shortcuts = it.shortcuts - sc) } })
                                }
                            }
                        }
                    }
                }
            }
        }
        if (adding || editing != null) {
            ShortcutDialog(editing, onSave = { saved ->
                app.settings.update { s ->
                    val i = s.shortcuts.indexOfFirst { it.id == saved.id }
                    s.copy(shortcuts = if (i >= 0) s.shortcuts.toMutableList().also { it[i] = saved } else s.shortcuts + saved)
                }
            }, onDismiss = { adding = false; editing = null })
        }
        confirm?.let { sc ->
            ConfirmDialog(sc.label.ifBlank { "Run command" }, "Run this command?\n\n${sc.command}", "Run", onConfirm = { session.command(sc.command); notify("Ran: ${sc.command}") }, onDismiss = { confirm = null })
        }
    }
}

@Composable
private fun ShortcutDialog(existing: CommandShortcut?, onSave: (CommandShortcut) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf(existing?.label.orEmpty()) }
    var command by remember { mutableStateOf(existing?.command.orEmpty()) }
    var confirm by remember { mutableStateOf(existing?.confirm ?: false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add shortcut" else "Edit shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(label, { label = it }, label = { Text("Button label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(command, { command = it }, label = { Text("Console command") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Ask before running", Modifier.weight(1f)); Switch(confirm, { confirm = it }) }
            }
        },
        confirmButton = {
            TextButton(enabled = command.isNotBlank(), onClick = {
                onSave((existing ?: CommandShortcut()).copy(label = label.trim(), command = command.trim(), confirm = confirm)); onDismiss()
            }) { Text("Save", color = B.c.accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = B.c.muted) } },
        containerColor = B.c.panel,
    )
}

// -------------------------------------------------------------------------------------------------------- give items

@Composable
fun GiveItemsScreen(session: ServerSession, nav: NavController) {
    var mass by remember { mutableStateOf(false) }
    ToolScreen("Give items", nav) { pad, notify ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!mass, { mass = false }, label = { Text("Single") })
                FilterChip(mass, { mass = true }, label = { Text("Mass give") })
            }
            Spacer(Modifier.size(4.dp))
            if (mass) MassGivePanel(session, notify, Modifier.weight(1f)) else SingleGivePanel(session, notify, Modifier.weight(1f))
        }
    }
}

/** One item to one player or to everyone online. */
@Composable
private fun SingleGivePanel(session: ServerSession, notify: (String) -> Unit, modifier: Modifier) {
    val players by session.players.collectAsState()
    val state by session.state.collectAsState()
    val connected = state == ConnState.Connected
    var item by remember { mutableStateOf<ItemInfo?>(null) }
    var amount by remember { mutableStateOf("100") }
    var targetId by remember { mutableStateOf<String?>(null) } // null = everyone
    var menu by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    val n = amount.toIntOrNull()
    val valid = connected && item != null && n != null && n in 1..100000
    val targetName = players.firstOrNull { it.steamId == targetId }?.name
    val scope = rememberCoroutineScope()

    fun give() {
        val it = item ?: return
        val count = n ?: return
        scope.launch {
            val cmd = if (targetId == null) "inventory.giveall \"${it.shortname}\" $count" else "inventory.giveto \"$targetId\" \"${it.shortname}\" $count"
            val reply = session.run(cmd)
            notify(reply?.lineSequence()?.firstOrNull()?.take(100) ?: "Gave $count x ${it.name} to ${targetName ?: "everyone online"}")
        }
    }
    Column(modifier) {
        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                Text("To: " + (targetName ?: if (targetId != null) targetId!! else "Everyone online"), modifier = Modifier.weight(1f))
                Text("v")
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Everyone online") }, onClick = { targetId = null; menu = false })
                players.sortedBy { it.name.lowercase() }.forEach { p ->
                    DropdownMenuItem(text = { Text(p.name.ifBlank { p.steamId }) }, onClick = { targetId = p.steamId; menu = false })
                }
            }
        }
        Spacer(Modifier.size(8.dp))
        ItemSearch(item, onPick = { item = it }, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 10, 100, 1000, 10000).forEach { v -> FilterChip(amount == v.toString(), { amount = v.toString() }, label = { Text("$v") }) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                amount, { amount = it.filter(Char::isDigit).take(6) }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            )
            Spacer(Modifier.size(12.dp))
            Button(onClick = { if (targetId == null) confirmAll = true else give() }, enabled = valid, colors = ButtonDefaults.buttonColors(containerColor = B.c.accent)) { Text("Give") }
        }
    }
    if (confirmAll) ConfirmDialog(
        "Give to everyone", "Give $n x ${item?.name} to EVERY player online?", "Give to all", destructive = true,
        onConfirm = ::give, onDismiss = { confirmAll = false },
    )
}

/** A list of items, given to everyone online or to ticked players in one go. */
@Composable
private fun MassGivePanel(session: ServerSession, notify: (String) -> Unit, modifier: Modifier) {
    val players by session.players.collectAsState()
    val state by session.state.collectAsState()
    val connected = state == ConnState.Connected
    var lines by remember { mutableStateOf(listOf<MassGive.Line>()) }
    val infos = remember { mutableStateMapOf<String, ItemInfo>() }   // shortname -> item, for names and pictures in the list
    var everyone by remember { mutableStateOf(true) }
    var ticked by remember { mutableStateOf(setOf<String>()) }
    var picking by remember { mutableStateOf(false) }
    var item by remember { mutableStateOf<ItemInfo?>(null) }
    var amount by remember { mutableStateOf("100") }
    var confirm by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var savingKit by remember { mutableStateOf(false) }
    var kitToDelete by remember { mutableStateOf<GiveKit?>(null) }
    val scope = rememberCoroutineScope()
    val app = LocalApp.current
    val kits = app.settings.state.collectAsState().value.giveKits

    fun loadKit(k: GiveKit) {
        lines = k.items.map { MassGive.Line(it.shortname, it.amount) }.take(MassGive.MAX_ITEMS)
        k.items.forEach { ki -> app.items.find(ki.shortname)?.let { infos[ki.shortname] = it } }
        notify("Loaded \"${k.name}\"")
    }

    val n = amount.toIntOrNull()
    val chosen = ticked.filter { id -> players.any { it.steamId == id } }   // only players still online
    val commands = MassGive.commands(lines, if (everyone) null else chosen)
    val who = when {
        everyone -> "everyone online"
        chosen.size == 1 -> players.first { it.steamId == chosen[0] }.name.ifBlank { chosen[0] }
        else -> "${chosen.size} players"
    }
    val itemsText = if (lines.size == 1) "1 item" else "${lines.size} items"
    val canAdd = item != null && n != null && n in 1..MassGive.MAX_AMOUNT &&
        (lines.size < MassGive.MAX_ITEMS || lines.any { it.shortname == item!!.shortname })

    fun giveAll() {
        val list = commands
        val what = itemsText; val to = who
        scope.launch {
            progress = 0 to list.size
            list.forEachIndexed { i, cmd ->
                session.command(cmd)
                progress = i + 1 to list.size
                delay(150)   // a short gap so a big list does not flood the server
            }
            progress = null
            notify("Gave $what to $to")
        }
    }

    Column(modifier) {
        OutlinedButton(onClick = { picking = true }, enabled = progress == null, modifier = Modifier.fillMaxWidth()) {
            Text("To: " + if (everyone) "Everyone online" else if (chosen.isEmpty()) "Choose players" else who, modifier = Modifier.weight(1f))
            Text("v")
        }
        if (kits.isNotEmpty()) {
            // Saved kits: tap to load, long-press to delete.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Kits", style = MaterialTheme.typography.labelLarge, color = B.c.muted)
                kits.forEach { k ->
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, B.c.border, RoundedCornerShape(8.dp))
                        .combinedClickable(enabled = progress == null, onClick = { loadKit(k) }, onLongClick = { kitToDelete = k })
                        .padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text("${k.name} (${k.items.size})", maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.size(8.dp))
        ItemSearch(item, onPick = { item = it }, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 10, 100, 1000, 10000).forEach { v -> FilterChip(amount == v.toString(), { amount = v.toString() }, label = { Text("$v") }) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                amount, { amount = it.filter(Char::isDigit).take(6) }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
            )
            Spacer(Modifier.size(12.dp))
            OutlinedButton(onClick = {
                val it = item ?: return@OutlinedButton
                infos[it.shortname] = it
                lines = MassGive.add(lines, MassGive.Line(it.shortname, n!!))
                item = null
            }, enabled = canAdd && progress == null) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)); Spacer(Modifier.size(4.dp)); Text("Add")
            }
        }
        if (lines.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("To give ($itemsText)", style = MaterialTheme.typography.labelLarge, color = B.c.muted, modifier = Modifier.weight(1f))
                TextButton(onClick = { savingKit = true }, enabled = progress == null) { Text("Save as kit", color = B.c.accent) }
                TextButton(onClick = { lines = emptyList() }, enabled = progress == null) { Text("Clear", color = B.c.muted) }
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 168.dp).verticalScroll(rememberScrollState())) {
                lines.forEach { line ->
                    val info = infos[line.shortname]
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (info != null) ItemIcon(info, 32)
                        Spacer(Modifier.size(10.dp))
                        Text(info?.name ?: line.shortname, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("x ${String.format(Locale.UK, "%,d", line.amount)}", fontWeight = FontWeight.SemiBold)
                        IconButton(onClick = { lines = lines.filter { it.shortname != line.shortname } }, enabled = progress == null) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove ${info?.name ?: line.shortname}", tint = B.c.muted)
                        }
                    }
                }
            }
        }
        Button(
            onClick = { confirm = true },
            enabled = connected && progress == null && commands.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = B.c.accent),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        ) {
            Text(progress?.let { (done, all) -> "Giving $done of $all..." } ?: if (lines.isEmpty()) "Add items to give" else "Give $itemsText to $who", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (savingKit) InputDialog(
        title = "Save as kit", message = "Save these ${lines.size} items so you can give them again with one tap. A kit with the same name is replaced.",
        label = "Kit name", initial = "", confirmText = "Save", allowEmpty = false,
        onConfirm = { name ->
            val kit = GiveKit(name.take(40), lines.map { KitItem(it.shortname, it.amount) })
            app.settings.update { s -> s.copy(giveKits = (s.giveKits.filter { !it.name.equals(kit.name, true) } + kit).take(30)) }
            notify("Saved kit \"${kit.name}\"")
        },
        onDismiss = { savingKit = false },
    )
    kitToDelete?.let { k ->
        ConfirmDialog("Delete kit", "Delete the kit \"${k.name}\"?", "Delete", destructive = true,
            onConfirm = { app.settings.update { s -> s.copy(giveKits = s.giveKits.filter { it.name != k.name }) }; notify("Kit deleted") },
            onDismiss = { kitToDelete = null })
    }
    if (picking) RecipientDialog(players, everyone, ticked, onDone = { e, t -> everyone = e; ticked = t }, onDismiss = { picking = false })
    if (confirm) {
        val list = lines.take(6).joinToString("\n") { "• ${String.format(Locale.UK, "%,d", it.amount)} x ${infos[it.shortname]?.name ?: it.shortname}" } +
            if (lines.size > 6) "\n• and ${lines.size - 6} more" else ""
        ConfirmDialog(
            "Mass give", "Give to ${if (everyone) "EVERY player online" else who}:\n\n$list",
            "Give", destructive = everyone, onConfirm = ::giveAll, onDismiss = { confirm = false },
        )
    }
}

/** Tick the players to give to, or choose everyone online. */
@Composable
private fun RecipientDialog(
    players: List<app.getbunker.rcon.rcon.PlayerInfo>,
    everyone: Boolean,
    ticked: Set<String>,
    onDone: (everyone: Boolean, ticked: Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var all by remember { mutableStateOf(everyone) }
    var picked by remember { mutableStateOf(ticked) }
    var query by remember { mutableStateOf("") }
    val shown = remember(players, query) {
        players.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.steamId.contains(query) }.sortedBy { it.name.lowercase() }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Give to") },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clickable { all = true; picked = emptySet() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(all, { all = it; if (it) picked = emptySet() })
                    Text("Everyone online (${players.size})", fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = B.c.border)
                if (players.size > 8) OutlinedTextField(query, { query = it }, label = { Text("Search players") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.steamId }) { p ->
                        val on = p.steamId in picked
                        fun toggle() { picked = if (on) picked - p.steamId else picked + p.steamId; all = false }
                        Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, { toggle() })
                            Text(p.name.ifBlank { p.steamId }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(all || picked.isEmpty(), if (all) emptySet() else picked); onDismiss() }) {
                Text(if (all || picked.isEmpty()) "Everyone" else "Done (${picked.size})", color = B.c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = B.c.muted) } },
        containerColor = B.c.panel,
    )
}

// -------------------------------------------------------------------------------------------------------- health

@Composable
fun HealthScreen(session: ServerSession, nav: NavController) {
    val history by session.history.collectAsState()
    var minutes by remember { mutableStateOf(15) }
    val since = remember(history, minutes) { System.currentTimeMillis() - minutes * 60_000L }
    val data = remember(history, minutes) { history.filter { it.timeMillis >= since } }
    val last = data.lastOrNull()

    ToolScreen("Server health", nav) { pad, _ ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5 to "5 min", 15 to "15 min", 60 to "1 hour", 120 to "2 hours").forEach { (m, label) ->
                    FilterChip(minutes == m, { minutes = m }, label = { Text(label) })
                }
            }
            val times = data.map { it.timeMillis }
            ChartCard("Players", last?.players?.toString() ?: "-", times, data.map { it.players.toDouble() }, B.c.chat)
            ChartCard("Server FPS", last?.fps?.toInt()?.toString() ?: "-", times, data.map { it.fps }, last?.let { fpsColor(it.fps, B.c) } ?: B.c.ok)
            ChartCard("Entities", last?.entities?.let { String.format(Locale.US, "%,d", it) } ?: "-", times, data.map { it.entities.toDouble() }, B.c.warn, startAtZero = false, format = { String.format(Locale.US, "%,.0f", it) })
            ChartCard("Memory", last?.memoryMb?.let { Fmt.memory(it) } ?: "-", times, data.map { it.memoryMb.toDouble() }, B.c.accent, startAtZero = false, format = { Fmt.memory(it.toLong()) })
            Text("Readings are taken every few seconds while connected, and kept for two hours.", style = MaterialTheme.typography.bodySmall, color = B.c.muted)
            Spacer(Modifier.size(16.dp))
        }
    }
}
