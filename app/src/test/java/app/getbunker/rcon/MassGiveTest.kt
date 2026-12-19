package app.getbunker.rcon

import app.getbunker.rcon.rcon.MassGive
import app.getbunker.rcon.rcon.MassGive.Line
import org.junit.Assert.assertEquals
import org.junit.Test

class MassGiveTest {
    private val a = "76561202250000101"
    private val b = "76561202250000102"

    @Test fun everyoneGetsOneGiveallPerItem() {
        val cmds = MassGive.commands(listOf(Line("wood", 1000), Line("rifle.ak", 1)), null)
        assertEquals(listOf("inventory.giveall \"wood\" 1000", "inventory.giveall \"rifle.ak\" 1"), cmds)
    }

    @Test fun chosenPlayersGetEveryItem() {
        val cmds = MassGive.commands(listOf(Line("wood", 10), Line("stones", 20)), listOf(a, b))
        assertEquals(
            listOf(
                "inventory.giveto \"$a\" \"wood\" 10", "inventory.giveto \"$a\" \"stones\" 20",
                "inventory.giveto \"$b\" \"wood\" 10", "inventory.giveto \"$b\" \"stones\" 20",
            ),
            cmds,
        )
    }

    @Test fun badInputIsLeftOut() {
        val lines = listOf(Line("wood\" ; quit", 10), Line("stones", 0), Line("metal.fragments", MassGive.MAX_AMOUNT + 1), Line("scrap", 5))
        assertEquals(listOf("inventory.giveto \"$a\" \"scrap\" 5"), MassGive.commands(lines, listOf(a, "not-an-id", a)))
    }

    @Test fun noPlayersChosenMeansNoCommands() {
        assertEquals(emptyList<String>(), MassGive.commands(listOf(Line("wood", 10)), emptyList()))
    }

    @Test fun addingTheSameItemChangesItsAmount() {
        val list = MassGive.add(MassGive.add(emptyList(), Line("wood", 10)), Line("wood", 500))
        assertEquals(listOf(Line("wood", 500)), list)
    }

    @Test fun listStopsAtTheLimit() {
        var list = emptyList<Line>()
        repeat(MassGive.MAX_ITEMS + 3) { list = MassGive.add(list, Line("item$it", 1)) }
        assertEquals(MassGive.MAX_ITEMS, list.size)
        assertEquals(500, MassGive.add(list, Line("item0", 500)).first().amount)   // an item already in the list can still be changed
    }
}
