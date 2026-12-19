package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
import kotlin.random.Random

/**
 * Debug-only check of the real Stockfish path: plays [MOVES] bot moves from the start
 * position with the normal [BotMovePicker] and reports the time of each move.
 *
 * The Engine test screen calls this only in a debug build, so the real engine runs on the
 * phone. It changes no saved game and no settings.
 */
object BotSmoke {

    /** How many bot moves one smoke run plays. */
    const val MOVES: Int = 6

    /** The bot used for the smoke run: it has an opening line, a style and level 4. */
    const val SAMPLE_BOT_ID: String = "zara"

    /** One move of the smoke run and how long its search took. */
    data class SmokeMove(
        val index: Int,
        val uci: String,
        val source: String,
        val elapsedMs: Long,
    )

    /** Plays [moves] bot moves for [bot] against [manager], from the start position. */
    suspend fun run(
        manager: EngineManager,
        bot: Bot,
        moves: Int = MOVES,
        rng: Random = Random(1),
    ): List<SmokeMove> {
        val settings = LevelMapping.settingsFor(bot.level)
        applyStrength(manager, settings)
        val access = object : BotEngineAccess {
            override suspend fun candidateMoves(fen: String, limits: SearchLimits, multiPv: Int) =
                manager.candidateMoves(fen, limits, multiPv)

            override suspend fun plainMove(fen: String, settings: LevelSettings) =
                manager.bestMove(fen, SearchLimits(moveTimeMs = settings.moveTimeMs))
        }
        val game = GameState.startPosition()
        val history = mutableListOf<String>()
        val result = mutableListOf<SmokeMove>()
        repeat(moves) { index ->
            val startedAt = System.currentTimeMillis()
            val picked = BotMovePicker.pick(
                game = game,
                bot = bot,
                history = history,
                engine = access,
                rng = rng,
            ) ?: return result
            val played = game.makeMoveUci(picked.move)
            if (!played.isPlayed) return result
            history += picked.move
            result += SmokeMove(
                index = index + 1,
                uci = picked.move,
                source = picked.sourceText,
                elapsedMs = System.currentTimeMillis() - startedAt,
            )
        }
        return result
    }

    /** Sets the strength of [bot]'s level, like a real game does. */
    suspend fun applyStrength(manager: EngineManager, settings: LevelSettings) {
        if (settings.skillLevel != null) {
            manager.setStrength(null)
            manager.setOption(SKILL_LEVEL_OPTION, settings.skillLevel.toString())
        } else {
            manager.setStrength(settings.eloLimit)
            manager.setOption(SKILL_LEVEL_OPTION, FULL_SKILL_LEVEL)
        }
    }

    private const val SKILL_LEVEL_OPTION = "Skill Level"
    private const val FULL_SKILL_LEVEL = "20"
}
