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
 * Skeleton Room setup (proves KSP + Room compile). TRACK C owns and extends it:
 * add ScreeningResultEntity, ReadingEventEntity, mappers, RoomProfileRepository.
 * Local only: the DB file never leaves the phone (android:allowBackup="false" in the manifest).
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

@Dao
interface ChildDao {
    @Query("SELECT * FROM child LIMIT 1")
    fun observe(): Flow<ChildEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(child: ChildEntity)

    @Query("DELETE FROM child")
    suspend fun deleteAll()
}

@Database(entities = [ChildEntity::class], version = 1, exportSchema = false)
abstract class AksharDatabase : RoomDatabase() {
    abstract fun childDao(): ChildDao

    companion object {
        fun create(context: Context): AksharDatabase =
            Room.databaseBuilder(context, AksharDatabase::class.java, "akshar.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
