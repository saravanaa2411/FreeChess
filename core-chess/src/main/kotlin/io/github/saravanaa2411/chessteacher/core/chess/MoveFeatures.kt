package io.github.saravanaa2411.chessteacher.core.chess

/**
 * Simple, fast features of one move. The style step of a bot uses them to prefer some
 * kinds of moves over others. Every feature is a plain true or false.
 */
data class MoveFeatures(
    val isCapture: Boolean = false,
    val givesCheck: Boolean = false,
    val isCastle: Boolean = false,
    val isPromotion: Boolean = false,
    val isPawnPush: Boolean = false,
    /** A knight or bishop that leaves its start square, without a capture or a check. */
    val isQuietDevelopingMove: Boolean = false,
    /** The piece ends closer (king distance) to the enemy king than it started. */
    val movesPieceTowardEnemyKing: Boolean = false,
    /** Our queen captures the enemy queen, or our queen moves where the enemy queen can take it. */
    val tradesQueens: Boolean = false,
    /** A piece other than a pawn or the king moves back toward its own back rank. */
    val retreatsPiece: Boolean = false,
) {
    companion object {
        /** The features of [move] in [state]. The move is expected to be legal. */
        fun of(state: GameState, move: Move): MoveFeatures {
            val piece = state.pieceAt(move.from)
                ?: return MoveFeatures()
            val target = state.pieceAt(move.to)
            val enemy = piece.color.opposite()
            val captured = target?.takeIf { it.color == enemy }
            val isPawn = piece.type == PieceType.PAWN
            val isEnPassant = isPawn && move.from.file != move.to.file && captured == null
            val isCapture = captured != null || isEnPassant
            val isCastle = piece.type == PieceType.KING && kotlin.math.abs(move.from.file - move.to.file) == 2
            val isPawnPush = isPawn && move.from.file == move.to.file
            val after = copyAndPlay(state, move)
            val givesCheck = after?.isCheck == true
            val enemyKing = state.kingSquare(enemy)
            val towardKing = if (enemyKing != null && piece.type != PieceType.KING) {
                distance(move.from, enemyKing) > distance(move.to, enemyKing)
            } else {
                false
            }
            return MoveFeatures(
                isCapture = isCapture,
                givesCheck = givesCheck,
                isCastle = isCastle,
                isPromotion = move.promotion != null,
                isPawnPush = isPawnPush,
                isQuietDevelopingMove = isQuietDeveloping(piece, move.from) && !isCapture && !givesCheck,
                movesPieceTowardEnemyKing = towardKing,
                tradesQueens = tradesQueens(piece, move, captured, after),
                retreatsPiece = retreats(piece, move),
            )
        }

        /** The features of a UCI move in [fen], or null when the FEN or the move is bad. */
        fun of(fen: String, uci: String): MoveFeatures? {
            val state = GameState.fromFen(fen) ?: return null
            val text = uci.trim().lowercase()
            if (text.length !in 4..5) return null
            val from = Square.of(text.substring(0, 2)) ?: return null
            val to = Square.of(text.substring(2, 4)) ?: return null
            val promotion = if (text.length == 5) PieceType.fromLetter(text[4]) ?: return null else null
            return of(state, Move(from, to, promotion))
        }

        private fun copyAndPlay(state: GameState, move: Move): GameState? {
            val after = GameState.fromFen(state.toFen()) ?: return null
            return if (after.makeMove(move).isPlayed) after else null
        }

        /** King distance on the board: the largest difference of file or rank. */
        private fun distance(a: Square, b: Square): Int =
            maxOf(kotlin.math.abs(a.file - b.file), kotlin.math.abs(a.rank - b.rank))

        private fun isQuietDeveloping(piece: Piece, from: Square): Boolean {
            val homeRank = if (piece.color == Color.WHITE) 0 else 7
            if (from.rank != homeRank) return false
            return when (piece.type) {
                PieceType.KNIGHT -> from.file == 1 || from.file == 6
                PieceType.BISHOP -> from.file == 2 || from.file == 5
                else -> false
            }
        }

        private fun retreats(piece: Piece, move: Move): Boolean {
            if (piece.type == PieceType.PAWN || piece.type == PieceType.KING) return false
            val forward = if (piece.color == Color.WHITE) 1 else -1
            return (move.to.rank - move.from.rank) * forward < 0
        }

        private fun tradesQueens(
            piece: Piece,
            move: Move,
            captured: Piece?,
            after: GameState?,
        ): Boolean {
            if (piece.type != PieceType.QUEEN) return false
            if (captured?.type == PieceType.QUEEN) return true
            if (after == null) return false
            // Our queen now stands where the enemy queen can take it.
            return after.legalMoves().any { reply ->
                reply.to == move.to && after.pieceAt(reply.from)?.type == PieceType.QUEEN
            }
        }
    }
}
