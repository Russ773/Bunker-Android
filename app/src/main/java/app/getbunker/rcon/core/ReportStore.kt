package app.getbunker.rcon.core

import android.content.Context
import app.getbunker.rcon.data.BunkerJson
import app.getbunker.rcon.rcon.PlayerReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * F7 reports for one server, newest first, kept on this phone so they are still there after the app is closed.
 * Holds the last [MAX] reports. [unread] counts reports that came in since the Reports screen was last opened.
 */
class ReportStore(serverId: String, context: Context) {
    private val file = File(File(context.filesDir, "reports"), "$serverId.json")

    private val _reports = MutableStateFlow(load())
    val reports: StateFlow<List<PlayerReport>> = _reports

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread

    private fun load(): List<PlayerReport> = try {
        if (file.exists()) BunkerJson.decodeFromString<List<PlayerReport>>(file.readText()) else emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    private fun save() {
        try {
            file.parentFile?.mkdirs()
            file.writeText(BunkerJson.encodeToString(_reports.value))
        } catch (_: Exception) { }
    }

    fun add(report: PlayerReport) {
        _reports.value = (listOf(report) + _reports.value).take(MAX)
        _unread.value++
        save()
    }

    fun markRead() { _unread.value = 0 }

    fun clear() { _reports.value = emptyList(); _unread.value = 0; save() }

    /** How many reports name this player as the one reported. */
    fun countAbout(steamId: String): Int = _reports.value.count { it.targetId == steamId }

    companion object { const val MAX = 300 }
}
