package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY isFavorite DESC, updatedAtMs DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' OR folder LIKE '%' || :query || '%' ORDER BY isFavorite DESC, updatedAtMs DESC")
    fun search(query: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): BookmarkEntity?

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllOnce(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Update
    suspend fun update(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY visitTimeMs DESC LIMIT 500")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitTimeMs DESC LIMIT 200")
    fun search(query: String): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitTimeMs DESC LIMIT 12")
    fun observeRecent(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitTimeMs DESC LIMIT 250")
    suspend fun getRecentOnce(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface TabDao {
    @Query("SELECT * FROM tab_metadata WHERE isIncognito = 0 ORDER BY orderIndex ASC")
    suspend fun getPersistedTabsOnce(): List<TabMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tabs: List<TabMetadataEntity>)

    @Query("DELETE FROM tab_metadata WHERE isIncognito = 0")
    suspend fun clearPersistedTabs()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads WHERE destination = :destination ORDER BY createdAtMs DESC")
    fun observeByDestination(destination: String): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: DownloadRecordEntity): Long

    @Update
    suspend fun update(record: DownloadRecordEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ReadingListDao {
    @Query("SELECT * FROM reading_list ORDER BY savedAtMs DESC")
    fun observeAll(): Flow<List<ReadingListEntity>>

    @Query("SELECT * FROM reading_list")
    suspend fun getAllOnce(): List<ReadingListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ReadingListEntity): Long

    @Update
    suspend fun update(item: ReadingListEntity)

    @Query("DELETE FROM reading_list WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AdBlockRuleDao {
    @Query("SELECT * FROM adblock_rules ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<AdBlockRuleEntity>>

    @Query("SELECT * FROM adblock_rules WHERE isEnabled = 1")
    suspend fun getEnabledOnce(): List<AdBlockRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: AdBlockRuleEntity): Long

    @Update
    suspend fun update(rule: AdBlockRuleEntity)

    @Query("DELETE FROM adblock_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SitePreferenceDao {
    @Query("SELECT * FROM site_preferences ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<SitePreferenceEntity>>

    @Query("SELECT * FROM site_preferences WHERE host = :host LIMIT 1")
    suspend fun getByHost(host: String): SitePreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: SitePreferenceEntity)

    @Query("DELETE FROM site_preferences WHERE host = :host")
    suspend fun deleteByHost(host: String)
}

@Dao
interface ShortcutDao {
    @Query("SELECT * FROM shortcuts ORDER BY orderIndex ASC")
    fun observeAll(): Flow<List<ShortcutEntity>>

    @Query("SELECT COUNT(*) FROM shortcuts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(shortcuts: List<ShortcutEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(shortcut: ShortcutEntity): Long

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
