package app.getbunker.rcon.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import app.getbunker.rcon.R
import kotlinx.coroutines.launch

/** One page of the walkthrough. A page without an icon shows the Bunker wordmark instead. */
private data class IntroPage(val icon: ImageVector?, val title: String, val text: String)

private val pages = listOf(
    IntroPage(
        null, "Your Rust server in your pocket",
        "Bunker connects straight to your own server over WebRCON. No account, no ads and no analytics. Your passwords stay on this phone.",
    ),
    IntroPage(
        Icons.Filled.Terminal, "Live console",
        "Watch the server console as it happens, search and filter it, hide noisy plugins, and send any command. Your command history is kept.",
    ),
    IntroPage(
        Icons.Filled.Groups, "Players at a tap",
        "See who is online with their ping, health and time played. Tap a player for their Steam profile and bans, then kick, ban, mute, teleport or give items.",
    ),
    IntroPage(
        Icons.Filled.Forum, "Chat like you are in game",
        "Read the in-game chat and talk back as yourself. Add watch-words and Bunker tells you when someone says them.",
    ),
    IntroPage(
        Icons.Filled.NotificationsActive, "Alerts, even with the screen off",
        "Bunker can tell you when the server restarts, FPS drops, a player sends an F7 report, or someone on your watch list joins. It can post alerts to Discord too.",
    ),
)

/**
 * The walkthrough shown the first time Bunker opens, and again from Settings ([again] = true). It ends with a choice:
 * try the demo server or add a real one. Seeing it once (finishing or skipping) is remembered in settings.
 */
@Composable
fun IntroScreen(nav: NavController, again: Boolean) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val count = pages.size + 1 // the last page is the "ready?" page with the two buttons
    val pager = rememberPagerState(pageCount = { count })
    val last = pager.currentPage == count - 1

    fun finish(then: () -> Unit = {}) {
        app.settings.update { it.copy(firstRunDone = true) }
        if (again) { nav.popBackStack(); return }
        nav.navigate(Routes.SERVERS) { popUpTo(Routes.INTRO) { inclusive = true } }
        then()
    }

    Surface(Modifier.fillMaxSize(), color = B.c.bg, contentColor = B.c.text) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            if (!last) TextButton(onClick = { finish() }) { Text(if (again) "Close" else "Skip", color = B.c.muted) }
            else Spacer(Modifier.size(48.dp))
        }

        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
            if (i < pages.size) PageContent(pages[i]) else ReadyPage(
                again = again,
                onDemo = { finish { startDemo(app, nav) } },
                onAdd = { finish { nav.navigate(Routes.edit()) } },
                onDone = { finish() },
            )
        }

        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(count) { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 10.dp else 8.dp).clip(CircleShape).background(if (i == pager.currentPage) B.c.accent else B.c.dim))
                }
            }
            if (!last) Button(
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                colors = ButtonDefaults.buttonColors(containerColor = B.c.accent),
            ) { Text("Next") }
        }
    }
    }
}

/**
 * The hexagon logo with a see-through background, taken from the launcher icon's foreground layer. That layer has the
 * adaptive-icon safe margin built in (the hexagon fills about the middle 60%), so it is drawn larger than it looks.
 */
@Composable
private fun BunkerMark(size: Dp) {
    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = "Bunker", modifier = Modifier.size(size))
}

@Composable
private fun PageContent(page: IntroPage) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (page.icon == null) {
            BunkerMark(180.dp)
            Text("BUNKER", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
            Text("RUST SERVER ADMIN", color = B.c.accent, style = MaterialTheme.typography.labelLarge, letterSpacing = 4.sp)
        } else {
            Box(Modifier.size(112.dp).clip(CircleShape).background(B.c.panel), contentAlignment = Alignment.Center) {
                Icon(page.icon, contentDescription = null, tint = B.c.accent, modifier = Modifier.size(56.dp))
            }
        }
        Spacer(Modifier.size(28.dp))
        Text(page.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.size(12.dp))
        Text(page.text, color = B.c.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ReadyPage(again: Boolean, onDemo: () -> Unit, onAdd: () -> Unit, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        BunkerMark(150.dp)
        Text("Ready when you are", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.size(12.dp))
        Text("Turn on WebRCON with these startup parameters, then add your server:", color = B.c.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.size(10.dp))
        Panel(Modifier.fillMaxWidth()) {
            Text(
                "+rcon.web 1 +rcon.port 28016 +rcon.password \"choose-a-strong-password\"",
                modifier = Modifier.padding(14.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.size(12.dp))
        Text("Or try the demo first: a pretend server with made-up players and chat. Nothing is sent over the network.", color = B.c.muted, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.size(20.dp))
        if (again) {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = B.c.accent)) { Text("Done") }
        } else {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = B.c.accent)) { Text("Add my server") }
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = onDemo, modifier = Modifier.fillMaxWidth()) { Text("Try the demo (no server needed)") }
        }
    }
}
