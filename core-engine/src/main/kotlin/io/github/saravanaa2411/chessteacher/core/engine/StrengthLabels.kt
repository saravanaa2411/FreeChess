package io.github.saravanaa2411.chessteacher.core.engine

/**
 * The one source of truth for approximate strength labels.
 *
 * Every bot and every plain Level gets its label here. Screens never compute or hard-code
 * their own number. A bot can show a different number from the plain Level with the same
 * strength, because bots add openings, style and mistakes. All numbers are approximate:
 * show them as a label, never as a true rating.
 */
object StrengthLabels {

    /** The approximate Elo of each bot, by bot id. The ids match bots.json. */
    private val BOT_ELO: Map<String, Int> = mapOf(
        "pip" to 400,
        "nora" to 700,
        "milo" to 900,
        "zara" to 1000,
        "toby" to 1100,
        "luna" to 1200,
        "bruno" to 1260,
        "ivy" to 1350,
        "oscar" to 1450,
        "hana" to 1550,
        "ravi" to 1650,
        "maya" to 1750,
        "felix" to 1850,
        "sofia" to 1950,
        "kai" to 2050,
        "amina" to 2200,
        "dante" to 2350,
        "celeste" to 2550,
        "viktor" to 2800,
        "titan" to 3000,
    )

    /** The approximate Elo of each plain Level, from level 1 to level 20. */
    private val LEVEL_ELO: IntArray = intArrayOf(
        600, 750, 900, 1000, 1100, 1200, 1260, 1320, 1400, 1500,
        1600, 1700, 1800, 1900, 2000, 2150, 2300, 2500, 2750, 3190,
    )

    /** All bot ids that have a label, for tests. */
    fun botIds(): Set<String> = BOT_ELO.keys

    /** The approximate Elo of [botId], or null when the id has no label. */
    fun botElo(botId: String): Int? = BOT_ELO[botId]

    /** The approximate Elo of plain [level], pulled into 1 to 20. */
    fun levelElo(level: Int): Int =
        LEVEL_ELO[level.coerceIn(LevelMapping.MIN_LEVEL, LevelMapping.MAX_LEVEL) - 1]

    /**
     * The one worded label of an approximate Elo, for example "about 400".
     * Always approximate, never a true rating.
     */
    fun label(approxElo: Int): String = "about $approxElo"
}
