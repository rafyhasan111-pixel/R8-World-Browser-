package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        TabMetadataEntity::class,
        DownloadRecordEntity::class,
        ReadingListEntity::class,
        AdBlockRuleEntity::class,
        SitePreferenceEntity::class,
        ShortcutEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class R8WorldDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun tabDao(): TabDao
    abstract fun downloadDao(): DownloadDao
    abstract fun readingListDao(): ReadingListDao
    abstract fun adBlockRuleDao(): AdBlockRuleDao
    abstract fun sitePreferenceDao(): SitePreferenceDao
    abstract fun shortcutDao(): ShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: R8WorldDatabase? = null

        fun getInstance(context: Context): R8WorldDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    R8WorldDatabase::class.java,
                    "r8_world_browser.db"
                ).build()
                INSTANCE = instance
                seedInitialDataIfNeeded(instance)
                instance
            }
        }

        private fun seedInitialDataIfNeeded(db: R8WorldDatabase) {
            CoroutineScope(Dispatchers.IO).launch {
                if (db.shortcutDao().count() == 0) {
                    db.shortcutDao().insertAll(
                        listOf(
                            ShortcutEntity(
                                title = "Google",
                                url = "https://www.google.com",
                                badgeText = "G",
                                accentColorHex = 0xFF2563EB,
                                orderIndex = 0
                            ),
                            ShortcutEntity(
                                title = "Telegram",
                                url = "https://t.me/r8world",
                                badgeText = "TG",
                                accentColorHex = 0xFF2AABEE,
                                isTelegram = true,
                                orderIndex = 1
                            ),
                            ShortcutEntity(
                                title = "Wikipedia",
                                url = "https://www.wikipedia.org",
                                badgeText = "W",
                                accentColorHex = 0xFF0EA5E9,
                                orderIndex = 2
                            ),
                            ShortcutEntity(
                                title = "GitHub",
                                url = "https://github.com",
                                badgeText = "GH",
                                accentColorHex = 0xFF334155,
                                orderIndex = 3
                            ),
                            ShortcutEntity(
                                title = "DuckDuckGo",
                                url = "https://duckduckgo.com",
                                badgeText = "DDG",
                                accentColorHex = 0xFFF97316,
                                orderIndex = 4
                            ),
                            ShortcutEntity(
                                title = "YouTube",
                                url = "https://m.youtube.com",
                                badgeText = "YT",
                                accentColorHex = 0xFFEF4444,
                                orderIndex = 5
                            )
                        )
                    )
                }
                if (db.bookmarkDao().getAllOnce().isEmpty()) {
                    db.bookmarkDao().insert(
                        BookmarkEntity(
                            title = "R8 World Telegram Channel",
                            url = "https://t.me/r8world",
                            folder = "Community",
                            isFavorite = true
                        )
                    )
                }
            }
        }
    }
}
