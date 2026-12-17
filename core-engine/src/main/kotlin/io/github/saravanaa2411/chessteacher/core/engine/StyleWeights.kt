package io.github.saravanaa2411.chessteacher.core.engine

/**
 * The playing styles of the bots. The ids match the "style" field of bots.json.
 * Tactical is the "tricky" style of the spec, and positional is the "solid" style.
 */
enum class PlayStyle(val id: String) {
    AGGRESSIVE("aggressive"),
    DEFENSIVE("defensive"),
    BALANCED("balanced"),
    TACTICAL("tactical"),
    POSITIONAL("positional");

    companion object {
        fun fromId(id: String): PlayStyle? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The style step of a bot: one weight per move feature, in centipawn-like points.
 *
 * How to tune:
 * - [maxLossCp] is the most a bot may lose against the best line. Keep it at 0 for Balanced
 *   and at 50 or less for the stronger bots. P2.7 can pass a larger value for weak bots.
 * - A feature weight is added to the engine score of a line (the loss against the best line
 *   is the base). Bigger positive means the style likes that feature more. Zero means no
 *   opinion. The engine score is never changed: a line outside [maxLossCp] is dropped.
 * - [tradeQueensWhenBehind] replaces [tradeQueens] when the best score is below zero, so
 *   Defensive can avoid queen trades while ahead and allow them while behind.
 * - [RANDOM_PICK_GAP] is how close the top two lines must be in style score before the
 *   chooser may pick the second one at random. A larger gap means the best line is taken.
 */
data class StyleWeights(
    val maxLossCp: Int,
    val capture: Double = 0.0,
    val check: Double = 0.0,
    val castle: Double = 0.0,
    val promotion: Double = 0.0,
    val pawnPush: Double = 0.0,
    val quietDevelopment: Double = 0.0,
    val towardKing: Double = 0.0,
    val tradeQueens: Double = 0.0,
    val tradeQueensWhenBehind: Double = 0.0,
    val retreat: Double = 0.0,
) {
    /** True when this style has no opinion at all and always plays the best line. */
    val isNeutral: Boolean
        get() = capture == 0.0 && check == 0.0 && castle == 0.0 && promotion == 0.0 &&
            pawnPush == 0.0 && quietDevelopment == 0.0 && towardKing == 0.0 &&
            tradeQueens == 0.0 && tradeQueensWhenBehind == 0.0 && retreat == 0.0
}

object StyleWeightsTable {

    /** The top two lines must be within this style score before a random pick happens. */
    const val RANDOM_PICK_GAP: Double = 10.0

    /** The one table to change when a style feels wrong. */
    private val TABLE: Map<PlayStyle, StyleWeights> = mapOf(
        // Aggressive: hunts captures, checks and the enemy king.
        PlayStyle.AGGRESSIVE to StyleWeights(
            maxLossCp = 30,
            capture = 18.0,
            check = 14.0,
            castle = 2.0,
            promotion = 15.0,
            pawnPush = 5.0,
            quietDevelopment = 3.0,
            towardKing = 16.0,
            tradeQueens = -3.0,
            tradeQueensWhenBehind = 0.0,
            retreat = -6.0,
        ),
        // Defensive: castles, develops quietly, pulls back, and keeps the queens when ahead.
        PlayStyle.DEFENSIVE to StyleWeights(
            maxLossCp = 25,
            capture = 2.0,
            check = -2.0,
            castle = 16.0,
            promotion = 8.0,
            pawnPush = 0.0,
            quietDevelopment = 14.0,
            towardKing = -4.0,
            tradeQueens = -14.0,
            tradeQueensWhenBehind = 12.0,
            retreat = 10.0,
        ),
        // Balanced: no style score at all. Plays the best line, as before.
        PlayStyle.BALANCED to StyleWeights(maxLossCp = 0),
        // Tactical ("tricky"): checks and captures, a little push toward the king.
        PlayStyle.TACTICAL to StyleWeights(
            maxLossCp = 30,
            capture = 14.0,
            check = 18.0,
            castle = 0.0,
            promotion = 10.0,
            pawnPush = 2.0,
            quietDevelopment = 2.0,
            towardKing = 10.0,
            tradeQueens = 0.0,
            tradeQueensWhenBehind = 0.0,
            retreat = -2.0,
        ),
        // Positional ("solid"): development and castling, no risks.
        PlayStyle.POSITIONAL to StyleWeights(
            maxLossCp = 20,
            capture = 4.0,
            check = 3.0,
            castle = 12.0,
            promotion = 8.0,
            pawnPush = 5.0,
            quietDevelopment = 16.0,
            towardKing = 2.0,
            tradeQueens = -2.0,
            tradeQueensWhenBehind = 2.0,
            retreat = 2.0,
        ),
    )

    fun forStyle(style: PlayStyle): StyleWeights = TABLE.getValue(style)
}
