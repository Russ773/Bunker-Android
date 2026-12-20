package app.getbunker.rcon.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * A Bunker backup: everything you set up, to move to a new phone or keep safe.
 *
 * What is NOT in it: RCON passwords and the Steam key. They are encrypted with a key that never leaves this phone's
 * Keystore, and a backup file can end up anywhere (Drive, email), so they are left out on purpose. After restoring on a
 * new phone, each server asks for its password once.
 */
@Serializable
data class BackupFile(
    val app: String = "",   // must say MARKER; empty by default so any old JSON file is not taken for a backup
    val version: Int = 1,
    val createdMillis: Long = 0,
    val settings: AppSettings = AppSettings(),
    /** Player databases (with your notes), by server id. */
    val players: Map<String, List<PlayerRecord>> = emptyMap(),
) {
    companion object { const val MARKER = "Bunker RCON backup" }
}

object Backup {
    /** The backup text for [settings] and the player databases. Secrets are blanked. */
    fun write(settings: AppSettings, players: Map<String, List<PlayerRecord>>, nowMillis: Long = System.currentTimeMillis()): String {
        val clean = settings.copy(
            servers = settings.servers.map { it.copy(passwordEnc = "") },
            steamApiKeyEnc = "",
            discordWebhookEnc = "",
        )
        return BunkerJson.encodeToString(BackupFile(app = BackupFile.MARKER, createdMillis = nowMillis, settings = clean, players = players))
    }

    /** Reads a backup, or null if the text is not a Bunker backup. */
    fun read(text: String): BackupFile? = try {
        BunkerJson.decodeFromString<BackupFile>(text).takeIf { it.app == BackupFile.MARKER && it.version >= 1 }
    } catch (_: Exception) {
        null
    }

    /**
     * The settings after restoring [backup] over [current]. Everything comes from the backup, except:
     * passwords and the Steam key stay as they are on this phone (a server with the same id keeps its password), and
     * "first run done" is never turned back off.
     */
    fun restore(current: AppSettings, backup: AppSettings): AppSettings {
        val keep = current.servers.associate { it.id to it.passwordEnc }
        val servers = backup.servers.map { it.copy(passwordEnc = keep[it.id].orEmpty()) }
        return backup.copy(
            servers = servers,
            activeServerId = backup.activeServerId?.takeIf { id -> servers.any { it.id == id } } ?: servers.firstOrNull()?.id,
            steamApiKeyEnc = current.steamApiKeyEnc,
            discordWebhookEnc = current.discordWebhookEnc,
            discordEnabled = backup.discordEnabled && current.discordWebhookEnc.isNotEmpty(),
            firstRunDone = current.firstRunDone || backup.firstRunDone,
        )
    }

    /** Servers that will need their password typed again after a restore (the demo server never needs one). */
    fun needPassword(restored: AppSettings): List<ServerProfile> = restored.servers.filter { it.passwordEnc.isEmpty() && !it.isDemo }

    /** A short description of what a backup holds, for the confirm box. */
    fun describe(b: BackupFile): String {
        val s = b.settings
        val notes = b.players.values.sumOf { list -> list.count { it.note.isNotBlank() } }
        fun n(count: Int, one: String, many: String = one + "s") = "$count ${if (count == 1) one else many}"
        return listOf(
            n(s.servers.size, "server"), n(s.shortcuts.size, "shortcut"), n(s.schedules.size, "schedule"),
            n(s.watchList.size, "watched player"), n(s.giveKits.size, "kit"), n(s.savedAnnouncements.size, "saved message"),
            n(b.players.values.sumOf { it.size }, "player in the database", "players in the database"), n(notes, "note"),
        ).joinToString(", ")
    }
}
