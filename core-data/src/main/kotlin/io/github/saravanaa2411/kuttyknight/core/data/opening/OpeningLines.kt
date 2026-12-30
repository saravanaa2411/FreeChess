package io.github.saravanaa2411.kuttyknight.core.data.opening

import android.content.Context
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The opening trainer lines. The bundled one reads the asset off the main thread once. */
interface OpeningLineRepository {
    suspend fun lines(): List<OpeningLine>
}

/** A repository with no lines. Used as a default in tests and when no data is wired. */
object EmptyOpeningLineRepository : OpeningLineRepository {
    override suspend fun lines(): List<OpeningLine> = emptyList()
}

/**
 * The opening lines bundled in the app asset [ASSET_NAME].
 *
 * Each data line is `id<TAB>white|black<TAB>name<TAB>sentence<TAB>UCI moves`. Blank lines
 * and lines starting with `#` are skipped. The asset is read once on a background thread.
 */
class BundledOpeningLineRepository(context: Context) : OpeningLineRepository {

    private val appContext: Context = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var cached: List<OpeningLine>? = null

    override suspend fun lines(): List<OpeningLine> {
        cached?.let { return it }
        return mutex.withLock {
            cached?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                appContext.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { reader ->
                    OpeningLines.parse(reader.lineSequence())
                }
            }
            cached = loaded
            loaded
        }
    }

    companion object {
        const val ASSET_NAME: String = "opening_lines.tsv"
    }
}

/** Reads the opening line data file. Bad rows throw, so a broken asset fails a test. */
object OpeningLines {

    fun parse(lines: Sequence<String>): List<OpeningLine> {
        val result = ArrayList<OpeningLine>()
        val ids = HashSet<String>()
        for (raw in lines) {
            val line = raw.trimEnd('\r')
            if (line.isBlank() || line.startsWith("#")) continue
            val parts = line.split('\t')
            require(parts.size == 5) { "Bad opening line row: $line" }
            val id = parts[0].trim()
            val side = parts[1].trim().lowercase()
            val name = parts[2].trim()
            val sentence = parts[3].trim()
            val moves = parts[4].trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            require(id.isNotEmpty()) { "Opening line without an id: $line" }
            require(ids.add(id)) { "Duplicate opening line id: $id" }
            val color = when (side) {
                "white" -> Color.WHITE
                "black" -> Color.BLACK
                else -> throw IllegalArgumentException("Bad learner side in opening line $id: $side")
            }
            require(name.isNotEmpty()) { "Opening line $id has no name" }
            require(sentence.isNotEmpty()) { "Opening line $id has no sentence" }
            require(moves.isNotEmpty()) { "Opening line $id has no moves" }
            result += OpeningLine(
                id = id,
                learnerColor = color,
                name = name,
                sentence = sentence,
                moves = moves,
            )
        }
        return result
    }
}
