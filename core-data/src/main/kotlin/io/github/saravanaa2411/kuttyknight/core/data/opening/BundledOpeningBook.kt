package io.github.saravanaa2411.kuttyknight.core.data.opening

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The opening names bundled in the app asset [ASSET_NAME], made by `tools/make-openings.py`
 * from the lichess-org/chess-openings dataset (CC0-1.0).
 *
 * Each line is `positionKey<TAB>ECO<TAB>name`. The asset is read once on a background thread
 * on the first lookup, never on the main thread and never as PGN at startup. After that the
 * lookup is a simple map read.
 */
class BundledOpeningBook(context: Context) : OpeningBook {

    private val appContext: Context = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var entries: Map<String, Opening>? = null

    override suspend fun lookup(positionKey: String): Opening? = load()[positionKey]

    private suspend fun load(): Map<String, Opening> {
        entries?.let { return it }
        return mutex.withLock {
            entries?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                appContext.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { reader ->
                    parse(reader.lineSequence())
                }
            }
            entries = loaded
            loaded
        }
    }

    companion object {
        const val ASSET_NAME: String = "openings.txt"

        /** Parses asset lines. Blank lines and lines starting with `#` are skipped. */
        fun parse(lines: Sequence<String>): Map<String, Opening> {
            val result = HashMap<String, Opening>(4096)
            for (line in lines) {
                if (line.isBlank() || line.startsWith("#")) continue
                val parts = line.trimEnd('\r').split('\t')
                if (parts.size != 3) continue
                val key = parts[0]
                val eco = parts[1]
                val name = parts[2]
                if (key.isBlank() || eco.isBlank() || name.isBlank()) continue
                result[key] = Opening(eco = eco, name = name)
            }
            return result
        }
    }
}
