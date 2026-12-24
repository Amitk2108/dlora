package com.amitdevstudio.dlora.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bookmarks", indices = [Index(value = ["url"], unique = true)])
data class Bookmark(@PrimaryKey(autoGenerate = true) val id: Long = 0, val url: String, val title: String, val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "history", indices = [Index("visitedAt"), Index("url")])
data class HistoryEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val url: String, val title: String, val visitedAt: Long = System.currentTimeMillis())

@Dao
interface BrowserDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun bookmarks(): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addBookmark(b: Bookmark)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun removeBookmark(url: String)

    @Query("SELECT COUNT(*) FROM bookmarks WHERE url = :url")
    fun isBookmarked(url: String): Flow<Int>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 500")
    fun history(): Flow<List<HistoryEntry>>

    @Insert
    suspend fun visit(h: HistoryEntry)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("DELETE FROM history WHERE url = :url")
    suspend fun forget(url: String)

    /** The most visited pages, for the start page's speed dial. */
    @Query("SELECT url, MAX(title) AS title FROM history GROUP BY url ORDER BY COUNT(*) DESC, MAX(visitedAt) DESC LIMIT 8")
    fun topSites(): Flow<List<Suggestion>>

    /** Address bar suggestions: bookmarks first, then the most recent matching history. */
    @Query("SELECT url, title FROM bookmarks WHERE url LIKE '%' || :q || '%' OR title LIKE '%' || :q || '%' UNION SELECT url, title FROM (SELECT url, title FROM history WHERE url LIKE '%' || :q || '%' OR title LIKE '%' || :q || '%' ORDER BY visitedAt DESC) LIMIT 8")
    suspend fun suggest(q: String): List<Suggestion>
}

data class Suggestion(val url: String, val title: String)
