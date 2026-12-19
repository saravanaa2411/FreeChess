package io.github.saravanaa2411.chessteacher.core.data.bot

/**
 * The valid avatar keys of the bots. Each key is drawn as a simple original vector in code
 * by feature-play, so the app ships no avatar images and copies no art from another source.
 */
object BotAvatars {
    val keys: Set<String> = setOf(
        "chick",
        "bunny",
        "dog",
        "fox",
        "turtle",
        "owl",
        "bear",
        "frog",
        "panda",
        "bee",
        "tiger",
        "butterfly",
        "wolf",
        "swan",
        "dolphin",
        "eagle",
        "dragon",
        "unicorn",
        "lion",
        "robot",
    )

    fun exists(key: String): Boolean = key in keys
}
