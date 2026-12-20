package app.getbunker.rcon

import app.getbunker.rcon.data.AppSettings
import app.getbunker.rcon.data.Backup
import app.getbunker.rcon.data.GiveKit
import app.getbunker.rcon.data.KitItem
import app.getbunker.rcon.data.PlayerRecord
import app.getbunker.rcon.data.ServerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val eu = ServerProfile(id = "a1", name = "EU", host = "1.2.3.4", passwordEnc = "SECRET-EU")
    private val us = ServerProfile(id = "b2", name = "US", host = "5.6.7.8", passwordEnc = "SECRET-US")
    private val settings = AppSettings(
        servers = listOf(eu, us), activeServerId = "b2", steamApiKeyEnc = "STEAMKEY",
        giveKits = listOf(GiveKit("Starter", listOf(KitItem("wood", 1000)))),
    )

    @Test fun secretsAreNeverWritten() {
        val text = Backup.write(settings, mapOf("a1" to listOf(PlayerRecord("76561198000000001", "Vex", note = "aimbot?"))))
        assertFalse(text.contains("SECRET"))
        assertFalse(text.contains("STEAMKEY"))
        assertTrue(text.contains("Starter"))
        assertTrue(text.contains("aimbot?"))
    }

    @Test fun roundTrip() {
        val b = Backup.read(Backup.write(settings, emptyMap(), nowMillis = 42))
        assertNotNull(b)
        assertEquals(42L, b!!.createdMillis)
        assertEquals(listOf("EU", "US"), b.settings.servers.map { it.name })
        assertEquals("b2", b.settings.activeServerId)
    }

    @Test fun notABackup() {
        assertNull(Backup.read("{}"))
        assertNull(Backup.read("hello"))
    }

    @Test fun restoreKeepsThisPhonesPasswordsAndSteamKey() {
        val onPhone = AppSettings(servers = listOf(eu), steamApiKeyEnc = "PHONEKEY", firstRunDone = true)
        val backup = Backup.read(Backup.write(settings, emptyMap()))!!
        val r = Backup.restore(onPhone, backup.settings)
        assertEquals("SECRET-EU", r.servers.first { it.id == "a1" }.passwordEnc)   // same server: password kept
        assertEquals("", r.servers.first { it.id == "b2" }.passwordEnc)            // new server: asks once
        assertEquals("PHONEKEY", r.steamApiKeyEnc)
        assertTrue(r.firstRunDone)
        assertEquals(listOf("b2"), Backup.needPassword(r).map { it.id })
        assertEquals(1, r.giveKits.size)
    }
}
