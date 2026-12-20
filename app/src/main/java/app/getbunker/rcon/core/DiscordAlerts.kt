package app.getbunker.rcon.core

import app.getbunker.rcon.data.SecretBox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Discord webhook messages: building them, and checking a webhook address. No network here, so it can be tested. */
object DiscordWebhook {
    private val urlRegex = Regex("^https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d{5,30}/[A-Za-z0-9_-]{20,200}$")

    fun isValid(url: String): Boolean = urlRegex.matches(url.trim())

    /**
     * The JSON for one alert: an embed with a title, text and colour. Mentions are switched off
     * (allowed_mentions with nothing in it), so a player typing @everyone in chat can never ping the admins' server.
     */
    fun payload(title: String, text: String, colour: Int, server: String): String = buildJsonObject {
        put("username", "Bunker")
        putJsonObject("allowed_mentions") { put("parse", JsonArray(emptyList())) }
        putJsonArray("embeds") {
            add(buildJsonObject {
                put("title", title.take(250))
                put("description", text.take(3500))
                put("color", colour)
                putJsonObject("footer") { put("text", server.take(200)) }
            })
        }
    }.toString()

    /** (title, text, colour) for an event, or null for events that are not sent to Discord. */
    fun forEvent(server: String, event: SessionEvent): Triple<String, String, Int>? {
        if (event is SessionEvent.ChatWatch) return Triple("Watch-word in chat", "**${event.name}**: ${event.message}", BLUE)
        val (title, text) = AlertText.of(server, event) ?: return null
        val colour = when (event) {
            is SessionEvent.Restarted, is SessionEvent.Reported -> RED
            is SessionEvent.LowFps, is SessionEvent.PlayerDrop -> ORANGE
            else -> BLUE
        }
        return Triple(title, text, colour)
    }

    const val RED = 0xE5484D
    const val ORANGE = 0xF5A524
    const val BLUE = 0x3E9BFF
}


/**
 * Sends alerts to the Discord channel the admin chose, so a whole admin team sees them. Off unless a webhook is set.
 * Messages go out one at a time, at most one every two seconds (Discord limits webhooks), and if a burst piles up the
 * oldest extra ones are dropped rather than flooding the channel.
 */
class DiscordAlerts(private val app: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<String>(capacity = 10, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)

    init {
        scope.launch {
            for (body in queue) {
                post(webhook() ?: continue, body)
                delay(2000)
            }
        }
    }

    private fun webhook(): String? {
        val s = app.settings.current
        if (!s.discordEnabled || s.discordWebhookEnc.isEmpty()) return null
        return SecretBox.decrypt(s.discordWebhookEnc).takeIf(DiscordWebhook::isValid)
    }

    fun onEvent(session: ServerSession, event: SessionEvent) {
        if (webhook() == null) return
        if (event is SessionEvent.ChatWatch && !app.settings.current.discordChatWatch) return
        val (title, text, colour) = DiscordWebhook.forEvent(session.profile.displayName, event) ?: return
        queue.trySend(DiscordWebhook.payload(title, text, colour, session.profile.displayName))
    }

    /** Sends a test message to [url]. Returns null when it worked, or what went wrong. */
    suspend fun test(url: String): String? = withContext(Dispatchers.IO) {
        if (!DiscordWebhook.isValid(url)) return@withContext "That is not a Discord webhook address"
        post(url, DiscordWebhook.payload("Bunker is connected", "Alerts from Bunker will appear in this channel.", DiscordWebhook.BLUE, "Test message"))
    }

    private fun post(url: String, body: String): String? = try {
        val req = Request.Builder().url("$url?wait=true").post(body.toRequestBody("application/json".toMediaType())).build()
        app.http.newCall(req).execute().use { r -> if (r.isSuccessful) null else "Discord said ${r.code}" + if (r.code == 404) " (the webhook was deleted)" else "" }
    } catch (e: Exception) {
        "Could not reach Discord: ${e.message}"
    }
}
