package io.github.saravanaa2411.kuttyknight.core.data.mistake

import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult

/**
 * The [MistakeRepository] on top of Room. [clock] gives the time in milliseconds, for tests
 * with a fake clock. Days are counted in UTC from 1970.
 */
class RoomMistakeRepository(
    private val dao: MistakePuzzleDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : MistakeRepository {

    override suspend fun today(): Long = dayOf(clock())

    override suspend fun syncCandidates(): Int {
        var added = 0
        for (game in dao.sourceGames()) {
            val humanColor = game.humanColor?.trim()?.lowercase()
            val humanIsWhite = when (humanColor) {
                "white" -> true
                "black" -> false
                else -> continue
            }
            val speed = deepestSpeed(dao.reviewSpeeds(game.id)) ?: continue
            for (ply in dao.mistakePlies(game.id, speed)) {
                if (ply.label != "mistake" && ply.label != "blunder") continue
                // Ply 1 is White's first move, ply 2 is Black's first move.
                val myTurn = if (humanIsWhite) ply.ply % 2 == 1 else ply.ply % 2 == 0
                if (!myTurn) continue
                val state = GameState.fromFen(ply.fen) ?: continue
                val id = state.positionKey()
                if (dao.puzzle(id) != null) continue
                val played = state.makeMoveUci(ply.playedMove) as? MoveResult.Played ?: continue
                if (state.legalMoves().size <= 1) continue
                dao.upsertPuzzle(
                    MistakePuzzleEntity(
                        id = id,
                        gameId = game.id,
                        ply = ply.ply,
                        fen = ply.fen,
                        playedMove = played.move.toUci(),
                        playedSan = played.san,
                        bestMove = null,
                        acceptedMoves = "",
                        checkState = MistakeCheckState.PENDING.stored,
                    ),
                )
                added++
            }
        }
        return added
    }

    override suspend fun all(): List<MistakePuzzle> = dao.all().map { it.toModel() }

    override suspend fun pending(): List<MistakePuzzle> =
        dao.byState(MistakeCheckState.PENDING.stored).map { it.toModel() }

    override suspend fun accepted(): List<MistakePuzzle> =
        dao.byState(MistakeCheckState.ACCEPTED.stored).map { it.toModel() }

    override suspend fun saveAccepted(id: String, acceptedMoves: List<String>, bestMove: String) {
        val old = dao.puzzle(id) ?: return
        dao.upsertPuzzle(
            old.copy(
                bestMove = bestMove,
                acceptedMoves = acceptedMoves.joinToString(","),
                checkState = MistakeCheckState.ACCEPTED.stored,
            ),
        )
    }

    override suspend fun saveSkipped(id: String) {
        val old = dao.puzzle(id) ?: return
        dao.upsertPuzzle(old.copy(checkState = MistakeCheckState.SKIPPED.stored))
    }

    override suspend fun progress(mistakeId: String): MistakeProgress? =
        dao.progress(mistakeId)?.toModel()

    override suspend fun allProgress(): List<MistakeProgress> = dao.allProgress().map { it.toModel() }

    override suspend fun record(mistakeId: String, solved: Boolean): MistakeProgress {
        val existing = dao.progress(mistakeId)?.toModel()
        val updated = MistakeSchedule.record(existing, mistakeId, solved, today())
        dao.upsertProgress(updated.toEntity())
        return updated
    }

    /** Deepest saved review speed: deep, else normal, else quick. */
    private fun deepestSpeed(speeds: List<String>): String? =
        speeds.maxByOrNull { speed ->
            when (speed) {
                "deep" -> 3
                "normal" -> 2
                "quick" -> 1
                else -> 0
            }
        }?.takeIf { rank(it) > 0 }

    private fun rank(speed: String): Int = when (speed) {
        "deep" -> 3
        "normal" -> 2
        "quick" -> 1
        else -> 0
    }

    companion object {
        const val MILLIS_PER_DAY: Long = 86_400_000L

        /** The UTC day number of [millis]. */
        fun dayOf(millis: Long): Long = Math.floorDiv(millis, MILLIS_PER_DAY)
    }
}

private fun MistakePuzzleEntity.toModel(): MistakePuzzle = MistakePuzzle(
    id = id,
    gameId = gameId,
    ply = ply,
    fen = fen,
    playedMove = playedMove,
    playedSan = playedSan,
    bestMove = bestMove,
    acceptedMoves = acceptedMoves.split(',').map { it.trim() }.filter { it.isNotEmpty() },
    checkState = MistakeCheckState.fromStored(checkState) ?: MistakeCheckState.PENDING,
)

private fun MistakeProgressEntity.toModel(): MistakeProgress = MistakeProgress(
    mistakeId = mistakeId,
    stage = stage,
    dueDay = dueDay,
    lastDay = lastDay,
    solvedCount = solvedCount,
    missedCount = missedCount,
)

private fun MistakeProgress.toEntity(): MistakeProgressEntity = MistakeProgressEntity(
    mistakeId = mistakeId,
    stage = stage,
    dueDay = dueDay,
    lastDay = lastDay,
    solvedCount = solvedCount,
    missedCount = missedCount,
)
