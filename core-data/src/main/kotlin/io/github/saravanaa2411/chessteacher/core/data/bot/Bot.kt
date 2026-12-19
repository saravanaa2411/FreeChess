package io.github.saravanaa2411.chessteacher.core.data.bot

/** The playing style of a bot. */
enum class BotStyle(val id: String) {
    AGGRESSIVE("aggressive"),
    DEFENSIVE("defensive"),
    BALANCED("balanced"),
    TACTICAL("tactical"),
    POSITIONAL("positional");

    companion object {
        fun fromId(id: String): BotStyle? = entries.firstOrNull { it.id == id }
    }
}

/**
 * One bot the player can choose.
 *
 * [avatar] is an avatar key from [BotAvatars]. [level] is the engine Level (1 to 20) that
 * gives the bot its strength. The approximate Elo label is not here: it lives in one table
 * in StrengthLabels, so no bot file and no screen keeps its own number. [openings] are the
 * opening lines the bot likes, in UCI moves from the start position. An empty list means the
 * bot data explicitly says it has no book.
 */
data class Bot(
    val id: String,
    val name: String,
    val avatar: String,
    val bio: String,
    val style: BotStyle,
    val level: Int,
    val openings: List<List<String>> = emptyList(),
)
