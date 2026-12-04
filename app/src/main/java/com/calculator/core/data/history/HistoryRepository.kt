package com.calculator.core.data.history

import com.calculator.core.data.db.HistoryDao
import com.calculator.core.data.db.HistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mediates between the Room DAO and the rest of the app.
 *
 * Features use only [HistoryEntry]; [HistoryEntity] is the Room row and
 * by convention stays inside core/data (it is public only because Hilt
 * and Room code in this single module need to see it).
 */
interface HistoryRepository {
    /** Newest first; replays the latest list to every new subscriber. */
    fun observe(): Flow<List<HistoryEntry>>

    /**
     * Record a new calculation. The repository assigns the timestamp and
     * keeps only the newest [RoomHistoryRepository.MAX_ENTRIES] entries.
     */
    suspend fun add(expression: String, result: String, type: HistoryEntry.Type)

    /** Delete a single entry by id. */
    suspend fun delete(id: Long)

    /** Wipe all history. */
    suspend fun clearAll()
}

/**
 * [HistoryRepository] backed by the Room `history` table. It keeps only
 * the newest rows and stamps each new row with the time from its clock.
 */
@Singleton
class RoomHistoryRepository
    @Inject
    constructor(
        private val dao: HistoryDao,
        private val clock: Clock,
    ) : HistoryRepository {
        override fun observe(): Flow<List<HistoryEntry>> =
            dao.observeAll().map { rows -> rows.map { it.toEntry() } }

        override suspend fun add(expression: String, result: String, type: HistoryEntry.Type) {
            dao.insertKeepingNewest(
                HistoryEntity(
                    expression = expression,
                    result = result,
                    timestampUtc = clock.millis(),
                    type =
                        when (type) {
                            HistoryEntry.Type.Basic -> HistoryEntity.TYPE_BASIC
                            HistoryEntry.Type.Scientific -> HistoryEntity.TYPE_SCIENTIFIC
                        },
                ),
                keep = MAX_ENTRIES,
            )
        }

        override suspend fun delete(id: Long) = dao.deleteById(id)

        override suspend fun clearAll() = dao.clearAll()

        private fun HistoryEntity.toEntry(): HistoryEntry =
            HistoryEntry(
                id = id,
                expression = expression,
                result = result,
                timestampUtc = timestampUtc,
                type =
                    when (type) {
                        HistoryEntity.TYPE_SCIENTIFIC -> HistoryEntry.Type.Scientific
                        else -> HistoryEntry.Type.Basic
                    },
            )

        companion object {
            /** History keeps this many newest entries; older ones are removed on insert. */
            const val MAX_ENTRIES = 1000
        }
    }
