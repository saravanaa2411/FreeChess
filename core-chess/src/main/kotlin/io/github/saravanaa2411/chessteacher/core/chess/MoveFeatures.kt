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
    /** After this move the opponent can mate in 1. Only computed with tactics on. */
    val allowsMateInOne: Boolean = false,
    /** Our queen can be taken after this move without winning the enemy queen. Tactics only. */
    val hangsQueen: Boolean = false,
    /** After this move the opponent can win one of our pieces worth a minor piece or more. Tactics only. */
    val leavesHangingPiece: Boolean = false,
) {
    companion object {
        /**
         * The features of [move] in [state]. The move is expected to be legal.
         *
         * With [withTactics] true the slow tactical flags (mate in 1, hanging queen, hanging
         * piece) are filled too. They look one move deeper, so use them only for a few moves.
         */
        fun of(state: GameState, move: Move, withTactics: Boolean = false): MoveFeatures {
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
            val tactics = if (withTactics && after != null) {
                Tactics(
                    allowsMateInOne = allowsMateInOne(after),
                    hangsQueen = hangsQueen(piece, move, captured, after),
                    leavesHangingPiece = leavesHangingPiece(after),
                )
            } else {
                null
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
                allowsMateInOne = tactics?.allowsMateInOne ?: false,
                hangsQueen = tactics?.hangsQueen ?: false,
                leavesHangingPiece = tactics?.leavesHangingPiece ?: false,
            )
        }

        /**
         * The features of a UCI move in [fen], or null when the FEN or the move is bad.
         * See [of] for [withTactics].
         */
        fun of(fen: String, uci: String, withTactics: Boolean = false): MoveFeatures? {
            val state = GameState.fromFen(fen) ?: return null
            val text = uci.trim().lowercase()
            if (text.length !in 4..5) return null
            val from = Square.of(text.substring(0, 2)) ?: return null
            val to = Square.of(text.substring(2, 4)) ?: return null
            val promotion = if (text.length == 5) PieceType.fromLetter(text[4]) ?: return null else null
            return of(state, Move(from, to, promotion), withTactics)
        }

        private data class Tactics(
            val allowsMateInOne: Boolean,
            val hangsQueen: Boolean,
            val leavesHangingPiece: Boolean,
        )

        private fun allowsMateInOne(after: GameState): Boolean =
            after.legalMoves().any { reply ->
                val next = copyAndPlay(after, reply) ?: return@any false
                next.isCheck && next.legalMoves().isEmpty()
            }

        private fun hangsQueen(
            piece: Piece,
            move: Move,
            captured: Piece?,
            after: GameState,
        ): Boolean {
            if (piece.type != PieceType.QUEEN) return false
            if (captured?.type == PieceType.QUEEN) return false
            return after.legalMoves().any { reply -> reply.to == move.to }
        }

        private fun leavesHangingPiece(after: GameState): Boolean {
            val opponent = after.sideToMove
            for (reply in after.legalMoves()) {
                val target = after.pieceAt(reply.to) ?: continue
                if (target.color == opponent) continue
                val capturedValue = valueOf(target.type)
                if (capturedValue < 3) continue
                val attacker = after.pieceAt(reply.from) ?: continue
                val attackerValue = valueOf(attacker.type)
                if (capturedValue > attackerValue) return true
                val next = copyAndPlay(after, reply) ?: continue
                val canRecapture = next.legalMoves().any { it.to == reply.to }
                if (!canRecapture) return true
            }
            return false
        }

        private fun valueOf(type: PieceType): Int = when (type) {
            PieceType.PAWN -> 1
            PieceType.KNIGHT, PieceType.BISHOP -> 3
            PieceType.ROOK -> 5
            PieceType.QUEEN -> 9
            PieceType.KING -> 0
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
