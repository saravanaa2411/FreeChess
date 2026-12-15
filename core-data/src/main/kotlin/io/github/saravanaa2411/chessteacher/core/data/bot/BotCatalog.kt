package io.github.saravanaa2411.chessteacher.core.data.bot

import android.content.Context

/** Loads the bot list from the app assets. */
object BotCatalog {

    /** Reads [BotParser.FILE_NAME] from the assets of [context]. */
    fun load(context: Context): List<Bot> {
        val json = context.assets.open(BotParser.FILE_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        return BotParser.parse(json)
    }
}
