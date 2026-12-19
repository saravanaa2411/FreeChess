package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.CandidateMove
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.MercyTracker
import io.github.saravanaa2411.chessteacher.core.engine.MistakeChooser
import io.github.saravanaa2411.chessteacher.core.engine.MistakeKind
import io.github.saravanaa2411.chessteacher.core.engine.MistakeProfiles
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
    MISTAKE("Mistake"),
}

/**
 * One move the bot chose, and where it came from.
 *
 * [wasMistake] and [kind] are for the debug log and for the reaction messages of P2.8/P2.9.
 * They are never saved with the game.
 */
data class PickedMove(
    val move: String,
    val source: MoveSource,
    val wasMistake: Boolean = false,
    val kind: MistakeKind? = null,
    /** How much the move loses against the best line, in centipawns. Null when unknown. */
    val scoreLossCp: Int? = null,
    /** The bot's own best score of the search, in centipawns from the bot's side. Null when unknown. */
    val botScoreCp: Int? = null,
) {
    /** The source text of the debug log: Book, Style, Engine or Mistake(<kind>). */
    val sourceText: String
        get() = when (source) {
            MoveSource.MISTAKE -> "Mistake(${kind?.label ?: "Unknown"})"
            else -> source.label
        }
}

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

    /** How many top lines a bot with a mistake profile looks at. */
    const val MISTAKE_MULTI_PV: Int = MistakeProfiles.MISTAKE_MULTI_PV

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
        mercyEnabled: Boolean = false,
        mercyTracker: MercyTracker? = null,
    ): PickedMove? {
        val fen = game.toFen()
        val bookMove = bookMove(game, history, bookLines, bookChance, maxBookPlies, rng)
        if (bookMove != null) return PickedMove(bookMove, MoveSource.BOOK)

        val settings = LevelMapping.settingsFor(bot.level)
        val style = PlayStyle.fromId(bot.style.id) ?: PlayStyle.BALANCED
        val styleWeights = StyleWeightsTable.forStyle(style)
        val profile = MistakeProfiles.forLevel(bot.level)

        // A balanced bot with no mistake profile plays the plain best move: no multi-line search.
        if (profile == null && style == PlayStyle.BALANCED && styleWeights.maxLossCp == 0) {
            return plainMove(engine, fen, settings)
        }

        val legalUcis = game.legalMoves().map { it.toUci() }.toSet()
        val multiPv = if (profile != null) {
            // Score many moves, so the mistake pool has visible beginner mistakes too.
            minOf(legalUcis.size, MISTAKE_MULTI_PV).coerceAtLeast(1)
        } else {
            STYLE_MULTI_PV
        }
        val limits = if (profile != null) {
            SearchLimits(
                depth = MistakeProfiles.MISTAKE_SEARCH_DEPTH,
                moveTimeMs = settings.moveTimeMs + SEARCH_EXTRA_MS,
            )
        } else {
            SearchLimits(moveTimeMs = settings.moveTimeMs + SEARCH_EXTRA_MS)
        }
        val candidates = try {
            engine.candidateMoves(fen, limits, multiPv)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (candidates.isNotEmpty()) {
            val features: Map<String, MoveFeatures>
            val styleCandidates: List<CandidateMove>
            if (profile != null) {
                val map = mutableMapOf<String, MoveFeatures>()
                for (uci in legalUcis) {
                    map[uci] = MoveFeatures.of(fen, uci) ?: MoveFeatures()
                }
                for (candidate in candidates) {
                    if (candidate.uci in legalUcis) {
                        MoveFeatures.of(fen, candidate.uci, withTactics = true)?.let {
                            map[candidate.uci] = it
                        }
                    }
                }
                features = map
                styleCandidates = candidates.filter { it.uci in legalUcis }
                val best = styleCandidates.maxByOrNull { it.strength }
                if (best != null) {
                    mercyTracker?.record(if (best.isMated) -1_000_000 else best.strength)
                    val effective = if (mercyEnabled && mercyTracker?.isActive == true) {
                        profile.copy(mistakeChance = MistakeProfiles.mercyChance(profile.mistakeChance))
                    } else {
                        profile
                    }
                    val chosen = MistakeChooser.choose(
                        candidates = candidates,
                        features = features,
                        profile = effective,
                        rng = rng,
                    )
                    if (chosen != null && chosen.wasMistake && chosen.move in legalUcis) {
                        val chosenCandidate = styleCandidates.firstOrNull { it.uci == chosen.move }
                        return PickedMove(
                            move = chosen.move,
                            source = MoveSource.MISTAKE,
                            wasMistake = true,
                            kind = chosen.kind,
                            scoreLossCp = chosenCandidate?.let { lossAgainstBest(best, it) },
                            botScoreCp = best.scoreCp,
                        )
                    }
                }
            } else {
                features = candidates.mapNotNull { candidate ->
                    MoveFeatures.of(fen, candidate.uci)?.let { candidate.uci to it }
                }.toMap()
                styleCandidates = candidates
            }
            val chosen = StyleMoveChooser.choose(
                candidates = styleCandidates,
                features = features,
                style = style,
                maxLossCp = styleWeights.maxLossCp,
                rng = rng,
            )
            if (chosen != null) {
                val best = styleCandidates.maxByOrNull { it.strength }
                val chosenCandidate = styleCandidates.firstOrNull { it.uci == chosen }
                return PickedMove(
                    move = chosen,
                    source = MoveSource.STYLE,
                    scoreLossCp = if (best != null && chosenCandidate != null) {
                        lossAgainstBest(best, chosenCandidate)
                    } else {
                        null
                    },
                    botScoreCp = best?.scoreCp,
                )
            }
        }
        return plainMove(engine, fen, settings)
    }

    /** The loss of [chosen] against [best], in centipawns. Null for mate scores or no score. */
    private fun lossAgainstBest(best: CandidateMove, chosen: CandidateMove): Int? {
        if (best.mateIn != null || chosen.mateIn != null) return null
        val bestCp = best.scoreCp ?: return null
        val chosenCp = chosen.scoreCp ?: return null
        return (bestCp - chosenCp).coerceAtLeast(0)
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
