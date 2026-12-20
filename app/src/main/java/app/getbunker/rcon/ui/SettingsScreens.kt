@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.getbunker.rcon.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavController
import app.getbunker.rcon.R
import app.getbunker.rcon.core.ConnectionService
import app.getbunker.rcon.core.DiscordWebhook
import app.getbunker.rcon.data.Backup
import app.getbunker.rcon.data.BackupFile
import app.getbunker.rcon.data.BunkerJson
import app.getbunker.rcon.data.PlayerRecord
import app.getbunker.rcon.data.ThemeMode
import app.getbunker.rcon.rcon.Cmd
import app.getbunker.rcon.steam.SteamLookup
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

@Composable
private fun SettingSwitch(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = B.c.muted)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = B.c.accent, checkedThumbColor = Color.White))
    }
}

@Composable
fun SettingsScreen(nav: NavController) {
    val app = LocalApp.current
    val context = LocalContext.current
    val s by app.settings.state.collectAsState()
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun say(m: String) { scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m) } }

    // Back up and restore. The file is chosen with Android's own file picker, so it can go to the phone, Drive and so on.
    var pendingRestore by remember { mutableStateOf<BackupFile?>(null) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    app.sessions.session.value?.tracker?.save()
                    val text = Backup.write(app.settings.current, readPlayerDatabases(context))
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
                } catch (_: Exception) { false }
            }
            say(if (ok) "Backup saved. Passwords are not in it." else "Could not save the backup")
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val b = withContext(Dispatchers.IO) {
                try { context.contentResolver.openInputStream(uri)?.use { Backup.read(it.readBytes().decodeToString()) } } catch (_: Exception) { null }
            }
            if (b == null) say("That file is not a Bunker backup") else pendingRestore = b
        }
    }

    Scaffold(containerColor = B.c.bg, topBar = { BunkerTopBar("Settings", onBack = { nav.popBackStack() }) }, snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {

            SectionHeader("Appearance")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.SYSTEM to "Follow phone").forEach { (m, label) ->
                    FilterChip(s.theme == m, { app.settings.update { it.copy(theme = m) } }, label = { Text(label) })
                }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Console text size: ${s.consoleFontSize} sp")
                Slider(
                    value = s.consoleFontSize.toFloat(), onValueChange = { v -> app.settings.update { it.copy(consoleFontSize = v.toInt()) } },
                    valueRange = 9f..22f, steps = 12, colors = SliderDefaults.colors(thumbColor = B.c.accent, activeTrackColor = B.c.accent),
                )
            }
            SettingSwitch("Keep the screen on", "While Bunker is open", s.keepScreenOn) { v -> app.settings.update { it.copy(keepScreenOn = v) } }

            SectionHeader("Connection")
            SettingSwitch("Connect on launch", "Open your last server when Bunker starts", s.autoConnect) { v -> app.settings.update { it.copy(autoConnect = v) } }
            SettingSwitch("Reconnect automatically", "Try again if the connection drops (a restart, a wobble, a tunnel)", s.autoReconnect) { v -> app.settings.update { it.copy(autoReconnect = v) } }
            SettingSwitch("Stay connected in the background", "Shows a quiet notification so Android keeps the connection alive while the screen is off", s.keepConnected) { v ->
                app.settings.update { it.copy(keepConnected = v) }
                if (!v) ConnectionService.stop(app.context)
                else if (app.sessions.session.value != null) ConnectionService.start(app.context)
            }

            SectionHeader("Notifications")
            SettingSwitch("Connection lost", "Tell me when the server connection drops while Bunker is in the background", s.notifyConnectionLost) { v -> app.settings.update { it.copy(notifyConnectionLost = v) } }
            SettingSwitch("Chat watch-words", "Tell me when a chat message contains one of the words below", s.notifyWatchWords) { v -> app.settings.update { it.copy(notifyWatchWords = v) } }
            OutlinedTextField(
                s.watchWords, { v -> app.settings.update { it.copy(watchWords = v) } }, label = { Text("Watch-words, separated by commas") }, placeholder = { Text("hack, cheat, admin") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            SettingSwitch("Player joins", "A notification each time someone joins (can be noisy)", s.notifyJoins) { v -> app.settings.update { it.copy(notifyJoins = v) } }
            OutlinedButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text("Android notification settings") }

            SectionHeader("Server alerts")
            Text(
                "Be told when something happens to the server itself. Each one shows as a notification while Bunker is in the background, and as a message while it is open.",
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = B.c.muted,
            )
            SettingSwitch("Server restarted", "When the server's uptime starts over, including a restart you missed while reconnecting", s.alertRestart) { v -> app.settings.update { it.copy(alertRestart = v) } }
            SettingSwitch("Low server FPS", "When FPS stays under the limit below for two minutes", s.alertLowFps) { v -> app.settings.update { it.copy(alertLowFps = v) } }
            if (s.alertLowFps) Column(Modifier.padding(horizontal = 16.dp)) {
                Text("Alert when FPS is under ${s.alertFpsBelow}")
                Slider(
                    value = s.alertFpsBelow.toFloat(), onValueChange = { v -> app.settings.update { it.copy(alertFpsBelow = ((v / 5f).roundToInt() * 5).coerceIn(5, 40)) } },
                    valueRange = 5f..40f, steps = 6, colors = SliderDefaults.colors(thumbColor = B.c.accent, activeTrackColor = B.c.accent),
                )
            }
            SettingSwitch("Sudden drop in players", "When many players leave within a few minutes (a crash or heavy lag). A restart is reported on its own.", s.alertPlayerDrop) { v -> app.settings.update { it.copy(alertPlayerDrop = v) } }
            SettingSwitch("Watch list", "When someone on your watch list joins a server, with your note about them", s.alertWatchList) { v -> app.settings.update { it.copy(alertWatchList = v) } }
            SettingSwitch("Player reports (F7)", "When a player presses F7 and reports someone, with who and why", s.alertReports) { v -> app.settings.update { it.copy(alertReports = v) } }
            OutlinedButton(onClick = { nav.navigate(Routes.WATCHLIST) }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Manage the watch list (${s.watchList.size})") }

            SectionHeader("Discord")
            var hookText by remember { mutableStateOf(app.settings.discordWebhook()) }
            var testing by remember { mutableStateOf(false) }
            val hookOk = DiscordWebhook.isValid(hookText)
            SettingSwitch("Send alerts to Discord", "Post the server alerts above to a Discord channel, so your whole admin team sees them", s.discordEnabled && hookOk) { v ->
                if (v && !hookOk) say("Paste a Discord webhook address first") else app.settings.update { it.copy(discordEnabled = v) }
            }
            OutlinedTextField(
                hookText, { v -> hookText = v.trim().take(300); app.settings.setDiscordWebhook(hookText); if (!DiscordWebhook.isValid(hookText)) app.settings.update { it.copy(discordEnabled = false) } },
                label = { Text("Webhook address") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                isError = hookText.isNotEmpty() && !hookOk,
                supportingText = { Text(if (hookText.isNotEmpty() && !hookOk) "This should start with https://discord.com/api/webhooks/" else "In Discord: channel settings, Integrations, Webhooks, New Webhook, Copy Webhook URL. Stored encrypted on this phone and sent only to Discord.") },
            )
            Row(Modifier.padding(horizontal = 8.dp)) {
                TextButton(enabled = hookOk && !testing, onClick = {
                    testing = true
                    scope.launch { val err = app.discord.test(hookText); testing = false; say(err ?: "Test message sent. Check the channel.") }
                }) { Text(if (testing) "Sending..." else "Send a test message", color = B.c.accent) }
            }
            SettingSwitch("Include chat watch-words", "Also post chat messages that contain your watch-words", s.discordChatWatch) { v -> app.settings.update { it.copy(discordChatWatch = v) } }

            SectionHeader("Chat as yourself")
            Text(
                "Set a name and Bunker sends your chat messages with that name, colour and Steam picture instead of SERVER. This needs the small Bunker Chat plugin on your Carbon or Oxide server; without it Bunker uses the plain say command with your name in the text.",
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = B.c.muted,
            )
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(s.chatName, { v -> app.settings.update { it.copy(chatName = v.take(40)) } }, label = { Text("Chat name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    s.chatSteamId, { v -> app.settings.update { it.copy(chatSteamId = v.filter(Char::isDigit).take(17)) } }, label = { Text("Your Steam ID (for your avatar)") }, singleLine = true,
                    isError = s.chatSteamId.isNotEmpty() && !Cmd.isSteamId(s.chatSteamId), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(s.chatColor, { v -> app.settings.update { it.copy(chatColor = v.take(9)) } }, label = { Text("Name colour") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(12.dp))
                    Spacer(Modifier.size(36.dp).clip(CircleShape).background(parseHex(s.chatColor) ?: B.c.dim))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(s.chatTagColor, { v -> app.settings.update { it.copy(chatTagColor = v.take(9)) } }, label = { Text("Plugin tag colour, e.g. [ADMIN]") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(12.dp))
                    Spacer(Modifier.size(36.dp).clip(CircleShape).background(parseHex(s.chatTagColor) ?: B.c.dim))
                }
            }
            SettingSwitch("Use the Bunker Chat plugin", "Falls back to say automatically if it is not installed", s.chatUsePlugin) { v -> app.settings.update { it.copy(chatUsePlugin = v) } }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    copyToClipboard(context, "BunkerChat.cs", pluginSource(context)); say("Plugin code copied. Save it as BunkerChat.cs in your server's plugins folder.")
                }) { Text("Copy plugin code") }
                OutlinedButton(onClick = { shareTextFile(context, "BunkerChat.cs", pluginSource(context)) }) { Text("Share file") }
            }

            SectionHeader("Items")
            SettingSwitch("Keep the item list up to date", "Downloads Rust's item list and pictures from GitHub (bobosneefdev/rust-items-json), at most once a day", s.useOnlineItemList) { v -> app.settings.update { it.copy(useOnlineItemList = v) } }

            SectionHeader("Steam lookups")
            SettingSwitch("Look players up on Steam", "When you open a player's card. Only their Steam ID is sent, to steamcommunity.com.", s.steamLookups) { v -> app.settings.update { it.copy(steamLookups = v) } }
            var keyText by remember { mutableStateOf(app.settings.steamApiKey()) }
            OutlinedTextField(
                keyText, { v ->
                    keyText = v.trim().take(32)
                    app.settings.setSteamApiKey(keyText)
                    SteamLookup.clearCache()
                },
                label = { Text("Steam Web API key (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                visualTransformation = PasswordVisualTransformation(),
                isError = keyText.isNotEmpty() && !SteamLookup.looksLikeKey(keyText),
                supportingText = { Text(if (keyText.isNotEmpty() && !SteamLookup.looksLikeKey(keyText)) "A Steam key is 32 letters and numbers." else "Adds hours in Rust, account age and the full ban record to the card. Stored encrypted on this phone and sent only to Steam.") },
            )
            TextButton(onClick = { openUrl(context, "https://steamcommunity.com/dev/apikey") }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Get a free Steam key", color = B.c.accent) }

            SectionHeader("Security")
            SettingSwitch("Lock Bunker", "Ask for your fingerprint, face or screen lock when opening the app", s.appLock) { v ->
                val activity = context as? FragmentActivity
                if (v && activity != null && !canLockApp(activity)) say("Set up a screen lock or fingerprint in Android settings first.")
                else app.settings.update { it.copy(appLock = v) }
            }
            SettingSwitch("Hide from recent apps and screenshots", "Blocks screenshots and blanks Bunker in the app switcher", s.secureScreen) { v -> app.settings.update { it.copy(secureScreen = v) } }
            Text(
                "RCON passwords are encrypted with a key held in the Android Keystore and never leave your phone, except to your own server.",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = B.c.muted,
            )

            SectionHeader("Back up and restore")
            Entry(Icons.Filled.Save, "Back up to a file", "Servers, shortcuts, schedules, kits, watch list, alerts and player notes. Passwords are left out") {
                saveBackup.launch("bunker-backup-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.UK).format(java.util.Date()) + ".json")
            }
            Entry(Icons.Filled.Restore, "Restore from a file", "Replaces this phone's Bunker setup with a backup. You type each server password once") {
                openBackup.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
            }

            SectionHeader("Help and feedback")
            Entry(Icons.Filled.School, "Show the walkthrough again", "A quick tour of the console, players, chat and alerts") { nav.navigate(Routes.intro(again = true)) }
            Entry(Icons.Filled.Star, "Rate Bunker", "Leave a rating or review on Google Play") { openPlayListing(context) }
            Entry(Icons.Filled.Email, "Send feedback", "Report a bug or suggest an idea by email to $SUPPORT_EMAIL") {
                if (!sendFeedback(context)) {
                    copyToClipboard(context, "Email", SUPPORT_EMAIL)
                    say("No email app found. The address is copied: $SUPPORT_EMAIL")
                }
            }
            Spacer(Modifier.size(24.dp))
        }
    }

    pendingRestore?.let { b ->
        val date = java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.UK).format(java.util.Date(b.createdMillis))
        ConfirmDialog(
            "Restore backup",
            "From $date:\n${Backup.describe(b)}.\n\nThis replaces the setup on this phone and disconnects from the server. Servers you add back need their password typed once.",
            "Restore", destructive = true,
            onConfirm = {
                scope.launch {
                    app.sessions.close()
                    withContext(Dispatchers.IO) { writePlayerDatabases(context, b.players) }
                    app.settings.update { Backup.restore(it, b.settings) }
                    val need = Backup.needPassword(app.settings.current).size
                    say(if (need == 0) "Backup restored" else "Backup restored. $need server${if (need == 1) " needs its" else "s need their"} password: open ${if (need == 1) "it" else "each one"} from the server list")
                }
            },
            onDismiss = { pendingRestore = null },
        )
    }
}

/** Every saved player database, by server id. */
private fun readPlayerDatabases(context: android.content.Context): Map<String, List<PlayerRecord>> {
    val dir = java.io.File(context.filesDir, "players")
    return dir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
        try { f.nameWithoutExtension to BunkerJson.decodeFromString<List<PlayerRecord>>(f.readText()) } catch (_: Exception) { null }
    }.toMap()
}

private fun writePlayerDatabases(context: android.content.Context, players: Map<String, List<PlayerRecord>>) {
    val dir = java.io.File(context.filesDir, "players").apply { mkdirs() }
    for ((id, list) in players) {
        if (!id.matches(Regex("[A-Za-z0-9-]{1,64}"))) continue   // server ids are UUIDs; never write outside the folder
        try { java.io.File(dir, "$id.json").writeText(BunkerJson.encodeToString(list)) } catch (_: Exception) { }
    }
}

private fun pluginSource(context: android.content.Context): String =
    try { context.assets.open("BunkerChat.cs").bufferedReader().use { it.readText() } } catch (_: Exception) { "" }

@Composable
fun AboutScreen(nav: NavController) {
    val context = LocalContext.current
    val version = remember { try { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() } catch (_: Exception) { "" } }
    Scaffold(containerColor = B.c.bg, topBar = { BunkerTopBar("About Bunker", onBack = { nav.popBackStack() }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.bunker_wordmark), contentDescription = "Bunker, Rust server admin", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)))
            Spacer(Modifier.size(12.dp))
            Text("Version $version", color = B.c.muted)
            Spacer(Modifier.size(16.dp))
            Text(
                "Bunker is the admin console for your Rust server, now in your pocket. It talks to your server over WebRCON and nowhere else: no accounts, no analytics.",
                color = B.c.text,
            )
            Spacer(Modifier.size(16.dp))
            Column(Modifier.fillMaxWidth()) {
                LinkRow("Website", "getbunker.app") { openUrl(context, "https://getbunker.app") }
                LinkRow("Source code", "github.com/Russ773/Bunker") { openUrl(context, "https://github.com/Russ773/Bunker") }
                LinkRow("Privacy", "How Bunker handles your data") { openUrl(context, "https://getbunker.app/privacy.html") }
                LinkRow("Item list and pictures", "bobosneefdev/rust-items-json") { openUrl(context, "https://github.com/bobosneefdev/rust-items-json") }
            }
            Spacer(Modifier.size(16.dp))
            Text(
                "Bunker is an independent community tool. Rust is a trademark of Facepunch Studios; Bunker is not affiliated with or endorsed by Facepunch. Item data and pictures belong to Facepunch Studios.",
                style = MaterialTheme.typography.bodySmall, color = B.c.muted,
            )
        }
    }
}

@Composable
private fun LinkRow(title: String, sub: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)) {
        Text(title, fontWeight = FontWeight.Medium)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = B.c.accent)
    }
    HorizontalDivider(color = B.c.border)
}
