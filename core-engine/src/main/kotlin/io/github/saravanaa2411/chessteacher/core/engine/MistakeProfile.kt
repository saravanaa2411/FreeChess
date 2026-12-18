package io.github.saravanaa2411.chessteacher.core.engine

/**
 * How a weak bot makes beginner mistakes.
 *
 * [mistakeChance] is the chance per move to make a mistake. A mistake must lose between
 * [minLossCp] and [allowedLossCp] against the best line: the minimum makes the mistake
 * visible, the maximum keeps it plausible. [missMateInOneChance] is the chance to miss its
 * own mate in 1. [missFreeCaptureChance] is the chance to ignore a free capture.
 */
data class MistakeProfile(
    val level: Int,
    val mistakeChance: Double,
    val minLossCp: Int,
    val allowedLossCp: Int,
    val missMateInOneChance: Double,
    val missFreeCaptureChance: Double,
)

/**
 * The one table to tune when a weak bot feels too strong or too silly.
 *
 * Only levels 1 to 8 have a profile. A level without a profile plays as in P2.6.
 * Mercy: when the bot is more than [MERCY_MIN_ADVANTAGE_CP] ahead for [MERCY_MIN_STREAK]
 * bot moves, the mistake chance is multiplied by [MERCY_CHANCE_MULTIPLIER], so a child can
 * still win. It is off by default.
 */
object MistakeProfiles {

    /** The highest allowed loss of the table: only this tier may allow a mate in 1 now and then. */
    const val MAX_ALLOWED_LOSS_CP: Int = 400

    /** Below this score the bot fights on and makes no deliberate mistake. */
    const val NO_MISTAKE_BELOW_SCORE_CP: Int = -600

    /** The most lines the engine reports for a bot with a mistake profile. */
    const val MISTAKE_MULTI_PV: Int = 20

    /** The depth cap of the wider mistake search. Short, so the bot still moves fast. */
    const val MISTAKE_SEARCH_DEPTH: Int = 6

    /** A capture counts as a free piece when it gains this much over the next best line. */
    const val FREE_CAPTURE_MIN_GAIN_CP: Int = 150

    /** Chance to allow a mate in 1 against us, only for the top allowed-loss tier. */
    const val MATE_IN_ONE_ALLOW_CHANCE: Double = 0.10

    /** Mercy starts when the bot score is above this value, in centipawns. */
    const val MERCY_MIN_ADVANTAGE_CP: Int = 800

    /** Mercy starts after the bot was ahead for this many of its own moves. */
    const val MERCY_MIN_STREAK: Int = 3

    /** Mercy multiplies the mistake chance by this value. */
    const val MERCY_CHANCE_MULTIPLIER: Double = 1.7

    /** True when Kids mode turns mercy on. */
    const val MERCY_IN_KIDS_ENABLED: Boolean = true

    // Weights for the plausible-beginner choice of a mistake. All positive: a bigger weight
    // means the move is picked more often.
    const val MISTAKE_BASE_WEIGHT: Double = 1.0
    const val MISTAKE_QUIET_BONUS: Double = 1.0
    const val MISTAKE_HANGING_PIECE_BONUS: Double = 1.0
    const val MISTAKE_RETREAT_BONUS: Double = 0.5
    const val MISTAKE_CAPTURE_BONUS: Double = 0.2
    const val MISTAKE_CHECK_BONUS: Double = 0.2
    /** A quiet move when the best move was a capture: the bot misses a free capture. */
    const val MISTAKE_MISSED_CAPTURE_BONUS: Double = 0.8
    /** A quiet move when the best move gave check: the bot misses a threat. */
    const val MISTAKE_MISSED_THREAT_BONUS: Double = 0.8

    /**
     * The profile per level. Levels 9 and 10 have no profile on purpose.
     * The chance aims at about 1 visible mistake in 3 moves for level 1 and 1 in 12 for
     * level 8. A position without a move inside the loss band makes no mistake.
     */
    private val TABLE: Map<Int, MistakeProfile> = mapOf(
        1 to MistakeProfile(1, mistakeChance = 0.38, minLossCp = 150, allowedLossCp = 400, missMateInOneChance = 0.25, missFreeCaptureChance = 0.35),
        2 to MistakeProfile(2, mistakeChance = 0.32, minLossCp = 130, allowedLossCp = 350, missMateInOneChance = 0.20, missFreeCaptureChance = 0.30),
        3 to MistakeProfile(3, mistakeChance = 0.27, minLossCp = 110, allowedLossCp = 300, missMateInOneChance = 0.18, missFreeCaptureChance = 0.25),
        4 to MistakeProfile(4, mistakeChance = 0.23, minLossCp = 95, allowedLossCp = 260, missMateInOneChance = 0.12, missFreeCaptureChance = 0.20),
        5 to MistakeProfile(5, mistakeChance = 0.18, minLossCp = 80, allowedLossCp = 220, missMateInOneChance = 0.0, missFreeCaptureChance = 0.15),
        6 to MistakeProfile(6, mistakeChance = 0.15, minLossCp = 60, allowedLossCp = 180, missMateInOneChance = 0.0, missFreeCaptureChance = 0.0),
        7 to MistakeProfile(7, mistakeChance = 0.11, minLossCp = 50, allowedLossCp = 150, missMateInOneChance = 0.0, missFreeCaptureChance = 0.0),
        8 to MistakeProfile(8, mistakeChance = 0.085, minLossCp = 40, allowedLossCp = 120, missMateInOneChance = 0.0, missFreeCaptureChance = 0.0),
    )

    /** The profile of [level], or null for a strong bot that makes no deliberate mistakes. */
    fun forLevel(level: Int): MistakeProfile? = TABLE[level]

    /** The mistake chance with the mercy multiplier, capped at 1. */
    fun mercyChance(baseChance: Double): Double =
        (baseChance * MERCY_CHANCE_MULTIPLIER).coerceIn(0.0, 1.0)
}

/**
 * Counts how many of the bot's own moves in a row it was far ahead.
 *
 * The caller may keep one per game and pass it to [BotMovePicker] with mercy on.
 */
class MercyTracker {

    private var aheadMoves = 0

    /** How many bot moves in a row the bot was far ahead. */
    val aheadStreak: Int get() = aheadMoves

    /** True when the bot was far ahead for enough moves for mercy to start. */
    val isActive: Boolean get() = aheadMoves >= MistakeProfiles.MERCY_MIN_STREAK

    /** Records the bot score of one move, in centipawns, or null when unknown. */
    fun record(botScoreCp: Int?) {
        if (botScoreCp != null && botScoreCp > MistakeProfiles.MERCY_MIN_ADVANTAGE_CP) {
            aheadMoves++
        } else {
            aheadMoves = 0
        }
    }

    /** Starts again for a new game. */
    fun reset() {
        aheadMoves = 0
    }
}
