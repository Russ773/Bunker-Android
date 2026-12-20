package app.getbunker.rcon.rcon

import app.getbunker.rcon.data.HideRule
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.util.Locale

data class ServerInfo(
    val hostname: String,
    val players: Int,
    val maxPlayers: Int,
    val queued: Int,
    val joining: Int,
    val entities: Int,
    val fps: Double,
    val uptimeSeconds: Long,
    val memoryMb: Long,
    val map: String,
)

data class PlayerInfo(
    val steamId: String,
    val name: String,
    val ping: Int,
    val address: String,
    val connectedSeconds: Long,
    val health: Double,
)

/** One reading of the server (used for the health charts). */
data class HealthSample(
    val timeMillis: Long,
    val players: Int,
    val fps: Double,
    val entities: Int,
    val memoryMb: Long,
    val uptimeSeconds: Long,
)

enum class LogKind { Info, Normal, Chat, Warning, Error, Command }

/** One console line. For chat, [userId], [userName] and [message] say who said what. */
data class LogEntry(
    val id: Long,
    val timeMillis: Long,
    val text: String,
    val kind: LogKind,
    val userId: String? = null,
    val userName: String? = null,
    val message: String? = null,
    val color: String? = null,
    val channel: Int = 0,
    val tags: String? = null,
) {
    val isTeam: Boolean get() = channel == 1
}

object RconParsers {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun JsonObject.str(name: String): String {
        val v = this[name] as? JsonPrimitive ?: return ""
        return v.contentOrNull ?: ""
    }

    private fun JsonObject.num(name: String): Double = (this[name] as? JsonPrimitive)?.doubleOrNull ?: 0.0

    fun parseInfo(text: String): ServerInfo? = try {
        val r = json.parseToJsonElement(text).jsonObject
        ServerInfo(
            hostname = r.str("Hostname"),
            players = r.num("Players").toInt(),
            maxPlayers = r.num("MaxPlayers").toInt(),
            queued = r.num("Queued").toInt(),
            joining = r.num("Joining").toInt(),
            entities = r.num("EntityCount").toInt(),
            fps = r.num("Framerate"),
            uptimeSeconds = r.num("Uptime").toLong(),
            memoryMb = r.num("Memory").toLong(),
            map = r.str("Map"),
        )
    } catch (_: Exception) {
        null
    }

    fun parsePlayers(text: String): List<PlayerInfo>? = try {
        val arr: JsonArray = json.parseToJsonElement(text) as JsonArray
        arr.map { it.jsonObject }.map { p ->
            PlayerInfo(
                steamId = p.str("SteamID"),
                name = p.str("DisplayName"),
                ping = p.num("Ping").toInt(),
                address = p.str("Address"),
                connectedSeconds = p.num("ConnectedSeconds").toLong(),
                health = p.num("Health"),
            )
        }
    } catch (_: Exception) {
        null
    }

    data class ChatParsed(
        val text: String,
        val userId: String?,
        val name: String?,
        val message: String?,
        val color: String?,
        val channel: Int,
        val tags: String?,
    )

    /**
     * Newer Rust versions send chat as JSON: who said it (name, Steam ID, the name colour the game shows), the message
     * and the channel (0 = global, 1 = team). Turns it into "Name: message" plus those details.
     */
    fun parseChat(raw: String): ChatParsed {
        try {
            val r = json.parseToJsonElement(raw).jsonObject
            if (r.containsKey("Username") && r.containsKey("Message")) {
                val id = r.str("UserId").ifEmpty { null }
                val color = r.str("Color").ifEmpty { null }
                val channel = (r["Channel"] as? JsonPrimitive)?.intOrNull ?: 0
                val who = ChatText.stripMarkup(r.str("Username"))
                val (tags, said) = ChatText.splitTags(who, ChatText.stripMarkup(r.str("Message")))
                return ChatParsed("${if (tags.isNotEmpty()) "$tags " else ""}$who: $said", id, who, said, color, channel, tags.ifEmpty { null })
            }
        } catch (_: Exception) { }
        val plain = raw.trimEnd('\n')
        return ChatParsed(plain, null, null, plain, null, 0, null)
    }

    /**
     * An F7 report. The server sends every player report to RCON as a "Report" message whose text is JSON:
     * PlayerId, PlayerName (who reported), TargetId, TargetName (who was reported), Subject, Message and Type
     * (cheat, abuse, name, spam...). Feedback reports (bugs, ideas) come the same way but without a target, and only
     * when server.printreportstoconsole is on. Returns null if the text is not a report.
     */
    fun parseReport(raw: String, nowMillis: Long = System.currentTimeMillis()): PlayerReport? = try {
        val r = json.parseToJsonElement(raw).jsonObject
        if (!r.containsKey("PlayerId") || !r.containsKey("Subject")) null
        else PlayerReport(
            timeMillis = nowMillis,
            reporterId = r.str("PlayerId"),
            reporterName = ChatText.stripMarkup(r.str("PlayerName")),
            targetId = r.str("TargetId"),
            targetName = ChatText.stripMarkup(r.str("TargetName")),
            subject = ChatText.stripMarkup(r.str("Subject")).take(200),
            message = ChatText.stripMarkup(r.str("Message")).take(2000),
            type = r.str("Type").lowercase(),
        )
    } catch (_: Exception) {
        null
    }
}

/** An F7 report from a player. [targetId] is empty for feedback reports (bugs, ideas), which are about no one. */
@kotlinx.serialization.Serializable
data class PlayerReport(
    val timeMillis: Long,
    val reporterId: String,
    val reporterName: String,
    val targetId: String,
    val targetName: String,
    val subject: String,
    val message: String,
    val type: String,
) {
    val aboutPlayer: Boolean get() = targetId.isNotBlank()

    /** The report type in words: cheat, abuse, name, spam and so on, or "feedback" for reports about no player. */
    val typeLabel: String get() = when {
        type.isBlank() -> if (aboutPlayer) "report" else "feedback"
        type.all(Char::isDigit) -> listOf("general", "bug", "cheat", "abuse", "idea", "other").getOrElse(type.toInt()) { "report" }
        else -> type
    }

    /** One line for the console: "Ash reported Vex (cheat): aimbot at oil rig". */
    val summary: String get() =
        if (aboutPlayer) "${reporterName.ifBlank { reporterId }} reported ${targetName.ifBlank { targetId }} ($typeLabel): $subject"
        else "${reporterName.ifBlank { reporterId }} sent $typeLabel: $subject"
}

/** Tidies chat text that chat plugins have already formatted, so it reads the way it does in the game. */
object ChatText {
    private val markup = Regex("\u001B\\[[0-9;]*[A-Za-z]|</?(?:color|size|b|i)(?:=[^>]*)?>", RegexOption.IGNORE_CASE)

    /** Removes colour and size codes and control characters. */
    fun stripMarkup(text: String): String =
        markup.replace(text, "").filter { !it.isISOControl() || it == '\n' }.trim()

    /**
     * Chat plugins such as Better Chat put their own prefix and the player's name inside the message ("[ADMIN] Russ: Testing"),
     * while the server also sends the name separately. If the message starts with one or more [tags] followed by the player's
     * own name and a colon, the tags are returned separately and the message is what is left.
     */
    fun splitTags(username: String, message: String): Pair<String, String> {
        if (username.isBlank()) return "" to message
        val re = Regex("^(?<tags>(?:\\[[^\\]]*\\]\\s*)+)" + Regex.escape(username.trim()) + ":\\s*(?<rest>.+)$", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val m = re.find(message) ?: return "" to message
        return m.groups["tags"]!!.value.trim() to m.groups["rest"]!!.value.trim()
    }
}

/** Helpers for building RCON commands from user text. */
object Cmd {
    /** Wraps user text in quotes for a console command, removing quotes and control characters so it cannot break out. */
    fun quote(text: String): String {
        var clean = text.filter { !it.isISOControl() }.replace('"', '\'').trim()
        if (clean.length > 200) clean = clean.take(200)
        return "\"$clean\""
    }

    val steamIdRegex = Regex("^\\d{17}$")
    val safeItemRegex = Regex("^[A-Za-z0-9._-]{1,80}$")
    fun isSteamId(text: String?): Boolean = text != null && steamIdRegex.matches(text)
}

/**
 * Ban lengths. Rust takes an optional length at the end of banid, such as 1d or 7d (days); without one the ban is
 * permanent. Only whole days are offered, the unit every server version understands.
 */
object BanLength {
    data class Option(val label: String, val days: Int?)   // days null = permanent

    val options = listOf(
        Option("Permanent", null), Option("1 day", 1), Option("3 days", 3), Option("1 week", 7), Option("2 weeks", 14), Option("30 days", 30),
    )

    /** The banid command for [steamId], with [days] (null = permanent). Name and reason are quoted safely. */
    fun command(steamId: String, name: String, reason: String, days: Int?): String {
        val base = "banid $steamId ${Cmd.quote(name.ifBlank { steamId })} ${Cmd.quote(reason.ifBlank { "Banned by admin" })}"
        return if (days != null && days > 0) "$base ${days}d" else base
    }

    /** What the player is told it means, for the confirm text. */
    fun describe(days: Int?): String = when (days) {
        null -> "This bans the player permanently."
        1 -> "This bans the player for 1 day."
        else -> "This bans the player for $days days."
    }

    /** Reads a length such as 7d (also 12h, 30m, 45s, 2w) as seconds, or null for none or something not understood. */
    fun seconds(code: String?): Long? {
        val m = Regex("^(\\d{1,5})([smhdw])$").matchEntire(code?.trim()?.lowercase() ?: return null) ?: return null
        val n = m.groupValues[1].toLong()
        return n * when (m.groupValues[2]) { "s" -> 1L; "m" -> 60L; "h" -> 3600L; "d" -> 86_400L; else -> 604_800L }
    }
}

/**
 * Reads the reply to `combatlog <steamid>`: a text table with a header row (time, attacker, id, target, id, weapon,
 * ammo, area, distance, old_hp, new_hp, info, ...) and one row per hit, columns padded with spaces. Columns are cut
 * at the header's positions, so names with spaces still read correctly. Returns null if the text is not a table
 * (for example "invalid player"); an empty list for "Combat log empty.".
 */
object CombatLogParser {
    data class Hit(
        val secondsAgo: Double?,
        val attacker: String,
        val attackerId: String,
        val target: String,
        val targetId: String,
        val weapon: String,
        val ammo: String,
        val area: String,
        val distance: String,
        val oldHp: String,
        val newHp: String,
        val info: String,
    ) {
        val headshot: Boolean get() = area.contains("head", ignoreCase = true)
        val metres: Double? get() = distance.removeSuffix("m").toDoubleOrNull()
    }

    fun parse(text: String): List<Hit>? {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.any { it.trim().startsWith("Combat log empty", true) }) return emptyList()
        val headerAt = lines.indexOfFirst { val t = it.trimStart(); t.startsWith("time") && t.contains("attacker") && t.contains("target") }
        if (headerAt < 0) return null
        val header = lines[headerAt]
        // Column starts: each header word's position. The two "id" columns are told apart by order.
        val names = ArrayList<String>(); val starts = ArrayList<Int>()
        Regex("\\S+").findAll(header).forEach { names += it.value.lowercase(); starts += it.range.first }
        fun col(row: String, i: Int): String {
            if (i < 0 || i >= starts.size || starts[i] >= row.length) return ""
            val end = if (i + 1 < starts.size) minOf(starts[i + 1], row.length) else row.length
            return row.substring(starts[i], end).trim()
        }
        fun idx(name: String, nth: Int = 0) = names.withIndex().filter { it.value == name }.getOrNull(nth)?.index ?: -1
        val hits = ArrayList<Hit>()
        for (row in lines.drop(headerAt + 1)) {
            if (row.trim().startsWith("+") || row.trim().all { it == '-' || it == ' ' }) continue
            if (row.contains("events hidden", true) || row.contains("combatlogdelay", true)) continue
            hits += Hit(
                secondsAgo = col(row, idx("time")).removeSuffix("s").toDoubleOrNull(),
                attacker = col(row, idx("attacker")), attackerId = col(row, idx("id", 0)),
                target = col(row, idx("target")), targetId = col(row, idx("id", 1)),
                weapon = col(row, idx("weapon")), ammo = col(row, idx("ammo")), area = col(row, idx("area")),
                distance = col(row, idx("distance")), oldHp = col(row, idx("old_hp")), newHp = col(row, idx("new_hp")),
                info = col(row, idx("info")),
            )
        }
        return hits
    }
}

/**
 * Commands for doing one thing to several players at once (Players tab, select mode). Anything that is not a real
 * Steam ID is left out, and each player appears once.
 */
object GroupAction {
    private fun clean(ids: List<String>) = ids.filter(Cmd::isSteamId).distinct()

    fun kick(ids: List<String>, reason: String): List<String> =
        clean(ids).map { "kick \"$it\" ${Cmd.quote(reason.ifBlank { "Kicked by admin" })}" }

    fun mute(ids: List<String>): List<String> = clean(ids).map { "mute \"$it\"" }

    fun unmute(ids: List<String>): List<String> = clean(ids).map { "unmute \"$it\"" }

    /** Teleports every chosen player to [toId]. The player being teleported to is skipped if they are in the list. */
    fun teleportTo(ids: List<String>, toId: String): List<String> =
        if (!Cmd.isSteamId(toId)) emptyList() else clean(ids).filter { it != toId }.map { "teleport \"$it\" \"$toId\"" }

    fun give(ids: List<String>, shortname: String, amount: Int): List<String> =
        if (!Cmd.safeItemRegex.matches(shortname) || amount !in 1..MassGive.MAX_AMOUNT) emptyList()
        else clean(ids).map { "inventory.giveto \"$it\" \"$shortname\" $amount" }
}

/** Builds the commands for Mass give: a list of items, given to everyone online or to chosen players. */
object MassGive {
    data class Line(val shortname: String, val amount: Int)

    const val MAX_ITEMS = 20
    const val MAX_AMOUNT = 100_000

    /** Adds [line] to [list], or changes the amount if that item is already there. The list never grows past [MAX_ITEMS]. */
    fun add(list: List<Line>, line: Line): List<Line> {
        val i = list.indexOfFirst { it.shortname == line.shortname }
        return when {
            i >= 0 -> list.toMutableList().also { it[i] = line }
            list.size >= MAX_ITEMS -> list
            else -> list + line
        }
    }

    /**
     * One command per item for everyone ([steamIds] null), or one per item per player. Item names that could break the
     * command, amounts outside 1..[MAX_AMOUNT] and anything that is not a Steam ID are left out.
     */
    fun commands(lines: List<Line>, steamIds: List<String>?): List<String> {
        val ok = lines.filter { Cmd.safeItemRegex.matches(it.shortname) && it.amount in 1..MAX_AMOUNT }
        if (steamIds == null) return ok.map { "inventory.giveall \"${it.shortname}\" ${it.amount}" }
        return steamIds.filter(Cmd::isSteamId).distinct().flatMap { id -> ok.map { "inventory.giveto \"$id\" \"${it.shortname}\" ${it.amount}" } }
    }
}

/** Tells whether something typed in the console box looks like a server command, or just a message. */
object CommandGuess {
    private val known = setOf(
        "status", "players", "playerlist", "serverinfo", "kick", "kickall", "ban", "banid", "unban", "banlist", "banlistex", "listid", "listip",
        "mute", "unmute", "say", "find", "findtext", "help", "quit", "restart", "save", "writecfg", "readcfg", "count", "version", "echo", "clear",
        "pause", "bind", "teleport", "teleport2me", "teleportany", "teleportpos", "ownerid", "moderatorid", "removeowner", "removemoderator",
        "kill", "respawn", "spawn", "give", "giveid", "givearm", "giveto", "entid", "ent", "sleepingusers", "perf", "debug", "console",
    )

    /** True if the first word is a known command or has a dot in it (a namespaced command like server.save). */
    fun looksLikeCommand(text: String, confirmed: Collection<String> = emptyList()): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return true
        val first = firstWord(t)
        return '.' in first || first.lowercase() in known || first in confirmed
    }

    fun firstWord(text: String): String = text.trim().split(' ', limit = 2)[0]
}

/** Rules for console lines you never want to see (for example a plugin that logs every few seconds). */
object ConsoleFilter {
    private val timePrefix = Regex("^\\d{2}:\\d{2}:\\d{2}\\s+")
    private val levelTags = setOf("error", "warning", "info", "debug", "log", "chat")
    private val leadingTag = Regex("^\\[([^\\]]{1,40})\\]")

    fun isHidden(rules: List<HideRule>, entry: LogEntry): Boolean {
        if (rules.isEmpty() || entry.kind == LogKind.Command || entry.kind == LogKind.Info) return false
        val plugin = pluginOf(entry.text)
        for (rule in rules) {
            if (rule.value.isEmpty()) continue
            if (rule.isPlugin) {
                if (plugin != null && plugin.equals(rule.value, ignoreCase = true)) return true
            } else if (entry.text.contains(rule.value, ignoreCase = true)) return true
        }
        return false
    }

    /** The plugin named at the start of a line, such as "Economics" for "[Economics] Saving balances", or null. */
    fun pluginOf(text: String): String? =
        leadingTag.find(timePrefix.replace(text, "").trim())?.groupValues?.get(1)?.trim()

    /** The plugins that have written to the console, busiest first. */
    fun pluginsSeen(entries: List<LogEntry>): List<Pair<String, Int>> =
        entries.asSequence()
            .filter { it.kind == LogKind.Normal || it.kind == LogKind.Warning || it.kind == LogKind.Error }
            .mapNotNull { pluginOf(it.text) }
            .filter { it.isNotBlank() && it.lowercase() !in levelTags }
            .groupingBy { it.lowercase() }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
            .toList()
}

data class BanEntry(val index: String, val steamId: String, val name: String, val reason: String, val expiry: Long) {
    val permanent: Boolean get() = expiry < 0
}

/** Reads the lines `banlistex` prints: `1 76561198000000000 "name" "reason" -1`. */
object BanListParser {
    private val line = Regex("^\\s*(?:\\d{1,2}:\\d{2}:\\d{2}\\s+)?(\\d+)\\s+(\\d{15,20})\\s+\"(.*?)\"\\s+\"(.*)\"\\s+(-?\\d+)\\s*$")

    /** Returns null if the reply is anything other than a ban list (so the caller can show it as text instead). */
    fun tryParse(reply: String): List<BanEntry>? {
        if (reply.isBlank() || reply.length > 400_000) return null
        val lines = reply.replace("\r\n", "\n").replace('\r', '\n').split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val out = ArrayList<BanEntry>(lines.size)
        for (l in lines) {
            val m = line.find(l) ?: return null
            val g = m.groupValues
            out += BanEntry(g[1], g[2], g[3], g[4], g[5].toLongOrNull() ?: -1)
        }
        return out
    }

    /** "Permanent", or the date the ban ends. */
    fun describeExpiry(expiry: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (expiry < 0) return "Permanent"
        if (expiry < 1_000_000_000L) return "in " + Fmt.duration(expiry)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val end = expiry * 1000
        return fmt.format(java.util.Date(end)) + if (end < nowMillis) " (expired)" else ""
    }
}

object Fmt {
    /** 93784 -> "1d 2h", 3700 -> "1h 1m", 59 -> "59s". */
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val d = s / 86400
        val h = (s % 86400) / 3600
        val m = (s % 3600) / 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m"
            else -> "${s}s"
        }
    }

    fun memory(mb: Long): String = if (mb >= 1024) String.format(Locale.US, "%.1f GB", mb / 1024.0) else "$mb MB"
}
