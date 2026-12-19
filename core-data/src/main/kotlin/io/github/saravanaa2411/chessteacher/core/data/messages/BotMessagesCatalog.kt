package io.github.saravanaa2411.chessteacher.core.data.messages

import android.content.Context
import android.util.Log

/** Loads the bot messages from the app assets. Bad entries are logged, never thrown. */
object BotMessagesCatalog {

    private const val TAG = "BotMessages"

    /** Reads [BotMessagesParser.FILE_NAME] and logs every problem with the file. */
    fun load(context: Context, knownBotIds: Set<String>): BotMessages {
        val json = try {
            context.assets.open(BotMessagesParser.FILE_NAME)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        } catch (error: Exception) {
            Log.w(TAG, "Could not read ${BotMessagesParser.FILE_NAME}", error)
            return BotMessages(0, emptyMap(), emptyMap())
        }
        val result = BotMessagesParser.parse(json, knownBotIds)
        for (problem in result.errors) Log.w(TAG, problem)
        return result.messages
    }
}
