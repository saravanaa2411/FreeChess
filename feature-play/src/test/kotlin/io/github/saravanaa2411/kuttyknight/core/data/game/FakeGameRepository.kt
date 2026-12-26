package io.github.saravanaa2411.kuttyknight.core.data.game

import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A [GameRepository] in memory, for tests. It keeps the same rules as the Room one: one
 * unfinished game at a time, newest first, and unreadable games left out.
 *
 * [saveFailures] makes the next saves fail, to test the message on the screen.
 */
class FakeGameRepository(private val clock: () -> Long = { 1_000L }) : GameRepository {

    private data class Row(val id: Long, val updatedAt: Long, val record: GameRecord)

    private val rows = linkedMapOf<Long, Row>()
    private var nextId = 1L
    private val lock = Any()
    private val state = MutableStateFlow<List<SavedGame>>(emptyList())

    /** The number of saves that reached the repository. */
    var saveCount: Int = 0
        private set

    /** The number of saves that must fail before one works again. */
    var saveFailures: Int = 0

    /** When true, reading the games fails. */
    var readFails: Boolean = false

    /** When set, saves wait for this gate before they run. For tests of slow saves. */
    var saveGate: CountDownLatch? = null

    /** The number of saves that reached the repository, also the ones that wait at the gate. */
    @Volatile
    var saveStarted: Int = 0
        private set

    override suspend fun save(id: Long?, record: GameRecord): Long {
        saveStarted++
        saveGate?.await()
        return saveNow(id, record)
    }

    private fun saveNow(id: Long?, record: GameRecord): Long = synchronized(lock) {
        saveCount++
        if (saveFailures > 0) {
            saveFailures--
            throw IllegalStateException("The test repository cannot save.")
        }
        val now = clock()
        if (id != null) {
            rows[id] = Row(id, now, record)
            publish()
            return@synchronized id
        }
        if (record.imported) {
            val newId = nextId++
            rows[newId] = Row(newId, now, record)
            publish()
            return@synchronized newId
        }
        val abandoned = rows.values.map { row ->
            if (row.record.outcome == GameOutcome.ONGOING) {
                row.copy(record = row.record.copy(outcome = GameOutcome.ABANDONED))
            } else {
                row
            }
        }
        rows.clear()
        for (row in abandoned) rows[row.id] = row
        val newId = nextId++
        rows[newId] = Row(newId, now, record)
        publish()
        newId
    }

    override suspend fun importGame(record: GameRecord): Long = synchronized(lock) {
        saveCount++
        val newId = nextId++
        rows[newId] = Row(newId, clock(), record.copy(imported = true))
        publish()
        newId
    }

    override suspend fun discard(id: Long) {
        delete(id)
    }

    override suspend fun unfinished(): SavedGame? {
        if (readFails) throw IllegalStateException("The test repository cannot read.")
        return games().firstOrNull { it.outcome == GameOutcome.ONGOING }
    }

    override fun observeGames(): Flow<List<SavedGame>> =
        if (readFails) throw IllegalStateException("The test repository cannot read.") else state.asStateFlow()

    override suspend fun game(id: Long): SavedGame? = games().firstOrNull { it.id == id }

    override suspend fun delete(id: Long) {
        synchronized(lock) {
            rows.remove(id)
            publish()
        }
    }

    override suspend fun abandonUnfinished() {
        synchronized(lock) {
            for ((key, row) in rows.toList()) {
                if (row.record.outcome == GameOutcome.ONGOING) {
                    rows[key] = row.copy(record = row.record.copy(outcome = GameOutcome.ABANDONED))
                }
            }
            publish()
        }
    }

    /** The games now, newest first, as the screens see them. */
    suspend fun games(): List<SavedGame> = synchronized(lock) {
        rows.values
            .sortedWith(compareByDescending<Row> { it.record.startedAt }.thenByDescending { it.id })
            .mapNotNull { toSavedGame(it) }
    }

    private fun toSavedGame(row: Row): SavedGame? {
        val moves = GameState.fromPgn(row.record.pgn) ?: return null
        val headers = moves.pgnHeaders
        return SavedGame(
            id = row.id,
            startedAt = row.record.startedAt,
            updatedAt = row.updatedAt,
            pgn = row.record.pgn,
            fen = row.record.fen,
            humanColor = row.record.humanColor,
            level = row.record.level,
            outcome = row.record.outcome,
            title = row.record.title,
            moveCount = moves.uciHistory.size,
            botId = row.record.botId,
            imported = row.record.imported,
            whiteName = playerName(headers["White"]),
            blackName = playerName(headers["Black"]),
        )
    }

    private fun playerName(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "?" }

    private fun publish() {
        synchronized(lock) {
            state.value = rows.values
                .sortedWith(compareByDescending<Row> { it.record.startedAt }.thenByDescending { it.id })
                .mapNotNull { toSavedGame(it) }
        }
    }
}
