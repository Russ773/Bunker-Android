package app.getbunker.rcon

import app.getbunker.rcon.rcon.RconParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportParseTest {
    @Test fun readsPlayerReport() {
        val raw = """{"PlayerId":"76561198000000001","PlayerName":"Ash","TargetId":"76561198000000002","TargetName":"<color=red>Vex</color>","Subject":"aimbot","Message":"through walls","Type":"cheat"}"""
        val r = RconParsers.parseReport(raw, nowMillis = 5)!!
        assertTrue(r.aboutPlayer)
        assertEquals("Vex", r.targetName)
        assertEquals("cheat", r.typeLabel)
        assertEquals("Ash reported Vex (cheat): aimbot", r.summary)
        assertEquals(5L, r.timeMillis)
    }

    @Test fun feedbackHasNoTarget() {
        val raw = """{"PlayerId":"76561198000000001","PlayerName":"Ash","Subject":"stuck","Message":"rock","Type":1}"""
        val r = RconParsers.parseReport(raw)!!
        assertFalse(r.aboutPlayer)
        assertEquals("bug", r.typeLabel)
        assertEquals("Ash sent bug: stuck", r.summary)
    }

    @Test fun notAReport() {
        assertNull(RconParsers.parseReport("just a console line"))
        assertNull(RconParsers.parseReport("""{"Username":"Ash","Message":"hi"}"""))
    }
}
