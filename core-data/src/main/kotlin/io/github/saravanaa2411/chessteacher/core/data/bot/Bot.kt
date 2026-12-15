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
 * [elo] is an approximate strength label, not a true rating. [level] is the engine Level
 * (1 to 20) that gives the bot its strength.
 */
data class Bot(
    val id: String,
    val name: String,
    val avatar: String,
    val bio: String,
    val style: BotStyle,
    val elo: Int,
    val level: Int,
)
