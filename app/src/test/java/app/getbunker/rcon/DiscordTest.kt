package app.getbunker.rcon

import app.getbunker.rcon.core.DiscordWebhook
import app.getbunker.rcon.core.SessionEvent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordTest {
    @Test fun webhookAddresses() {
        assertTrue(DiscordWebhook.isValid("https://discord.com/api/webhooks/123456789012345678/abcDEF_ghi-jklMNOpqrSTUvwx"))
        assertTrue(DiscordWebhook.isValid("https://ptb.discord.com/api/webhooks/123456789012345678/abcDEF_ghi-jklMNOpqrSTUvwx"))
        assertFalse(DiscordWebhook.isValid("http://discord.com/api/webhooks/123456789012345678/abcDEF_ghi-jklMNOpqrSTUvwx"))
        assertFalse(DiscordWebhook.isValid("https://evil.example/api/webhooks/123456789012345678/abcDEF_ghi-jklMNOpqrSTUvwx"))
        assertFalse(DiscordWebhook.isValid("https://discord.com.evil.example/api/webhooks/1234567/abcDEF_ghi-jklMNOpqrSTUvwx"))
    }

    @Test fun payloadBlocksMentionsAndEscapesText() {
        val body = DiscordWebhook.payload("Watch-word", "Vex: \"@everyone\" raid now", DiscordWebhook.RED, "EU PvE")
        val o = Json.parseToJsonElement(body).jsonObject
        assertEquals(0, o["allowed_mentions"]!!.jsonObject["parse"]!!.jsonArray.size)
        val embed = o["embeds"]!!.jsonArray[0].jsonObject
        assertEquals("Vex: \"@everyone\" raid now", embed["description"]!!.jsonPrimitive.content)
        assertEquals("EU PvE", embed["footer"]!!.jsonObject["text"]!!.jsonPrimitive.content)
    }

    @Test fun whichEventsGo() {
        assertEquals("Server restarted", DiscordWebhook.forEvent("EU", SessionEvent.Restarted(3600))!!.first)
        assertEquals("Watch-word in chat", DiscordWebhook.forEvent("EU", SessionEvent.ChatWatch("Vex", "hack"))!!.first)
        assertNull(DiscordWebhook.forEvent("EU", SessionEvent.ConnectionLost))
        assertNull(DiscordWebhook.forEvent("EU", SessionEvent.PlayerJoined("Vex")))
    }
}
