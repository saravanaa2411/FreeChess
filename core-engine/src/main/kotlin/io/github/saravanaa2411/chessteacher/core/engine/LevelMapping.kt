package io.github.saravanaa2411.chessteacher.core.engine

import kotlin.random.Random

/**
 * What one Level asks of the engine.
 *
 * A level is either limited by Elo, or weakened by Skill Level with a chance to take a
 * weaker move, or at full strength.
 */
data class LevelSettings(
    /** The level, 1 to 20. */
    val level: Int,
    /** The Elo this level aims at. Approximate only: it is a label, not a promise. */
    val approxElo: Int,
    /** Non-null: use UCI_LimitStrength with this Elo, already clamped to 1320-3190. */
    val eloLimit: Int?,
    /** Non-null: the engine Skill Level, 0 to 5, for the levels below the Elo limit. */
    val skillLevel: Int?,
    /** The top lines the engine reports. 3 to 5 for the weak levels, else 1. */
    val multiPv: Int,
    /** Chance to take a weaker line instead of the best one, from 0 to 1. */
    val weakMoveChance: Double,
    /** The time the engine may think, in milliseconds. */
    val moveTimeMs: Long,
) {

    /** True when the engine limits its own strength with UCI_LimitStrength. */
    val usesEloLimit: Boolean get() = eloLimit != null

    /** True when this level picks a weaker line from MultiPV now and then. */
    val picksWeakerMove: Boolean get() = skillLevel != null && multiPv > 1 && weakMoveChance > 0.0

    /** True when the engine plays with no strength limit. */
    val fullStrength: Boolean get() = eloLimit == null && skillLevel == null
}

/**
 * Turns a Level (1 to 20) into engine settings.
 *
 * Elo 1320 and above is within the engine's own strength limit, so those levels use
 * UCI_LimitStrength. Lower levels use a low Skill Level, a short search, and a chance to
 * pick a move that is not the best one. Level 20 plays at full strength.
 *
 * The tables below are the only numbers to change when a level feels too strong or too weak.
 */
object LevelMapping {

    const val MIN_LEVEL: Int = 1
    const val MAX_LEVEL: Int = 20

    /** The level the start dialog shows first. */
    const val DEFAULT_LEVEL: Int = 5

    /** The weakest level uses no naming tricks: the numbers come from the engine itself. */
    const val MIN_ELO: Int = EngineManager.MIN_ELO

    /** The strongest Elo the engine accepts. */
    const val MAX_ELO: Int = EngineManager.MAX_ELO

    /** The approximate Elo of each level, from level 1 to level 20. */
    private val ELO_BY_LEVEL = intArrayOf(
        600, 750, 900, 1000, 1100, 1200, 1260, 1320, 1400, 1500,
        1600, 1700, 1800, 1900, 2000, 2150, 2300, 2500, 2750, 3190,
    )

    /** Engine Skill Level for levels 1 to 7, the levels below the Elo limit. */
    private val SKILL_BY_LEVEL = intArrayOf(0, 1, 2, 2, 3, 4, 5)

    /** How many top lines the engine reports for levels 1 to 7. */
    private val MULTI_PV_BY_LEVEL = intArrayOf(5, 5, 5, 4, 4, 3, 3)

    /** Chance to take a weaker line instead of the best one, for levels 1 to 7. */
    private val WEAK_MOVE_CHANCE_BY_LEVEL = doubleArrayOf(0.65, 0.55, 0.45, 0.35, 0.25, 0.15, 0.08)

    /** Think time in milliseconds for levels 1 to 7. Short, so a weak move comes fast. */
    private val WEAK_MOVE_TIME_MS_BY_LEVEL = longArrayOf(120, 160, 200, 250, 300, 400, 500)

    /** Think time for the levels that limit their own strength with UCI_Elo. */
    const val LIMITED_MOVE_TIME_MS: Long = 800

    /** Think time for level 20. */
    const val FULL_STRENGTH_MOVE_TIME_MS: Long = 1500

    /** The settings for [level]. A level outside 1 to 20 is pulled into that range. */
    fun settingsFor(level: Int): LevelSettings {
        val clamped = level.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val elo = ELO_BY_LEVEL[clamped - 1]
        if (clamped == MAX_LEVEL) {
            return LevelSettings(
                level = clamped,
                approxElo = elo,
                eloLimit = null,
                skillLevel = null,
                multiPv = 1,
                weakMoveChance = 0.0,
                moveTimeMs = FULL_STRENGTH_MOVE_TIME_MS,
            )
        }
        if (elo >= MIN_ELO) {
            return LevelSettings(
                level = clamped,
                approxElo = elo,
                eloLimit = elo.coerceIn(MIN_ELO, MAX_ELO),
                skillLevel = null,
                multiPv = 1,
                weakMoveChance = 0.0,
                moveTimeMs = LIMITED_MOVE_TIME_MS,
            )
        }
        return LevelSettings(
            level = clamped,
            approxElo = elo,
            eloLimit = null,
            skillLevel = SKILL_BY_LEVEL[clamped - 1],
            multiPv = MULTI_PV_BY_LEVEL[clamped - 1],
            weakMoveChance = WEAK_MOVE_CHANCE_BY_LEVEL[clamped - 1],
            moveTimeMs = WEAK_MOVE_TIME_MS_BY_LEVEL[clamped - 1],
        )
    }

    /** A short text for the screen, for example "Level 5 (about 1100)". */
    fun label(level: Int): String {
        val settings = settingsFor(level)
        return if (settings.fullStrength) {
            "Level ${settings.level} (full strength)"
        } else {
            "Level ${settings.level} (about ${settings.approxElo})"
        }
    }

    /**
     * Picks the line to play, as an index into [candidateCount] lines from best to worst.
     *
     * Index 0 is the best line. The weak levels take a worse line now and then. A level
     * that does not pick weaker moves, or a position with one line, always gives 0.
     */
    fun pickCandidateIndex(
        settings: LevelSettings,
        candidateCount: Int,
        random: Random = Random.Default,
    ): Int {
        if (candidateCount <= 1 || !settings.picksWeakerMove) return 0
        if (random.nextDouble() >= settings.weakMoveChance) return 0
        val top = minOf(candidateCount, settings.multiPv)
        if (top <= 1) return 0
        return 1 + random.nextInt(top - 1)
    }
}
