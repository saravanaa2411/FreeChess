package io.github.saravanaa2411.chessteacher.core.chess

/** The kind of a piece. [sanLetter] is the letter used in chess notation. */
enum class PieceType(val sanLetter: String) {
    KING("K"),
    QUEEN("Q"),
    ROOK("R"),
    BISHOP("B"),
    KNIGHT("N"),
    PAWN("");

    companion object {
        /** Returns the piece type for a letter such as `q`, or null when the letter is unknown. */
        fun fromLetter(letter: Char): PieceType? = when (letter.lowercaseChar()) {
            'k' -> KING
            'q' -> QUEEN
            'r' -> ROOK
            'b' -> BISHOP
            'n' -> KNIGHT
            'p' -> PAWN
            else -> null
        }
    }
}

/** A piece with its color and type, for example the white knight. */
data class Piece(val color: Color, val type: PieceType)
