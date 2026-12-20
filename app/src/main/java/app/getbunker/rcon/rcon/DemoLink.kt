package app.getbunker.rcon.rcon

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.random.Random

/**
 * A pretend Rust server that lives inside the app, for trying Bunker without owning a server. It never touches the network:
 * the players, chat, plugins and bans are all made up (the Steam IDs are in a range no real account uses). It answers the same
 * commands the app sends to a real server and keeps the console and chat moving, so every screen has something to show.
 */
class DemoLink : RconLink {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val world = DemoWorld { m -> onMessage?.invoke(m) }
    private var ticker: Job? = null

    @Volatile override var onMessage: ((RconMessage) -> Unit)? = null
    @Volatile override var onClosed: ((String) -> Unit)? = null
    @Volatile private var connected = false

    override val isConnected: Boolean get() = connected

    override suspend fun connect(host: String, port: Int, password: String, tls: Boolean, timeoutMs: Long) {
        delay(350) // long enough to see "Connecting..."
        connected = true
        world.say("Welcome to the Bunker demo server. Everything here is made up.")
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                delay(DemoWorld.TICK_MS)
                world.tick()
            }
        }
    }

    override fun send(command: String) {
        if (!connected) throw RconException("Not connected")
        scope.launch {
            val reply = world.run(command)
            if (reply.isNotEmpty()) onMessage?.invoke(RconMessage(0, reply, "Generic"))
        }
    }

    override suspend fun query(command: String, timeoutMs: Long): String {
        if (!connected) throw RconException("Not connected")
        return world.run(command)
    }

    override fun disconnect() {
        connected = false
        ticker?.cancel()
        ticker = null
        scope.coroutineContext[Job]?.cancelChildren()
    }

    private fun Job.cancelChildren() = children.forEach { it.cancel() }
}

/**
 * The state of the pretend server and its rules. Plain logic with no Android or coroutines in it, so it can be tested.
 * [emit] is where console lines and chat go; [run] answers commands; [tick] is called every [TICK_MS] to make things happen.
 */
class DemoWorld(
    private val random: Random = Random.Default,
    private val clock: () -> Long = System::currentTimeMillis,
    private val emit: (RconMessage) -> Unit,
) {
    class Player(val steamId: String, var name: String, var ping: Int, val address: String, val joinedAt: Long, var health: Double, val colour: String)
    class Ban(val steamId: String, val name: String, val reason: String, val expiry: Long)

    private val startedAt = clock()
    private val uptimeBase = 2 * 86_400L + 5_000
    private var hour = 14
    private var nextSteam = 76561202250000200L

    val players = ArrayList<Player>()
    val bans = arrayListOf(
        Ban("76561202250000901", "Griefer9000", "Griefing", -1),
        Ban("76561202250000902", "SpeedyG", "Speed hack", clock() / 1000 + 3 * 86_400),
    )
    private val gone = ArrayList<Player>()

    init {
        val start = listOf(
            "Ironclad" to 7_300, "RustLord" to 5_100, "Scrapper" to 3_800, "Nomad" to 2_900, "LootGoblin" to 2_200, "BaseBuilder" to 1_700,
            "Hatchet Harry" to 1_200, "Sulfur Sam" to 900, "OilRigOllie" to 640, "Medic" to 420, "Pixel" to 260, "Wolfie" to 90,
        )
        for ((name, secondsAgo) in start) newPlayer(name, clock() - secondsAgo * 1000L)
    }

    private fun newPlayer(name: String, joinedAt: Long = clock()): Player {
        val p = Player(
            steamId = (nextSteam++).toString(), name = name, ping = 20 + random.nextInt(110),
            address = "203.0.113.${1 + random.nextInt(250)}:${40_000 + random.nextInt(20_000)}", // documentation addresses: never a real person
            joinedAt = joinedAt, health = 40.0 + random.nextInt(60), colour = COLOURS[random.nextInt(COLOURS.size)],
        )
        players += p
        return p
    }

    // ------------------------------------------------------------------ replies

    private fun serverInfo(): String = buildJsonObject {
        put("Hostname", HOSTNAME)
        put("MaxPlayers", MAX_PLAYERS)
        put("Players", players.size)
        put("Queued", 0)
        put("Joining", if (random.nextInt(4) == 0) 1 else 0)
        put("EntityCount", 181_000 + random.nextInt(2_000))
        put("GameTime", "${hour.toString().padStart(2, '0')}:00:00")
        put("Uptime", (clock() - startedAt) / 1000 + uptimeBase)
        put("Map", "Procedural Map")
        put("Framerate", Math.round((32 + random.nextDouble() * 26) * 10) / 10.0)
        put("Memory", 6_200 + random.nextInt(300))
        put("NetworkIn", 100)
        put("NetworkOut", 200)
    }.toString()

    private fun playerList(): String = players.joinToString(",", "[", "]") { p ->
        buildJsonObject {
            put("SteamID", p.steamId)
            put("OwnerSteamID", "0")
            put("DisplayName", p.name)
            put("Ping", p.ping)
            put("Address", p.address)
            put("ConnectedSeconds", (clock() - p.joinedAt) / 1000)
            put("Health", p.health)
        }.toString()
    }

    private fun find(id: String?): Player? = players.firstOrNull { it.steamId == id }

    /** Answers one console command the way the real server would (the app shows whatever comes back). */
    fun run(line: String): String {
        val tokens = tokenise(line)
        val cmd = tokens.firstOrNull()?.lowercase() ?: return ""
        val a = tokens.drop(1)
        return when (cmd) {
            "serverinfo" -> serverInfo()
            "playerlist" -> playerList()
            "status" -> "hostname: $HOSTNAME\nversion : 2500 secure\nmap     : Procedural Map\nplayers : ${players.size} ($MAX_PLAYERS max)"
            "say" -> { chat("SERVER", "0", a.joinToString(" "), "#eeeeee"); "" }
            "bunker.say" -> { chat(a.getOrElse(1) { "Admin" }, a.getOrElse(0) { "0" }, a.getOrElse(3) { "" }, a.getOrElse(2) { "#aaff55" }); "sent" }
            "kick" -> {
                val p = find(a.getOrNull(0))
                if (p == null) "Player not found: ${a.getOrNull(0).orEmpty()}"
                else { remove(p, "kicked: ${a.getOrNull(1).orEmpty()}"); "Kicked: ${p.name}" }
            }
            "banid" -> {
                val id = a.getOrNull(0).orEmpty()
                val secs = BanLength.seconds(a.getOrNull(3))
                bans += Ban(id, a.getOrElse(1) { "" }, a.getOrElse(2) { "" }, if (secs == null) -1 else System.currentTimeMillis() / 1000 + secs)
                find(id)?.let { remove(it, "banned") }
                "Banned: $id"
            }
            "unban" -> if (bans.removeAll { it.steamId == a.getOrNull(0) }) "Unbanned User: ${a[0]}" else "User ${a.getOrNull(0).orEmpty()} isn't banned"
            "banlistex" -> bans.withIndex().joinToString("\n") { (i, b) -> "${i + 1} ${b.steamId} \"${b.name}\" \"${b.reason}\" ${b.expiry}" }
            "combatlog", "server.combatlog" -> combatLog(a.getOrNull(0))
            "mute" -> "Muted ${a.getOrNull(0).orEmpty()}"
            "unmute" -> "Unmuted ${a.getOrNull(0).orEmpty()}"
            "teleport" -> "Teleported ${a.getOrNull(0).orEmpty()} to ${a.getOrNull(1).orEmpty()}"
            "inventory.giveto" -> "Gave ${a.getOrNull(0).orEmpty()} ${a.getOrNull(2).orEmpty()} x ${a.getOrNull(1).orEmpty()}"
            "inventory.giveall" -> "Gave everyone ${a.getOrNull(1).orEmpty()} x ${a.getOrNull(0).orEmpty()}"
            "server.save" -> { log("Saving complete"); "Saved" }
            "server.writecfg" -> "Config Saved"
            "env.time" -> { a.getOrNull(0)?.toDoubleOrNull()?.let { hour = it.toInt().coerceIn(0, 23) }; "env.time: \"${a.getOrNull(0).orEmpty()}\"" }
            "restart" -> "Demo server: a restart is pretended, nothing happens."
            "moderatorid", "ownerid" -> "Added $cmd: ${a.getOrNull(0).orEmpty()}"
            "removemoderator", "removeowner" -> "Removed: ${a.getOrNull(0).orEmpty()}"
            "c.plugins" -> PLUGINS
            "oxide.plugins" -> "Unknown command: oxide.plugins"
            "c.reload" -> { log("[Carbon] Reloading plugin ${a.getOrNull(0).orEmpty()}"); "Reloaded plugin '${a.getOrNull(0).orEmpty()}'" }
            "c.load" -> "Loaded plugin '${a.getOrNull(0).orEmpty()}'"
            "c.unload" -> "Unloaded plugin '${a.getOrNull(0).orEmpty()}'"
            "echo" -> a.joinToString(" ")
            else -> "Unknown command: ${tokens[0]}"
        }
    }

    private fun remove(p: Player, why: String) {
        players.remove(p)
        gone += p
        log("${p.steamId}/${p.name} $why")
    }

    // ------------------------------------------------------------------ life

    fun say(text: String) = chat("SERVER", "0", text, "#eeeeee")

    private fun log(text: String, type: String = "Generic") = emit(RconMessage(-1, text, type))

    private fun chat(name: String, id: String, text: String, colour: String, channel: Int = 0) {
        val json = buildJsonObject {
            put("Channel", channel)
            put("Message", text)
            put("UserId", id)
            put("Username", name)
            put("Color", colour)
            put("Time", clock() / 1000)
        }.toString()
        emit(RconMessage(-1, json, "Chat"))
    }

    private var ticks = 0

    /** A pretend combat log in Rust's text-table layout (see CombatLogParser). */
    private fun combatLog(id: String?): String {
        val me = find(id) ?: return "invalid player"
        val others = players.filter { it !== me }
        if (others.isEmpty()) return "Combat log empty."
        val weapons = listOf("rifle.ak" to "riflebullet", "pistol.semiauto" to "pistolbullet", "bow.hunting" to "arrow.wooden", "shotgun.pump" to "buckshot")
        val areas = listOf("head", "chest", "stomach", "arm", "leg")
        val head = listOf("time", "attacker", "id", "target", "id", "weapon", "ammo", "area", "distance", "old_hp", "new_hp", "info")
        var t = 300 + random.nextInt(200)
        val rows = (0 until 8).map {
            val o = others[random.nextInt(others.size)]; val out = random.nextInt(10) < 6
            val (w, ammo) = weapons[random.nextInt(weapons.size)]
            val hp = 20 + random.nextInt(80); val left = (hp - 5 - random.nextInt(40)).coerceAtLeast(0)
            t -= 10 + random.nextInt(40)
            listOf("${t}.00s", if (out) me.name else o.name, if (out) me.steamId else o.steamId, if (out) o.name else me.name, if (out) o.steamId else me.steamId,
                w, ammo, areas[random.nextInt(areas.size)], String.format(java.util.Locale.US, "%.1fm", 3 + random.nextDouble() * 180), "$hp.0", "$left.0", if (left == 0) "killed" else "")
        }
        val all = listOf(head) + rows
        val widths = head.indices.map { c -> all.maxOf { it[c].length } }
        return all.joinToString("\n") { r -> r.mapIndexed { c, v -> v.padEnd(widths[c]) }.joinToString("  ").trimEnd() }
    }

    /** An F7 report, the way Rust sends it (see RconParsers.parseReport). */
    private fun report(from: Player, about: Player) {
        val (type, subject, message) = REPORTS[random.nextInt(REPORTS.size)]
        val json = buildJsonObject {
            put("PlayerId", from.steamId); put("PlayerName", from.name)
            put("TargetId", about.steamId); put("TargetName", about.name)
            put("Subject", subject); put("Message", message); put("Type", type)
        }.toString()
        emit(RconMessage(-1, json, "Report"))
    }

    /** Called every [TICK_MS]: console noise, the odd chat line, players drifting in and out, pings and health moving. */
    fun tick() {
        ticks++
        val (type, text) = NOISE[random.nextInt(NOISE.size)]
        log(text, type)
        if (ticks % 3 == 0 && players.isNotEmpty()) {
            val p = players[random.nextInt(players.size)]
            val said = LINES[random.nextInt(LINES.size)]
            if (random.nextInt(6) == 0) chat(p.name, p.steamId, said, p.colour, channel = 1) else chat(p.name, p.steamId, said, p.colour)
        }
        if (ticks % 8 == 0) {
            if (players.size < 6 || (players.size < MAX_PLAYERS && random.nextBoolean())) {
                val p = gone.removeFirstOrNull()?.also { players += it } ?: newPlayer(EXTRA_NAMES[random.nextInt(EXTRA_NAMES.size)] + random.nextInt(10, 100))
                log("${p.address}/${p.steamId}/${p.name} joined [windows/${p.steamId}]")
            } else if (players.size > 6) {
                val p = players.removeAt(random.nextInt(players.size))
                gone += p
                log("${p.address}/${p.steamId}/${p.name} disconnecting: disconnect")
            }
        }
        if (ticks % 48 == 20 && players.size >= 2) {
            val from = players[random.nextInt(players.size)]
            val about = players.filter { it !== from }.random(random)
            report(from, about)
        }
        for (p in players) {
            p.ping = (p.ping + random.nextInt(-10, 11)).coerceIn(8, 320)
            p.health = (p.health + random.nextInt(-7, 8)).coerceIn(5.0, 100.0)
        }
    }

    companion object {
        const val TICK_MS = 2_500L
        private val REPORTS = listOf(
            Triple("cheat", "aimbot", "Hit me 6 times through a wall at oil rig"),
            Triple("abuse", "toxic in chat", "Keeps insulting everyone in global"),
            Triple("spam", "advertising", "Posting a discord link every minute"),
        )
        const val HOSTNAME = "Bunker Demo Server [PVE x2]"
        const val MAX_PLAYERS = 100

        private val COLOURS = listOf("#55aaff", "#ffaa55", "#aaff55", "#ff55aa", "#aa55ff", "#55ffaa", "#dddddd")
        private val EXTRA_NAMES = listOf("Raider", "Drifter", "Cobalt", "Ember", "Rook", "Vex", "Thorn", "Quill")
        private val NOISE = listOf(
            "Generic" to "[Player Stats] Saving stats for 214 players",
            "Generic" to "[Kit Shop] Refreshing shop prices",
            "Generic" to "Saving 183204 ents took 0.42 seconds",
            "Generic" to "[Loot Booster] Daily bonus claimed by a player",
            "Warning" to "[Raid Alerts] Could not place a marker, retrying",
            "Warning" to "Calling ent.ServerInit took 13ms",
            "Error" to "[Quick Kits] Failed to run hook OnPlayerRespawned: NullReferenceException: Object reference not set",
            "Generic" to "Network: client count changed",
        )
        private val LINES = listOf(
            "anyone want to trade?", "who is raiding me", "GG", "free guns at outpost", "how do I craft a tea?", "lol", "server is lagging a bit",
            "any admins on?", "nice base", "need scrap, paying in wood", "anyone near launch site?", "team up for oil rig?",
            "base at G12, come say hi", "ok that was close", "thanks for the help earlier", "heli incoming!", "who has a spare furnace?",
        )

        /** Splits a command line the way the Rust console does: words, or "quoted phrases". */
        fun tokenise(line: String): List<String> =
            Regex("\"([^\"]*)\"|(\\S+)").findAll(line).map { it.groups[1]?.value ?: it.groups[2]!!.value }.toList()

        /** A made-up Carbon plugin list (names and authors invented), in the layout `c.plugins` prints. */
        val PLUGINS = """#  package                                                                          author                                           version  hook time  hook fires  hook memory  hook lag  hook exceptions  compile time     uptime
1  Carbon Community (1)
   Core                                                                             Carbon Community                                 v1.0.0              646         69.2mb                                                   11h50m31s
2  Scripts (105)
   Quick Kits                                                                       Ravenwood                                        v1.0.1   23ms       12,301      40.0kb                                  737ms [424ms]    11h50m30s
   Safe Zones                                                                       Pinecrest                                        v1.5.13  267ms      223,472     264.0kb                                 537ms [123ms]    11h50m30s
   Loot Booster                                                                     Halden                                           v3.3.12  146ms      468,708     192.0kb                                 141ms [21ms]     11h50m30s
   Raid Alerts                                                                      Marlowe                                          v5.2.15  36ms       513         1.3mb                                   124ms [22ms]     11h50m29s
   FoundryUpdateChecker                                                             Acme                                             v2.0.2              2           40.0kb                                  24ms [8ms]       11h50m28s
   Kit Shop                                                                         Quillfeather                                     v2.1.4              1                                                   80ms [5ms]       11h50m28s
   Player Stats                                                                     Tamsin                                           v2.0.2   73790ms    81,155,193  3.3mb                                   24ms [5ms]       11h50m23s
   Auto Announce                                                                    Ravenwood                                        v2.4.6   34804ms    86,873,708  428.0mb                                 423ms [581ms]    11h50m19s
   Door Locks                                                                       Halden/Pinecrest                                 v0.4.1   2ms        2           80.0kb                                  82ms [20ms]      1m45s
3  Zip Scripts
4  Foundry - Acme (Oxide Extension) (2)
   Foundry Commands                                                                 Acme                                             v1.0.65             4                                                                    11h50m31s
   Foundry Plugin Interface                                                         Acme                                             v1.0.65             393                                                                  11h50m31s
*  unloaded plugins (1)
   SnowFall.cs
*  failed plugins (1)  line     stacktrace
   NightWatch.cs       16:17    The type or namespace name 'NightLib' does not exist in the namespace 'Oxide.Ext' (are you missing an assembly reference?)
   NightWatch.cs       8036:43  The type or namespace name 'UIDocument' could not be found (are you missing a using directive or an assembly reference?)
   NightWatch.cs       3595:42  The name 'CUIControls' does not exist in the current context"""
    }
}
