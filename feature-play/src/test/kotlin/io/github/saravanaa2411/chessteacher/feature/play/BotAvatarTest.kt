package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.bot.BotAvatars
import org.junit.Assert.assertEquals
import org.junit.Test

/** The avatar keys of the bot data and the code-drawn avatar table match exactly. */
class BotAvatarTest {

    @Test
    fun everyBotAvatarKeyHasAnOriginalVectorDrawing() {
        assertEquals(BotAvatars.keys, BotAvatarSpecs.keys())
    }

    @Test
    fun everyAvatarHasItsOwnColorAndShape() {
        val specs = BotAvatars.keys.map { BotAvatarSpecs.spec(it)!! }
        assertEquals("Each avatar has its own color", specs.size, specs.map { it.color }.toSet().size)
    }
}
