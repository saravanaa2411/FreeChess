package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the bundled [ASSET_NAME] SQLite asset without changing it.
 *
 * Android cannot open an asset as a database file. The asset is copied to the app's private
 * database folder on first use, then opened with [SQLiteDatabase.OPEN_READONLY]. The copy is
 * only replaced when the bundled data version ([VERSION_ASSET_NAME]) changes, so a new
 * bundled database is picked up after an app update. [PuzzleDatabaseInstaller] does the copy
 * through a temp file, so a killed app never leaves a half file.
 *
 * The asset is made by `tools/make-puzzles.py`. The stored FEN is after the opponent's setup
 * move, and the stored moves start with the solver's move.
 */
class BundledPuzzleRepository(context: Context) : PuzzleRepository {

    private val appContext: Context = context.applicationContext

    private val database: SQLiteDatabase by lazy { openReadOnly() }

    private val themeIndex: ThemeIndex by lazy { loadThemeIndex() }

    override suspend fun count(): Int = withContext(Dispatchers.IO) {
        database.rawQuery("SELECT COUNT(*) FROM puzzles", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    override suspend fun puzzle(id: String): Puzzle? = withContext(Dispatchers.IO) {
        database.rawQuery(
            "SELECT $PUZZLE_COLUMNS FROM puzzles p WHERE p.id = ? LIMIT 1",
            arrayOf(id),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.toPuzzle() else null
        }
    }

    override suspend fun puzzleAt(index: Int): Puzzle? = withContext(Dispatchers.IO) {
        if (index < 0) return@withContext null
        database.rawQuery(
            "SELECT $PUZZLE_COLUMNS FROM puzzles p ORDER BY p.rating, p.num LIMIT 1 OFFSET ?",
            arrayOf(index.toString()),
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.toPuzzle() else null
        }
    }

    override suspend fun puzzlesByRating(
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int,
    ): List<Puzzle> = withContext(Dispatchers.IO) {
        require(limit > 0) { "limit must be positive" }
        require(offset >= 0) { "offset must not be negative" }
        database.rawQuery(
            "SELECT $PUZZLE_COLUMNS FROM puzzles p WHERE p.rating >= ? AND p.rating <= ? " +
                "ORDER BY p.rating, p.num LIMIT ? OFFSET ?",
            arrayOf(minRating.toString(), maxRating.toString(), limit.toString(), offset.toString()),
        ).use { cursor -> cursor.readAll() }
    }

    override suspend fun puzzlesByTheme(
        theme: String,
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int,
    ): List<Puzzle> = withContext(Dispatchers.IO) {
        require(limit > 0) { "limit must be positive" }
        require(offset >= 0) { "offset must not be negative" }
        val themeId = themeIndex.idsByName[theme] ?: return@withContext emptyList()
        database.rawQuery(
            "SELECT $PUZZLE_COLUMNS FROM puzzle_themes pt JOIN puzzles p ON p.num = pt.num " +
                "WHERE pt.theme_id = ? AND p.rating >= ? AND p.rating <= ? " +
                "ORDER BY p.rating, p.num LIMIT ? OFFSET ?",
            arrayOf(
                themeId.toString(),
                minRating.toString(),
                maxRating.toString(),
                limit.toString(),
                offset.toString(),
            ),
        ).use { cursor -> cursor.readAll() }
    }

    override suspend fun themeNames(): List<String> = withContext(Dispatchers.IO) {
        themeIndex.namesById.values.sorted()
    }

    private fun openReadOnly(): SQLiteDatabase {
        val target = appContext.getDatabasePath(DATABASE_NAME)
        val folder = target.parentFile ?: target
        val installer = PuzzleDatabaseInstaller(
            folder = folder,
            databaseName = DATABASE_NAME,
            openAsset = { appContext.assets.open(ASSET_NAME) },
            bundledVersion = {
                appContext.assets.open(VERSION_ASSET_NAME).bufferedReader().use { it.readText() }
            },
        )
        val file = installer.install()
        return SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    }

    private fun loadThemeIndex(): ThemeIndex {
        val namesById = LinkedHashMap<Int, String>()
        database.rawQuery("SELECT id, name FROM themes ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) {
                namesById[cursor.getInt(0)] = cursor.getString(1)
            }
        }
        return ThemeIndex(namesById, namesById.entries.associate { (id, name) -> name to id })
    }

    private fun Cursor.readAll(): List<Puzzle> {
        val result = ArrayList<Puzzle>(count)
        while (moveToNext()) result.add(toPuzzle())
        return result
    }

    private fun Cursor.toPuzzle(): Puzzle {
        val movesText = getString(getColumnIndexOrThrow("moves"))
        val themesText = getString(getColumnIndexOrThrow("theme_names")).orEmpty()
        return Puzzle(
            id = getString(getColumnIndexOrThrow("id")),
            fen = getString(getColumnIndexOrThrow("fen")),
            moves = if (movesText.isEmpty()) emptyList() else movesText.split(' '),
            rating = getInt(getColumnIndexOrThrow("rating")),
            ratingDeviation = getInt(getColumnIndexOrThrow("rating_deviation")),
            popularity = getInt(getColumnIndexOrThrow("popularity")),
            plays = getInt(getColumnIndexOrThrow("plays")),
            themes = if (themesText.isEmpty()) emptyList() else themesText.split(' ').sorted(),
            setupMove = getString(getColumnIndexOrThrow("setup_move"))?.takeIf { it.isNotBlank() },
        )
    }

    private class ThemeIndex(
        val namesById: Map<Int, String>,
        val idsByName: Map<String, Int>,
    )

    companion object {
        /** File name of the puzzle database in the app assets. */
        const val ASSET_NAME: String = "puzzles.db"

        /** File name of the read-only copy in the app's private database folder. */
        const val DATABASE_NAME: String = "puzzles-v1.db"

        /** Asset file that holds the bundled puzzle data version. */
        const val VERSION_ASSET_NAME: String = "puzzles.version"

        /** Puzzle columns plus its theme names, read through the compact theme table. */
        private const val PUZZLE_COLUMNS =
            "p.id, p.fen, p.moves, p.rating, p.rating_deviation, p.popularity, p.plays, " +
                "p.setup_move, " +
                "(SELECT group_concat(t.name, ' ') FROM puzzle_themes pt " +
                "JOIN themes t ON t.id = pt.theme_id WHERE pt.num = p.num) AS theme_names"
    }
}
