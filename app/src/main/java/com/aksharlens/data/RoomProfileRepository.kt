package com.aksharlens.data

import androidx.room.withTransaction
import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.contracts.ProfileRepository
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.ReadingProfile
import com.aksharlens.core.contracts.ScreeningResult
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.db.AksharDatabase
import com.aksharlens.data.db.toEntity
import com.aksharlens.data.db.toProfile
import com.aksharlens.data.db.toResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Room-backed [ProfileRepository] (TASKS C3). Local only. Never logs the child's name. */
class RoomProfileRepository(private val db: AksharDatabase) : ProfileRepository {

    override fun observeChild(): Flow<ChildProfile?> =
        db.childDao().observe().map { it?.toProfile() }.distinctUntilChanged()

    override suspend fun saveChild(child: ChildProfile) {
        db.childDao().upsert(child.toEntity())
        DevLog.i(TAG, "child saved (age ${child.age})")
    }

    override suspend fun saveScreening(result: ScreeningResult) {
        db.screeningDao().insert(result.toEntity())
        DevLog.i(TAG, "quick check saved: ${result.flag} support=${result.supportAreas.size} strengths=${result.strengths.size}")
    }

    override fun observeLatestScreening(): Flow<ScreeningResult?> =
        db.screeningDao().observeLatest().map { it?.toResult() }.distinctUntilChanged()

    override suspend fun recordReadingEvent(event: ReadingEvent) {
        db.readingEventDao().insert(event.toEntity())
        DevLog.d(TAG, "reading event ${event.kind} '${event.word}'")
    }

    override fun observeProfile(): Flow<ReadingProfile?> = combine(
        observeChild(),
        observeLatestScreening(),
        db.readingEventDao().observeTopWords(ProfileAssembler.MAX_TRICKY_WORDS).map { rows -> rows.map { it.word } },
        db.readingEventDao().observeLastEventMs(),
    ) { child, latest, words, lastMs -> ProfileAssembler.assemble(child, latest, words, lastMs) }

    override suspend fun deleteScreeningsTakenAt(takenAtMs: Long) {
        val n = db.screeningDao().deleteTakenAt(takenAtMs)
        DevLog.i(TAG, "removed $n sample quick check row(s)")
    }

    override suspend fun deleteAll() {
        db.withTransaction {
            db.childDao().deleteAll()
            db.screeningDao().deleteAll()
            db.readingEventDao().deleteAll()
        }
        // Deleted rows can linger in the write-ahead log and free pages: fold the log back and
        // rebuild the file so nothing of the child is left on disk.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val w = db.openHelper.writableDatabase
                w.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
                w.execSQL("VACUUM")
                // VACUUM itself writes through the log: fold it back again so the -wal file ends empty.
                w.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
            }.onFailure { DevLog.w(TAG, "vacuum after delete failed: ${it.message}") }
        }
        DevLog.i(TAG, "all local data deleted")
    }

    private companion object { const val TAG = "data" }
}
