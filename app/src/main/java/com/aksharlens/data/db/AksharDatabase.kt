package com.aksharlens.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/*
 * Local-only storage (TASKS C3). The DB file never leaves the phone
 * (android:allowBackup="false" in the manifest, no network permission).
 * Lists are stored as short delimited text so we need no extra libraries.
 */

@Entity(tableName = "child")
data class ChildEntity(
    @PrimaryKey val id: Long = 1,
    val firstName: String,
    val age: Int,
    val classLabel: String?,
    val languagesCsv: String,
    val avatarKey: String,
)

@Entity(tableName = "screening_result")
data class ScreeningResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val takenAtMs: Long,
    val lang: String,
    /** "ROUND:matched:total:medianMs" joined by ";". */
    val roundsText: String,
    val flag: String,
    val supportAreasCsv: String,
    val strengthsCsv: String,
)

@Entity(tableName = "reading_event")
data class ReadingEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    val lang: String,
    val kind: String,
    val atMs: Long,
)

/** Word + how often it was decoded. */
data class WordCount(val word: String, val count: Int)

@Dao
interface ChildDao {
    @Query("SELECT * FROM child LIMIT 1")
    fun observe(): Flow<ChildEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(child: ChildEntity)

    @Query("DELETE FROM child")
    suspend fun deleteAll()
}

@Dao
interface ScreeningDao {
    @Insert
    suspend fun insert(result: ScreeningResultEntity): Long

    @Query("SELECT * FROM screening_result ORDER BY takenAtMs DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<ScreeningResultEntity?>

    @Query("DELETE FROM screening_result")
    suspend fun deleteAll()

    @Query("DELETE FROM screening_result WHERE takenAtMs = :takenAtMs")
    suspend fun deleteTakenAt(takenAtMs: Long): Int
}

@Dao
interface ReadingEventDao {
    @Insert
    suspend fun insert(event: ReadingEventEntity)

    /** Most-decoded words first (ties: most recent first). */
    @Query(
        "SELECT LOWER(word) AS word, COUNT(*) AS count FROM reading_event WHERE kind = 'DECODE_REQUESTED' " +
            "GROUP BY LOWER(word) ORDER BY count DESC, MAX(atMs) DESC LIMIT :limit",
    )
    fun observeTopWords(limit: Int): Flow<List<WordCount>>

    @Query("SELECT MAX(atMs) FROM reading_event")
    fun observeLastEventMs(): Flow<Long?>

    @Query("DELETE FROM reading_event")
    suspend fun deleteAll()
}

@Database(
    entities = [ChildEntity::class, ScreeningResultEntity::class, ReadingEventEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AksharDatabase : RoomDatabase() {
    abstract fun childDao(): ChildDao
    abstract fun screeningDao(): ScreeningDao
    abstract fun readingEventDao(): ReadingEventDao

    companion object {
        fun create(context: Context): AksharDatabase =
            Room.databaseBuilder(context, AksharDatabase::class.java, "akshar.db")
                // Schema 2 is the only one any phone ever had (schema 1 never shipped), so only a
                // database from version 1 may be dropped. A future schema change must add a
                // Migration: Room then fails loudly in testing instead of silently deleting a
                // child's data on update (audit3 CT-21). Schemas are exported to app/schemas.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
                .build()
    }
}
