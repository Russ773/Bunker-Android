package app.getbunker.rcon

import app.getbunker.rcon.rcon.BanLength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BanLengthTest {
    private val id = "76561198000000001"

    @Test fun permanentHasNoLength() =
        assertEquals("banid $id \"Vex\" \"Cheating\"", BanLength.command(id, "Vex", "Cheating", null))

    @Test fun timedBanAddsDays() =
        assertEquals("banid $id \"Vex\" \"Toxic\" 7d", BanLength.command(id, "Vex", "Toxic", 7))

    @Test fun blankNameAndReasonGetDefaults() =
        assertEquals("banid $id \"$id\" \"Banned by admin\" 1d", BanLength.command(id, "", "", 1))

    @Test fun quotesInReasonCannotBreakTheCommand() {
        val c = BanLength.command(id, "A\"B", "x\" ; quit", 3)
        assertEquals(false, c.contains("\" ; quit"))
        assertEquals(true, c.endsWith(" 3d"))
    }

    @Test fun readsLengths() {
        assertEquals(86_400L, BanLength.seconds("1d"))
        assertEquals(7 * 86_400L, BanLength.seconds("1w"))
        assertEquals(12 * 3600L, BanLength.seconds("12h"))
        assertNull(BanLength.seconds(null))
        assertNull(BanLength.seconds("forever"))
    }

    @Test fun describes() {
        assertEquals("This bans the player permanently.", BanLength.describe(null))
        assertEquals("This bans the player for 1 day.", BanLength.describe(1))
        assertEquals("This bans the player for 30 days.", BanLength.describe(30))
    }
}
