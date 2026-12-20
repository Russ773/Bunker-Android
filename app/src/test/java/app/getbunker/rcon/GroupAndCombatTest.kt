package app.getbunker.rcon

import app.getbunker.rcon.rcon.CombatLogParser
import app.getbunker.rcon.rcon.GroupAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupAndCombatTest {
    private val a = "76561198000000001"
    private val b = "76561198000000002"

    @Test fun groupKickSkipsBadIdsAndRepeats() =
        assertEquals(listOf("kick \"$a\" \"Toxic\"", "kick \"$b\" \"Toxic\""), GroupAction.kick(listOf(a, "bad", b, a), "Toxic"))

    @Test fun teleportSkipsTheDestination() =
        assertEquals(listOf("teleport \"$b\" \"$a\""), GroupAction.teleportTo(listOf(a, b), a))

    @Test fun giveChecksItemAndAmount() {
        assertEquals(listOf("inventory.giveto \"$a\" \"wood\" 500"), GroupAction.give(listOf(a), "wood", 500))
        assertTrue(GroupAction.give(listOf(a), "wood\" ; quit", 5).isEmpty())
        assertTrue(GroupAction.give(listOf(a), "wood", 0).isEmpty())
    }

    @Test fun readsCombatLogWithSpacesInNames() {
        val text = """
time     attacker  id                 target    id                 weapon       ammo         area   distance  old_hp  new_hp  info    hits
377.00s  Ash Grey  $a  Vex       $b  rifle.ak     riflebullet  head   105.7m    38.0    0.0     killed  1
331.00s  Vex       $b  Ash Grey  $a  bow.hunting  arrow.wooden arm    19.2m     82.0    38.0            1
""".trimIndent()
        val hits = CombatLogParser.parse(text)!!
        assertEquals(2, hits.size)
        assertEquals("Ash Grey", hits[0].attacker)
        assertEquals(a, hits[0].attackerId)
        assertEquals(b, hits[0].targetId)
        assertTrue(hits[0].headshot)
        assertEquals(105.7, hits[0].metres!!, 0.01)
        assertEquals("killed", hits[0].info)
        assertEquals("Ash Grey", hits[1].target)
        assertEquals(331.0, hits[1].secondsAgo!!, 0.01)
    }

    @Test fun emptyAndInvalid() {
        assertEquals(0, CombatLogParser.parse("Combat log empty.")!!.size)
        assertNull(CombatLogParser.parse("invalid player"))
    }
}
