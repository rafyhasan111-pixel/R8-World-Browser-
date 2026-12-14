package com.example.sync

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.core.BrowserPreferencesRepository
import com.example.core.BrowserSettingsState
import com.example.core.SecurityUtils.findActivity
import com.example.database.BookmarkDao
import com.example.database.BookmarkEntity
import com.example.database.HistoryDao
import com.example.database.ReadingListDao
import com.example.database.ReadingListEntity
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class CloudBackupRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val bookmarkCount: Long = 0L,
    val readingCount: Long = 0L,
    val historyCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedBookmarkDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val folder: String = "General",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedReadingDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val url: String = "",
    val excerpt: String = "",
    val readCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudSyncRepository(
    private val context: Context,
    private val bookmarkDao: BookmarkDao,
    private val readingListDao: ReadingListDao,
    private val historyDao: HistoryDao,
    private val preferencesRepo: BrowserPreferencesRepository
) {
    private fun isFirebaseInitialized(): Boolean =
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val db: FirebaseFirestore? by lazy {
        if (!isFirebaseInitialized()) null
        else runCatching {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }.getOrNull()
    }

    private val auth: FirebaseAuth? by lazy {
        if (!isFirebaseInitialized()) null
        else runCatching { Firebase.auth }.getOrNull()
    }

    fun observeAuthUser(): Flow<FirebaseUser?> = callbackFlow {
        val firebaseAuth = auth
        if (firebaseAuth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { instance ->
            trySend(instance.currentUser)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    private fun requireUserId(): String =
        auth?.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google to use Cloud Sync.")

    private fun resolveDefaultWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun attemptSilentSignIn(activityContext: Context): Result<FirebaseUser?> {
        val firebaseAuth = auth ?: return Result.success(null)
        val existing = firebaseAuth.currentUser
        if (existing != null) return Result.success(existing)
        val activity = activityContext.findActivity() ?: return Result.success(null)
        val clientId = resolveDefaultWebClientId(activityContext)
            ?: return Result.success(null)
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                Result.success(result.user)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        val firebaseAuth = auth
            ?: return Result.failure(
                IllegalStateException("Google Sign-In requires Firebase configuration (google-services.json) in this build.")
            )
        val activity = activityContext.findActivity()
            ?: return Result.failure(IllegalStateException("Activity context required for Google Sign-In"))
        val clientId = resolveDefaultWebClientId(activityContext)
            ?: return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found"))

        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = firebaseAuth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                val user = authResult.user ?: throw IllegalStateException("Google Sign-In returned empty user")
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned"))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signOut(activityContext: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(activityContext).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                auth?.signOut()
            }
        }
    }

    fun observeCloudBackups(userId: String): Flow<List<CloudBackupRecord>> {
        val firestore = db ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        val path = "users/$userId/backups"
        return firestore.collection("users").document(userId).collection("backups")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudBackupRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == userId) {
                    handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    suspend fun syncUpNow(settings: BrowserSettingsState): Result<String> {
        val firestore = db
            ?: return Result.failure(
                IllegalStateException("Cloud Sync requires Firebase configuration (google-services.json). Use Local Backup Export/Import instead.")
            )
        var currentPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val userDoc = firestore.collection("users").document(uid)

            // 1. Sync settings (excluding private downloads / PIN hashes / incognito state)
            val settingsRef = userDoc.collection("sync_profile").document("settings")
            currentPath = settingsRef.path
            val existingSettings = settingsRef.get().await()
            val settingsMap = mapOf(
                "userId" to uid,
                "searchEngineId" to settings.searchEngineId,
                "homepageShowClock" to settings.homepageShowClock,
                "homepageShowShortcuts" to settings.homepageShowShortcuts,
                "homepageWallpaperId" to settings.homepageWallpaperId,
                "defaultDesktopMode" to settings.defaultDesktopMode,
                "adBlockEnabled" to settings.adBlockEnabled,
                "httpsOnlyEnabled" to settings.httpsOnlyEnabled,
                "historySyncConsent" to settings.historySyncConsent,
                "telegramChannelUrl" to settings.telegramChannelUrl.take(512),
                "telegramChannelTitle" to settings.telegramChannelTitle.take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingSettings.exists()) {
                settingsRef.update(settingsMap - "userId").await()
            } else {
                settingsRef.set(settingsMap + ("createdAt" to FieldValue.serverTimestamp())).await()
            }

            // 2. Sync bookmarks
            val localBookmarks = bookmarkDao.getAllOnce()
            for (bm in localBookmarks) {
                val docId = "bm_${bm.url.hashCode().toUInt()}"
                val ref = userDoc.collection("bookmarks").document(docId)
                currentPath = ref.path
                val existing = ref.get().await()
                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "title" to bm.title.take(300),
                            "url" to bm.url.take(2048),
                            "folder" to bm.folder.take(100),
                            "favorite" to bm.isFavorite,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "title" to bm.title.take(300),
                            "url" to bm.url.take(2048),
                            "folder" to bm.folder.take(100),
                            "favorite" to bm.isFavorite,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // 3. Sync reading list
            val localReading = readingListDao.getAllOnce()
            for (item in localReading) {
                val docId = "rl_${item.url.hashCode().toUInt()}"
                val ref = userDoc.collection("reading_list").document(docId)
                currentPath = ref.path
                val existing = ref.get().await()
                if (existing.exists()) {
                    ref.update(
                        mapOf(
                            "title" to item.title.take(300),
                            "url" to item.url.take(2048),
                            "excerpt" to item.excerpt.take(1000),
                            "readCompleted" to item.isRead,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "title" to item.title.take(300),
                            "url" to item.url.take(2048),
                            "excerpt" to item.excerpt.take(1000),
                            "readCompleted" to item.isRead,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // 4. Sync history ONLY with explicit user consent
            var syncedHistoryCount = 0
            if (settings.historySyncConsent) {
                val recentHistory = historyDao.getRecentOnce().take(50)
                for (entry in recentHistory) {
                    val docId = "h_${entry.id}_${entry.visitTimeMs}"
                    val ref = userDoc.collection("history").document(docId)
                    currentPath = ref.path
                    if (!ref.get().await().exists()) {
                        ref.set(
                            mapOf(
                                "userId" to uid,
                                "title" to entry.title.take(300),
                                "url" to entry.url.take(2048),
                                "visitedAtMs" to entry.visitTimeMs,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    syncedHistoryCount++
                }
            }

            // 5. Record backup checkpoint
            val backupId = "bk_${System.currentTimeMillis()}"
            val backupRef = userDoc.collection("backups").document(backupId)
            currentPath = backupRef.path
            backupRef.set(
                mapOf(
                    "userId" to uid,
                    "label" to "R8 Cloud Sync",
                    "bookmarkCount" to localBookmarks.size.toLong(),
                    "readingCount" to localReading.size.toLong(),
                    "historyCount" to syncedHistoryCount.toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                "Synced ${localBookmarks.size} bookmarks, ${localReading.size} reading items" +
                    if (settings.historySyncConsent) ", and $syncedHistoryCount history entries" else ""
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun restoreFromCloud(): Result<String> {
        val firestore = db
            ?: return Result.failure(
                IllegalStateException("Cloud Sync requires Firebase configuration (google-services.json). Use Local Backup Export/Import instead.")
            )
        var currentPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val userDoc = firestore.collection("users").document(uid)

            currentPath = "users/$uid/sync_profile/settings"
            val settingsSnap = userDoc.collection("sync_profile").document("settings").get().await()
            if (settingsSnap.exists()) {
                preferencesRepo.applySyncedSettings(
                    searchEngineId = settingsSnap.getString("searchEngineId") ?: "google",
                    showClock = settingsSnap.getBoolean("homepageShowClock") ?: true,
                    showShortcuts = settingsSnap.getBoolean("homepageShowShortcuts") ?: true,
                    wallpaperId = settingsSnap.getString("homepageWallpaperId") ?: "aurora_cyan",
                    defaultDesktopMode = settingsSnap.getBoolean("defaultDesktopMode") ?: false,
                    adBlockEnabled = settingsSnap.getBoolean("adBlockEnabled") ?: true,
                    httpsOnlyEnabled = settingsSnap.getBoolean("httpsOnlyEnabled") ?: true,
                    historySyncConsent = settingsSnap.getBoolean("historySyncConsent") ?: false,
                    telegramTitle = settingsSnap.getString("telegramChannelTitle"),
                    telegramUrl = settingsSnap.getString("telegramChannelUrl")
                )
            }

            currentPath = "users/$uid/bookmarks"
            val cloudBookmarks = userDoc.collection("bookmarks").get().await()
                .toObjects(SyncedBookmarkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            var restoredBm = 0
            for (doc in cloudBookmarks) {
                if (bookmarkDao.getByUrl(doc.url) == null) {
                    bookmarkDao.insert(
                        BookmarkEntity(
                            title = doc.title,
                            url = doc.url,
                            folder = doc.folder,
                            isFavorite = doc.favorite
                        )
                    )
                    restoredBm++
                }
            }

            currentPath = "users/$uid/reading_list"
            val cloudReading = userDoc.collection("reading_list").get().await()
                .toObjects(SyncedReadingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val existingReadingUrls = readingListDao.getAllOnce().map { it.url }.toSet()
            var restoredRl = 0
            for (doc in cloudReading) {
                if (doc.url !in existingReadingUrls) {
                    readingListDao.insert(
                        ReadingListEntity(
                            title = doc.title,
                            url = doc.url,
                            excerpt = doc.excerpt,
                            isRead = doc.readCompleted
                        )
                    )
                    restoredRl++
                }
            }

            Result.success("Restored settings, $restoredBm new bookmarks, and $restoredRl reading list items.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, currentPath)
            Result.failure(e)
        }
    }

    suspend fun exportLocalBackupJson(): String {
        val settings = preferencesRepo.settingsFlow.first()
        val bookmarks = bookmarkDao.getAllOnce()
        val reading = readingListDao.getAllOnce()

        val root = JSONObject().apply {
            put("app", "R8 World Ultimate")
            put("exportedAtMs", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("searchEngineId", settings.searchEngineId)
                put("homepageShowClock", settings.homepageShowClock)
                put("homepageShowShortcuts", settings.homepageShowShortcuts)
                put("homepageWallpaperId", settings.homepageWallpaperId)
                put("defaultDesktopMode", settings.defaultDesktopMode)
                put("adBlockEnabled", settings.adBlockEnabled)
                put("httpsOnlyEnabled", settings.httpsOnlyEnabled)
                put("telegramChannelTitle", settings.telegramChannelTitle)
                put("telegramChannelUrl", settings.telegramChannelUrl)
            })
            put("bookmarks", JSONArray().apply {
                bookmarks.forEach { bm ->
                    put(JSONObject().apply {
                        put("title", bm.title)
                        put("url", bm.url)
                        put("folder", bm.folder)
                        put("isFavorite", bm.isFavorite)
                    })
                }
            })
            put("readingList", JSONArray().apply {
                reading.forEach { rl ->
                    put(JSONObject().apply {
                        put("title", rl.title)
                        put("url", rl.url)
                        put("excerpt", rl.excerpt)
                        put("isRead", rl.isRead)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun importLocalBackupJson(rawJson: String): Result<String> {
        return try {
            val root = JSONObject(rawJson)
            root.optJSONObject("settings")?.let { s ->
                preferencesRepo.applySyncedSettings(
                    searchEngineId = s.optString("searchEngineId", "google"),
                    showClock = s.optBoolean("homepageShowClock", true),
                    showShortcuts = s.optBoolean("homepageShowShortcuts", true),
                    wallpaperId = s.optString("homepageWallpaperId", "aurora_cyan"),
                    defaultDesktopMode = s.optBoolean("defaultDesktopMode", false),
                    adBlockEnabled = s.optBoolean("adBlockEnabled", true),
                    httpsOnlyEnabled = s.optBoolean("httpsOnlyEnabled", true),
                    historySyncConsent = false,
                    telegramTitle = s.optString("telegramChannelTitle"),
                    telegramUrl = s.optString("telegramChannelUrl")
                )
            }
            var bmCount = 0
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank() && bookmarkDao.getByUrl(url) == null) {
                        bookmarkDao.insert(
                            BookmarkEntity(
                                title = obj.optString("title", url),
                                url = url,
                                folder = obj.optString("folder", "General"),
                                isFavorite = obj.optBoolean("isFavorite", false)
                            )
                        )
                        bmCount++
                    }
                }
            }
            var rlCount = 0
            val existingUrls = readingListDao.getAllOnce().map { it.url }.toSet()
            root.optJSONArray("readingList")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank() && url !in existingUrls) {
                        readingListDao.insert(
                            ReadingListEntity(
                                title = obj.optString("title", url),
                                url = url,
                                excerpt = obj.optString("excerpt", ""),
                                isRead = obj.optBoolean("isRead", false)
                            )
                        )
                        rlCount++
                    }
                }
            }
            Result.success("Imported $bmCount bookmarks and $rlCount reading items.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
