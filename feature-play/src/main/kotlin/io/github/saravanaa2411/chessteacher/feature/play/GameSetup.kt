package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import kotlin.random.Random

/** The color the human picks in the start dialog. */
enum class ColorChoice(val label: String) {
    WHITE("White"),
    BLACK("Black"),
    RANDOM("Random");

    /** The color the human plays. [RANDOM] gives White or Black with the same chance. */
    fun resolve(random: Random = Random.Default): Color = when (this) {
        WHITE -> Color.WHITE
        BLACK -> Color.BLACK
        RANDOM -> if (random.nextBoolean()) Color.WHITE else Color.BLACK
    }
}

/** What the start dialog holds: the color, the bot, and the level of the next game. */
data class GameSetup(
    val colorChoice: ColorChoice = ColorChoice.WHITE,
    val level: Int = LevelMapping.DEFAULT_LEVEL,
    /** The bot the human picked. Null when no bot list is loaded. */
    val bot: Bot? = null,
) {

    /** The same setup with [level] pulled into the allowed range. */
    fun withLevel(level: Int): GameSetup =
        copy(level = level.coerceIn(LevelMapping.MIN_LEVEL, LevelMapping.MAX_LEVEL))

    /** The same setup with [bot] picked and its level for the game. */
    fun withBot(bot: Bot): GameSetup = copy(bot = bot, level = bot.level)
}
