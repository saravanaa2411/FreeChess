package io.github.saravanaa2411.chessteacher.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The single strength label table used by every screen. */
class StrengthLabelsTest {

    @Test
    fun everyLevelHasAnApproximateEloThatGrowsWithTheLevel() {
        val elos = (LevelMapping.MIN_LEVEL..LevelMapping.MAX_LEVEL).map { StrengthLabels.levelElo(it) }
        assertEquals(20, elos.size)
        assertEquals(elos.sorted(), elos)
        assertEquals("Two levels show the same label", elos.size, elos.toSet().size)
        assertTrue(elos.first() >= 400)
        assertTrue(elos.last() <= 3200)
    }

    @Test
    fun levelMappingAndTheTableGiveTheSameNumber() {
        for (level in LevelMapping.MIN_LEVEL..LevelMapping.MAX_LEVEL) {
            assertEquals(StrengthLabels.levelElo(level), LevelMapping.settingsFor(level).approxElo)
        }
        // Pulls bad levels into the range, like LevelMapping does.
        assertEquals(StrengthLabels.levelElo(1), StrengthLabels.levelElo(-5))
        assertEquals(StrengthLabels.levelElo(20), StrengthLabels.levelElo(99))
    }

    @Test
    fun everyLabelIsWordedAsApproximate() {
        for (level in LevelMapping.MIN_LEVEL..LevelMapping.MAX_LEVEL) {
            val label = StrengthLabels.label(StrengthLabels.levelElo(level))
            assertTrue("Label '$label' must say about", label == "about ${StrengthLabels.levelElo(level)}")
            assertTrue(label.startsWith("about "))
        }
        assertEquals("about 400", StrengthLabels.label(400))
    }

    @Test
    fun everyBotOfTheDataFileHasALabel() {
        val expected = setOf(
            "pip", "nora", "milo", "zara", "toby", "luna", "bruno", "ivy", "oscar", "hana",
            "ravi", "maya", "felix", "sofia", "kai", "amina", "dante", "celeste", "viktor", "titan",
        )
        assertEquals(expected, StrengthLabels.botIds())
        for (id in expected) {
            val elo = StrengthLabels.botElo(id)
            assertNotNull("No label for bot $id", elo)
            assertTrue("Label of $id is $elo", elo!! in 400..3000)
        }
        assertNull(StrengthLabels.botElo("unknown-bot"))
    }
}
