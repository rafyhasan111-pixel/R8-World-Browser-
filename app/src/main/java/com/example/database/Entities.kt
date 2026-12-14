package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val folder: String = "General",
    val isFavorite: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val visitTimeMs: Long = System.currentTimeMillis(),
    val host: String = ""
)

@Entity(tableName = "tab_metadata")
data class TabMetadataEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val groupName: String = "Default",
    val isIncognito: Boolean = false,
    val isPinned: Boolean = false,
    val isActive: Boolean = false,
    val lastAccessedMs: Long = System.currentTimeMillis(),
    val orderIndex: Int = 0
)

enum class DownloadDestination {
    PRIVATE_R8,
    PUBLIC_GALLERY
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Entity(tableName = "downloads")
data class DownloadRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val sourceUrl: String,
    val mimeType: String,
    val destination: String = DownloadDestination.PRIVATE_R8.name,
    val localPath: String = "",
    val mediaStoreUri: String = "",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "reading_list")
data class ReadingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val excerpt: String = "",
    val offlineFilePath: String = "",
    val isRead: Boolean = false,
    val savedAtMs: Long = System.currentTimeMillis()
)

enum class AdBlockRuleType {
    BLOCK_AD,
    BLOCK_TRACKER,
    WHITELIST_SITE
}

@Entity(tableName = "adblock_rules")
data class AdBlockRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val pattern: String,
    val ruleType: String = AdBlockRuleType.BLOCK_AD.name,
    val isEnabled: Boolean = true,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_preferences")
data class SitePreferenceEntity(
    @PrimaryKey val host: String,
    val adBlockEnabled: Boolean = true,
    val jsEnabled: Boolean = true,
    val desktopMode: Boolean = false,
    val cameraAllowed: Boolean = false,
    val micAllowed: Boolean = false,
    val locationAllowed: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "shortcuts")
data class ShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val badgeText: String,
    val accentColorHex: Long,
    val isTelegram: Boolean = false,
    val orderIndex: Int = 0
)
