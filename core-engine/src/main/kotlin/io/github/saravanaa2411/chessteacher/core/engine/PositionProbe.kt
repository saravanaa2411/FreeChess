package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState

/** What the analysis must do for a position, before the engine runs. */
internal sealed interface PositionProbe {
    data object BadFen : PositionProbe
    data class Terminal(val flag: PositionFlag) : PositionProbe
    data class Forced(val move: String) : PositionProbe
    data class Search(val whiteToMove: Boolean) : PositionProbe
}

/** Reads [fen] with the chess rules. "startpos" means the start position. */
internal fun probePosition(fen: String): PositionProbe {
    val text = fen.trim().let { if (it == "startpos") GameState.START_FEN else it }
    val state = GameState.fromFen(text) ?: return PositionProbe.BadFen
    val moves = state.legalMoves()
    return when {
        moves.isEmpty() -> PositionProbe.Terminal(
            if (state.isCheck) PositionFlag.MATED else PositionFlag.STALEMATE,
        )

        moves.size == 1 -> PositionProbe.Forced(moves.single().toUci())
        else -> PositionProbe.Search(state.sideToMove == Color.WHITE)
    }
}
