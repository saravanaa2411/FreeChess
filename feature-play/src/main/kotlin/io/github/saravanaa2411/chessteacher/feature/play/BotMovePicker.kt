package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.CandidateMove
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.PlayStyle
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
import io.github.saravanaa2411.chessteacher.core.engine.StyleMoveChooser
import io.github.saravanaa2411.chessteacher.core.engine.StyleWeightsTable
import kotlin.random.Random
import kotlinx.coroutines.CancellationException

/** Where the move of a bot came from. */
enum class MoveSource(val label: String) {
    BOOK("Book"),
    STYLE("Style"),
    ENGINE("Engine"),
}

/** One move the bot chose, and where it came from. */
data class PickedMove(val move: String, val source: MoveSource)

/** One opening line of a bot, with a weight for the random line choice. */
data class BookLine(val moves: List<String>, val weight: Double = 1.0) {
    init {
        require(weight > 0.0) { "A book line needs a positive weight" }
    }
}

/** What [BotMovePicker] needs from the engine. */
interface BotEngineAccess {
    /** The top MultiPV lines of one search. */
    suspend fun candidateMoves(fen: String, limits: SearchLimits, multiPv: Int): List<CandidateMove>

    /** The plain move of the level, exactly as a game without a bot plays it. */
    suspend fun plainMove(fen: String, settings: LevelSettings): BestMoveResult
}

/**
 * Picks the move of a bot: from its opening book first, then from its style, and as a last
 * resort from the plain Level move.
 *
 * The book state is computed from the move history every time, so resume and undo need no
 * saved book state.
 */
object BotMovePicker {

    /** The most plies of a game in which a bot follows its opening book. */
    const val MAX_BOOK_PLIES: Int = 16

    /** The chance to follow the book when the bot data gives none. */
    const val DEFAULT_BOOK_CHANCE: Double = 0.9

    /** How many top lines the style step looks at. */
    const val STYLE_MULTI_PV: Int = 4

    /** The small extra time for a multi-line search, on top of the Level move time. */
    const val SEARCH_EXTRA_MS: Long = 200L

    /**
     * Picks the move of [bot] for [game] with the moves [history] played so far.
     *
     * Returns null when the engine gives no move at all. Throws [EngineException] when the
     * engine fails. [bookLines] and [bookChance] override the bot data for tests and future
     * data fields; by default the bot's opening lines have equal weight and the book chance
     * is [DEFAULT_BOOK_CHANCE].
     */
    suspend fun pick(
        game: GameState,
        bot: Bot,
        history: List<String>,
        engine: BotEngineAccess,
        rng: Random = Random.Default,
        bookLines: List<BookLine> = bot.openings.map { BookLine(it) },
        bookChance: Double = DEFAULT_BOOK_CHANCE,
        maxBookPlies: Int = MAX_BOOK_PLIES,
    ): PickedMove? {
        val fen = game.toFen()
        val bookMove = bookMove(game, history, bookLines, bookChance, maxBookPlies, rng)
        if (bookMove != null) return PickedMove(bookMove, MoveSource.BOOK)

        val settings = LevelMapping.settingsFor(bot.level)
        val limits = SearchLimits(moveTimeMs = settings.moveTimeMs + SEARCH_EXTRA_MS)
        val candidates = try {
            engine.candidateMoves(fen, limits, STYLE_MULTI_PV)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (candidates.isNotEmpty()) {
            val style = PlayStyle.fromId(bot.style.id) ?: PlayStyle.BALANCED
            val maxLossCp = StyleWeightsTable.forStyle(style).maxLossCp
            val features = candidates.mapNotNull { candidate ->
                MoveFeatures.of(fen, candidate.uci)?.let { candidate.uci to it }
            }.toMap()
            val chosen = StyleMoveChooser.choose(
                candidates = candidates,
                features = features,
                style = style,
                maxLossCp = maxLossCp,
                rng = rng,
            )
            if (chosen != null) return PickedMove(chosen, MoveSource.STYLE)
        }
        return plainMove(engine, fen, settings)
    }

    /** The next move of the opening book, or null when the bot leaves the book now. */
    private fun bookMove(
        game: GameState,
        history: List<String>,
        bookLines: List<BookLine>,
        bookChance: Double,
        maxBookPlies: Int,
        rng: Random,
    ): String? {
        if (history.size >= maxBookPlies) return null
        val played = history.map { it.trim().lowercase() }
        val legal = game.legalMoves().map { it.toUci().lowercase() }.toSet()
        val matching = bookLines.mapNotNull { line ->
            val moves = line.moves.map { it.trim().lowercase() }
            if (moves.size <= played.size) return@mapNotNull null
            if (moves.subList(0, played.size) != played) return@mapNotNull null
            val next = moves[played.size]
            if (next !in legal) return@mapNotNull null
            line to next
        }
        if (matching.isEmpty()) return null
        if (bookChance < 1.0 && rng.nextDouble() >= bookChance.coerceAtLeast(0.0)) return null
        val total = matching.sumOf { it.first.weight }
        var roll = rng.nextDouble() * total
        for ((line, next) in matching) {
            roll -= line.weight
            if (roll < 0.0) return next
        }
        return matching.last().second
    }

    /** The plain Level move, exactly as a game without a bot plays it. */
    private suspend fun plainMove(
        engine: BotEngineAccess,
        fen: String,
        settings: LevelSettings,
    ): PickedMove? = when (val result = engine.plainMove(fen, settings)) {
        is BestMoveResult.Move -> PickedMove(result.move, MoveSource.ENGINE)
        BestMoveResult.NoMove -> null
        is BestMoveResult.Failure -> throw EngineException(result.message)
    }
}
