package app.getbunker.rcon

import app.getbunker.rcon.rcon.DemoWorld
import app.getbunker.rcon.rcon.PluginListParser
import app.getbunker.rcon.rcon.RconMessage
import app.getbunker.rcon.rcon.RconParsers
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import kotlin.random.Random

class DemoWorldTest {
    private val seen = ArrayList<RconMessage>()
    private fun world() = DemoWorld(Random(7)) { seen += it }

    @Test fun `server info and player list read back through the real parsers`() {
        val w = world()
        val info = RconParsers.parseInfo(w.run("serverinfo"))
        assertNotNull(info)
        assertEquals(w.players.size, info!!.players)
        val list = RconParsers.parsePlayers(w.run("playerlist"))
        assertNotNull(list)
        assertEquals(w.players.size, list!!.size)
        assertTrue(list.all { it.steamId.startsWith("7656120225") })
    }

    @Test fun `kick removes the player and unknown players are reported`() {
        val w = world()
        val first = w.players.first()
        assertEquals("Kicked: ${first.name}", w.run("kick ${first.steamId} \"bye\""))
        assertFalse(w.players.contains(first))
        assertTrue(w.run("kick 1").startsWith("Player not found"))
    }

    @Test fun `ban list shows a new ban and unban takes it away`() {
        val w = world()
        val target = w.players.first()
        w.run("banid ${target.steamId} \"${target.name}\" \"Cheating\"")
        assertFalse(w.players.contains(target))
        assertTrue(w.run("banlistex").contains(target.steamId))
        assertTrue(w.run("unban ${target.steamId}").startsWith("Unbanned"))
        assertFalse(w.run("banlistex").contains(target.steamId))
    }

    @Test fun `plugin list parses as a Carbon table`() {
        val list = PluginListParser.tryParse(DemoWorld(Random(1)) { }.run("c.plugins"))
        assertNotNull(list)
        assertTrue(list!!.rows.isNotEmpty())
    }

    @Test fun `chat sent as the admin arrives as a chat message`() {
        val w = world()
        w.run("bunker.say 0 \"Admin\" \"#aaff55\" \"hello there\"")
        val chat = seen.last()
        assertEquals("Chat", chat.type)
        assertEquals("hello there", RconParsers.parseChat(chat.message).message)
    }

    @Test fun `time passing produces console lines and keeps the player count sensible`() {
        val w = world()
        repeat(200) { w.tick() }
        assertTrue(seen.isNotEmpty())
        assertTrue(w.players.size in 1..DemoWorld.MAX_PLAYERS)
    }

    @Test fun `unknown commands say so`() {
        assertEquals("Unknown command: nope", world().run("nope now"))
    }
}
