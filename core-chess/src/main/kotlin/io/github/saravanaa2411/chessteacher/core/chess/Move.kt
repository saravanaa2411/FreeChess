package io.github.saravanaa2411.chessteacher.core.chess

/**
 * A move from [from] to [to]. [promotion] is set only for a pawn that reaches the last rank.
 *
 * Castling is the king move of two squares, for example `e1g1`.
 */
data class Move(
    val from: Square,
    val to: Square,
    val promotion: PieceType? = null,
) {
    /** The move as UCI text, for example `e2e4` or `a7a8q`. */
    fun toUci(): String = buildString {
        append(from.name)
        append(to.name)
        val promoted = promotion
        if (promoted != null && promoted != PieceType.PAWN) {
            append(promoted.sanLetter.lowercase())
        }
    }

    override fun toString(): String = toUci()
}
