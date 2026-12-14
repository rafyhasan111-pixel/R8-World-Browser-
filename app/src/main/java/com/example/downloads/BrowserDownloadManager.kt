package com.example.downloads

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.database.DownloadDao
import com.example.database.DownloadDestination
import com.example.database.DownloadRecordEntity
import com.example.database.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class PendingDownloadPrompt(
    val url: String,
    val suggestedFileName: String,
    val mimeType: String,
    val contentLength: Long,
    val isMediaPreviewAvailable: Boolean = false
)

class BrowserDownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    val storageManager: DownloadStorageManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    private val okHttp = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val privateDownloadsFlow: Flow<List<DownloadRecordEntity>> =
        downloadDao.observeByDestination(DownloadDestination.PRIVATE_R8.name)

    val publicDownloadsFlow: Flow<List<DownloadRecordEntity>> =
        downloadDao.observeByDestination(DownloadDestination.PUBLIC_GALLERY.name)

    init {
        createNotificationChannel()
    }

    fun guessFileNameAndMime(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): Pair<String, String> {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: "application/octet-stream"
        val guessed = URLUtil.guessFileName(url, contentDisposition, resolvedMime)
        val safeName = storageManager.sanitizeFileName(guessed, resolvedMime)
        return safeName to resolvedMime
    }

    fun startDownload(
        url: String,
        fileName: String,
        mimeType: String,
        destination: DownloadDestination,
        notificationsEnabled: Boolean
    ) {
        scope.launch {
            val safeName = storageManager.sanitizeFileName(fileName, mimeType)
            val localPath = if (destination == DownloadDestination.PRIVATE_R8) {
                storageManager.createUniquePrivateFile(safeName).absolutePath
            } else {
                ""
            }
            val initialRecord = DownloadRecordEntity(
                fileName = safeName,
                sourceUrl = url,
                mimeType = mimeType,
                destination = destination.name,
                localPath = localPath,
                status = DownloadStatus.QUEUED.name
            )
            val id = downloadDao.insert(initialRecord)
            launchDownloadJob(initialRecord.copy(id = id), resume = false, notificationsEnabled = notificationsEnabled)
        }
    }

    fun pauseDownload(recordId: Long) {
        activeJobs.remove(recordId)?.cancel()
        scope.launch {
            val existing = downloadDao.getById(recordId) ?: return@launch
            if (existing.status == DownloadStatus.DOWNLOADING.name || existing.status == DownloadStatus.QUEUED.name) {
                downloadDao.update(existing.copy(status = DownloadStatus.PAUSED.name))
            }
        }
    }

    fun resumeDownload(recordId: Long, notificationsEnabled: Boolean) {
        scope.launch {
            val existing = downloadDao.getById(recordId) ?: return@launch
            if (existing.destination == DownloadDestination.PRIVATE_R8.name && existing.localPath.isNotBlank()) {
                launchDownloadJob(existing, resume = true, notificationsEnabled = notificationsEnabled)
            } else {
                launchDownloadJob(existing, resume = false, notificationsEnabled = notificationsEnabled)
            }
        }
    }

    fun retryDownload(recordId: Long, notificationsEnabled: Boolean) {
        scope.launch {
            val existing = downloadDao.getById(recordId) ?: return@launch
            val reset = existing.copy(
                downloadedBytes = 0L,
                status = DownloadStatus.QUEUED.name,
                errorMessage = ""
            )
            downloadDao.update(reset)
            launchDownloadJob(reset, resume = false, notificationsEnabled = notificationsEnabled)
        }
    }

    fun cancelDownload(recordId: Long) {
        activeJobs.remove(recordId)?.cancel()
        scope.launch {
            val existing = downloadDao.getById(recordId) ?: return@launch
            downloadDao.update(existing.copy(status = DownloadStatus.CANCELLED.name))
            if (existing.localPath.isNotBlank()) {
                runCatching { File(existing.localPath).delete() }
            }
        }
    }

    fun deleteRecordAndFile(record: DownloadRecordEntity) {
        activeJobs.remove(record.id)?.cancel()
        scope.launch {
            storageManager.deleteFile(record.localPath, record.mediaStoreUri)
            downloadDao.deleteById(record.id)
        }
    }

    fun renamePrivateDownload(record: DownloadRecordEntity, newName: String) {
        if (record.destination != DownloadDestination.PRIVATE_R8.name) return
        scope.launch {
            val renamed = storageManager.renamePrivateFile(record.localPath, newName)
            renamed.onSuccess { newFile ->
                downloadDao.update(
                    record.copy(
                        fileName = newFile.name,
                        localPath = newFile.absolutePath
                    )
                )
            }
        }
    }

    fun exportPrivateToPublic(record: DownloadRecordEntity, onResult: (Result<Unit>) -> Unit) {
        scope.launch {
            val exported = storageManager.exportPrivateFileToPublicGallery(
                localPath = record.localPath,
                fileName = record.fileName,
                mimeType = record.mimeType
            )
            exported.onSuccess { uri ->
                downloadDao.insert(
                    DownloadRecordEntity(
                        fileName = record.fileName,
                        sourceUrl = record.sourceUrl,
                        mimeType = record.mimeType,
                        destination = DownloadDestination.PUBLIC_GALLERY.name,
                        localPath = "",
                        mediaStoreUri = uri.toString(),
                        totalBytes = record.totalBytes,
                        downloadedBytes = record.totalBytes,
                        status = DownloadStatus.COMPLETED.name
                    )
                )
                onResult(Result.success(Unit))
            }.onFailure { err ->
                onResult(Result.failure(err))
            }
        }
    }

    private fun launchDownloadJob(
        record: DownloadRecordEntity,
        resume: Boolean,
        notificationsEnabled: Boolean
    ) {
        activeJobs.remove(record.id)?.cancel()
        val job = scope.launch {
            var current = record.copy(status = DownloadStatus.DOWNLOADING.name, errorMessage = "")
            downloadDao.update(current)

            try {
                val isPrivate = current.destination == DownloadDestination.PRIVATE_R8.name
                val existingBytes = if (isPrivate && resume && current.localPath.isNotBlank()) {
                    File(current.localPath).takeIf { it.exists() }?.length() ?: 0L
                } else 0L

                val requestBuilder = Request.Builder().url(current.sourceUrl)
                if (existingBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                }

                okHttp.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        throw IllegalStateException("Server returned HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty response body")
                    val appendMode = existingBytes > 0L && response.code == 206
                    val contentLen = body.contentLength()
                    val totalBytes = if (contentLen > 0) {
                        if (appendMode) existingBytes + contentLen else contentLen
                    } else current.totalBytes

                    if (isPrivate) {
                        val file = File(current.localPath)
                        file.parentFile?.mkdirs()
                        FileOutputStream(file, appendMode).use { out ->
                            streamCopy(body.byteStream(), out, if (appendMode) existingBytes else 0L, totalBytes, current, notificationsEnabled) {
                                current = it
                            }
                        }
                    } else {
                        val mediaUri = storageManager.createPublicMediaStoreUri(current.fileName, current.mimeType)
                            ?: throw IllegalStateException("Unable to create MediaStore destination")
                        current = current.copy(mediaStoreUri = mediaUri.toString())
                        downloadDao.update(current)

                        storageManager.openPublicOutputStream(mediaUri)?.use { out ->
                            streamCopy(body.byteStream(), out, 0L, totalBytes, current, notificationsEnabled) {
                                current = it
                            }
                        } ?: throw IllegalStateException("Unable to open public output stream")
                        storageManager.finalizePublicMediaStoreUri(mediaUri)
                    }

                    val completed = current.copy(
                        status = DownloadStatus.COMPLETED.name,
                        totalBytes = if (totalBytes > 0) totalBytes else current.downloadedBytes,
                        downloadedBytes = if (totalBytes > 0) totalBytes else current.downloadedBytes
                    )
                    downloadDao.update(completed)
                    if (notificationsEnabled) {
                        postNotification(completed.id.toInt(), completed.fileName, "Download complete", 100, ongoing = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failed = current.copy(
                    status = DownloadStatus.FAILED.name,
                    errorMessage = e.localizedMessage ?: "Download failed"
                )
                downloadDao.update(failed)
                if (notificationsEnabled) {
                    postNotification(failed.id.toInt(), failed.fileName, "Download failed", 0, ongoing = false)
                }
            } finally {
                activeJobs.remove(record.id)
            }
        }
        activeJobs[record.id] = job
    }

    private suspend fun streamCopy(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        startingBytes: Long,
        totalBytes: Long,
        initialRecord: DownloadRecordEntity,
        notificationsEnabled: Boolean,
        onRecordUpdate: (DownloadRecordEntity) -> Unit
    ) {
        val buffer = ByteArray(8192)
        var downloaded = startingBytes
        var lastUpdateMs = 0L
        var record = initialRecord.copy(totalBytes = totalBytes, downloadedBytes = downloaded)

        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                downloaded += read
                val now = System.currentTimeMillis()
                if (now - lastUpdateMs > 350L) {
                    lastUpdateMs = now
                    record = record.copy(totalBytes = totalBytes, downloadedBytes = downloaded)
                    onRecordUpdate(record)
                    downloadDao.update(record)
                    if (notificationsEnabled) {
                        val pct = if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100) else -1
                        postNotification(record.id.toInt(), record.fileName, "Downloading...", pct, ongoing = true)
                    }
                }
            }
            output.flush()
        }
        record = record.copy(totalBytes = totalBytes, downloadedBytes = downloaded)
        onRecordUpdate(record)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "R8 World Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows download progress and completion alerts"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun postNotification(
        notificationId: Int,
        title: String,
        text: String,
        progress: Int,
        ongoing: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        if (ongoing) {
            builder.setProgress(100, progress.coerceAtLeast(0), progress < 0)
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    companion object {
        private const val CHANNEL_ID = "r8_world_downloads"
    }
}
