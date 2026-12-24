package com.amitdevstudio.dlora.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY position DESC")
    fun observeAll(): Flow<List<Download>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): Download?

    @Query("SELECT * FROM downloads WHERE id = :id")
    fun observe(id: Long): Flow<Download?>

    @Query("SELECT * FROM downloads WHERE status IN (:statuses) ORDER BY position ASC")
    suspend fun withStatus(vararg statuses: Int): List<Download>

    @Query("SELECT * FROM downloads")
    suspend fun all(): List<Download>

    @Insert
    suspend fun insert(d: Download): Long

    @Insert
    suspend fun insertAll(d: List<Download>): List<Long>

    @Update
    suspend fun update(d: Download)

    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id")
    suspend fun setStatus(id: Long, status: Int, error: String? = null)

    @Query("UPDATE downloads SET received = :received, total = :total WHERE id = :id")
    suspend fun setProgress(id: Long, received: Long, total: Long?)

    @Query("UPDATE downloads SET status = :to WHERE status = :from")
    suspend fun moveStatus(from: Int, to: Int)

    @Query("DELETE FROM downloads WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("DELETE FROM downloads WHERE status = 3 AND finishedAt < :before")
    suspend fun deleteFinishedBefore(before: Long)
}

@Database(
    entities = [Download::class, Bookmark::class, HistoryEntry::class],
    version = 3,
    exportSchema = true,
    // Each version adds tables or columns with defaults, so Room migrates without losing the list.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloads(): DownloadDao
    abstract fun browser(): BrowserDao

    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, AppDatabase::class.java, "dlora.db").build()
    }
}
