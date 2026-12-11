package io.github.saravanaa2411.chessteacher.core.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece as LibPiece
import com.github.bhlangonijr.chesslib.PieceType as LibPieceType
import com.github.bhlangonijr.chesslib.Square as LibSquare
import com.github.bhlangonijr.chesslib.move.Move as LibMove
import kotlin.math.abs

/** Writes the Short Algebraic Notation (SAN) of a move. */
internal object SanWriter {

    /** The SAN text without the check or mate mark, for example `Nbd2`, `exd5` or `a8=Q`. */
    fun coreSan(board: Board, move: LibMove, legalMoves: List<LibMove>): String {
        val piece = board.getPiece(move.from)
        val type = piece.pieceType

        if (type == LibPieceType.KING && abs(move.to.file.ordinal - move.from.file.ordinal) >= 2) {
            return if (move.to.file.ordinal > move.from.file.ordinal) "O-O" else "O-O-O"
        }

        val san = StringBuilder()
        if (type != LibPieceType.PAWN) san.append(letterOf(type))

        if (type != LibPieceType.PAWN && type != LibPieceType.KING) {
            val others = legalMoves.filter {
                it !== move && it.to == move.to && it.from != move.from &&
                    board.getPiece(it.from).pieceType == type
            }
            if (others.isNotEmpty()) {
                val sameFile = others.any { it.from.file == move.from.file }
                val sameRank = others.any { it.from.rank == move.from.rank }
                when {
                    !sameFile -> san.append(fileLetter(move.from))
                    !sameRank -> san.append(move.from.rank.ordinal + 1)
                    else -> {
                        san.append(fileLetter(move.from))
                        san.append(move.from.rank.ordinal + 1)
                    }
                }
            }
        }

        val capture = board.getPiece(move.to) != LibPiece.NONE ||
            (type == LibPieceType.PAWN && move.from.file != move.to.file)
        if (capture) {
            if (type == LibPieceType.PAWN) san.append(fileLetter(move.from))
            san.append('x')
        }

        san.append(move.to.name.lowercase())

        if (move.promotion != LibPiece.NONE) {
            san.append('=')
            san.append(letterOf(move.promotion.pieceType))
        }
        return san.toString()
    }

    /** Returns `#` for checkmate, `+` for check, and an empty string otherwise. */
    fun suffix(board: Board): String = when {
        !board.isKingAttacked() -> ""
        board.legalMoves().isEmpty() -> "#"
        else -> "+"
    }

    fun letterOf(type: LibPieceType): String = when (type) {
        LibPieceType.KING -> "K"
        LibPieceType.QUEEN -> "Q"
        LibPieceType.ROOK -> "R"
        LibPieceType.BISHOP -> "B"
        LibPieceType.KNIGHT -> "N"
        else -> ""
    }

    private fun fileLetter(square: LibSquare): Char = 'a' + square.file.ordinal
}
