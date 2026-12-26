package io.github.saravanaa2411.kuttyknight.core.data.game

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The [GameRepository] on top of Room.
 *
 * [clock] gives the save time, so a test can use fixed times. Saves are not queued here: the
 * caller must not run two saves of the same game at once (the play screen chains them).
 */
class RoomGameRepository(
    private val dao: SavedGameDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : GameRepository {

    override suspend fun save(id: Long?, record: GameRecord): Long {
        val entity = SavedGameEntity(
            id = id ?: 0,
            startedAt = record.startedAt,
            updatedAt = clock(),
            pgn = record.pgn,
            fen = record.fen,
            humanColor = SavedGameMapper.colorToStored(record.humanColor),
            level = record.level,
            result = record.outcome.stored,
            title = record.title,
            botId = record.botId,
            imported = record.imported,
        )
        // An imported game never replaces the unfinished game.
        if (id == null) return if (record.imported) dao.insert(entity) else dao.startNew(entity)
        dao.update(entity)
        return id
    }

    override suspend fun importGame(record: GameRecord): Long = dao.insert(
        SavedGameEntity(
            id = 0,
            startedAt = record.startedAt,
            updatedAt = clock(),
            pgn = record.pgn,
            fen = record.fen,
            humanColor = SavedGameMapper.colorToStored(record.humanColor),
            level = record.level,
            result = record.outcome.stored,
            title = record.title,
            botId = record.botId,
            imported = true,
        ),
    )

    override suspend fun discard(id: Long) {
        dao.delete(id)
    }

    override suspend fun unfinished(): SavedGame? =
        dao.unfinished()?.let(SavedGameMapper::toSavedGame)

    override fun observeGames(): Flow<List<SavedGame>> =
        dao.observeAll().map { rows -> rows.mapNotNull(SavedGameMapper::toSavedGame) }

    override suspend fun game(id: Long): SavedGame? = dao.byId(id)?.let(SavedGameMapper::toSavedGame)

    override suspend fun delete(id: Long) {
        dao.delete(id)
    }

    override suspend fun abandonUnfinished() {
        dao.abandonUnfinished()
    }
}
