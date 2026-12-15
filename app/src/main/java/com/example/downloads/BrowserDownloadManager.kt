package com.example.downloads

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebSettings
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
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class PendingDownloadPrompt(
    val url: String,
    val suggestedFileName: String,
    val mimeType: String,
    val contentLength: Long,
    val isMediaPreviewAvailable: Boolean = false,
    val userAgent: String = "",
    val refererUrl: String = ""
)

class BrowserDownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    val storageManager: DownloadStorageManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val requestMetaById = ConcurrentHashMap<Long, Pair<String, String>>() // userAgent to refererUrl

    private val okHttp = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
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
        var resolvedMime = storageManager.normalizeMimeType(mimeType)

        if (url.startsWith("data:", ignoreCase = true)) {
            val header = url.substringAfter("data:").substringBefore(",", "")
            val dataMime = header.substringBefore(";").trim().lowercase()
            if (dataMime.contains("/")) {
                resolvedMime = dataMime
            }
            val ext = storageManager.extensionForMimeType(resolvedMime) ?: "bin"
            val dispName = contentDisposition
                ?.let { runCatching { URLUtil.guessFileName("https://local.r8/file", it, resolvedMime) }.getOrNull() }
                ?.takeIf { it.isNotBlank() && it != "file" && it != "downloadfile.bin" }
            val prefix = when {
                resolvedMime.startsWith("image/") -> "r8_photo"
                resolvedMime.startsWith("video/") -> "r8_video"
                else -> "r8_file"
            }
            val rawName = dispName ?: "${prefix}_${System.currentTimeMillis()}.$ext"
            return storageManager.sanitizeFileName(rawName, resolvedMime) to resolvedMime
        }

        if (url.startsWith("file://", ignoreCase = true) && url.contains("/r8_blobs/")) {
            val ext = storageManager.extensionForMimeType(resolvedMime) ?: "bin"
            val dispName = contentDisposition
                ?.let { runCatching { URLUtil.guessFileName("https://local.r8/file", it, resolvedMime) }.getOrNull() }
                ?.takeIf { it.isNotBlank() && it != "file" && it != "downloadfile.bin" }
            val prefix = when {
                resolvedMime.startsWith("image/") -> "r8_photo"
                resolvedMime.startsWith("video/") -> "r8_video"
                else -> "r8_file"
            }
            val rawName = dispName ?: "${prefix}_${System.currentTimeMillis()}.$ext"
            return storageManager.sanitizeFileName(rawName, resolvedMime) to resolvedMime
        }

        if (resolvedMime == "application/octet-stream") {
            val extFromUrl = MimeTypeMap.getFileExtensionFromUrl(url)?.lowercase()
            val inferred = if (!extFromUrl.isNullOrBlank()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromUrl)
            } else null
            if (!inferred.isNullOrBlank()) {
                resolvedMime = storageManager.normalizeMimeType(inferred)
            }
        }

        val guessed = runCatching {
            URLUtil.guessFileName(url, contentDisposition, resolvedMime)
        }.getOrNull().orEmpty().ifBlank {
            "r8_download_${System.currentTimeMillis()}"
        }
        val safeName = storageManager.sanitizeFileName(guessed, resolvedMime)
        return safeName to resolvedMime
    }

    fun startDownload(
        url: String,
        fileName: String,
        mimeType: String,
        destination: DownloadDestination,
        notificationsEnabled: Boolean,
        userAgent: String = "",
        refererUrl: String = ""
    ) {
        scope.launch {
            val cleanMime = storageManager.normalizeMimeType(mimeType)
            val safeName = storageManager.sanitizeFileName(fileName, cleanMime)
            val localPath = if (destination == DownloadDestination.PRIVATE_R8) {
                storageManager.createUniquePrivateFile(safeName).absolutePath
            } else {
                ""
            }
            val initialRecord = DownloadRecordEntity(
                fileName = safeName,
                sourceUrl = url,
                mimeType = cleanMime,
                destination = destination.name,
                localPath = localPath,
                status = DownloadStatus.QUEUED.name
            )
            val id = downloadDao.insert(initialRecord)
            requestMetaById[id] = userAgent to refererUrl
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
        requestMetaById.remove(recordId)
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
        requestMetaById.remove(record.id)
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
        val (metaUserAgent, metaReferer) = requestMetaById[record.id] ?: ("" to "")
        val job = scope.launch {
            var current = record.copy(status = DownloadStatus.DOWNLOADING.name, errorMessage = "")
            downloadDao.update(current)

            try {
                val src = current.sourceUrl.trim()
                when {
                    src.startsWith("file://", ignoreCase = true) -> {
                        val stagedPath = Uri.parse(src).path ?: throw IllegalStateException("Invalid staged blob path")
                        val stagedFile = File(stagedPath)
                        if (!stagedFile.exists()) throw IllegalStateException("Staged media file expired")
                        val totalBytes = stagedFile.length()
                        try {
                            current = writeStreamToRecordDestination(
                                input = FileInputStream(stagedFile),
                                totalBytes = totalBytes,
                                startingBytes = 0L,
                                appendMode = false,
                                initialRecord = current,
                                notificationsEnabled = notificationsEnabled
                            )
                        } finally {
                            // Clean up temporary staged cache blob
                            if (stagedFile.absolutePath.startsWith(context.cacheDir.absolutePath)) {
                                runCatching { stagedFile.delete() }
                            }
                        }
                    }

                    src.startsWith("data:", ignoreCase = true) -> {
                        val commaIdx = src.indexOf(',')
                        if (commaIdx <= 5) throw IllegalStateException("Malformed data URI")
                        val header = src.substring(5, commaIdx)
                        val payload = src.substring(commaIdx + 1)
                        val dataMime = header.substringBefore(";").trim().lowercase()
                        val bytes = if (header.contains(";base64", ignoreCase = true)) {
                            Base64.decode(payload, Base64.DEFAULT)
                        } else {
                            URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
                        }
                        if (dataMime.contains("/") && current.mimeType == "application/octet-stream") {
                            val updatedName = storageManager.sanitizeFileName(current.fileName, dataMime)
                            current = current.copy(mimeType = dataMime, fileName = updatedName)
                            downloadDao.update(current)
                        }
                        current = writeStreamToRecordDestination(
                            input = ByteArrayInputStream(bytes),
                            totalBytes = bytes.size.toLong(),
                            startingBytes = 0L,
                            appendMode = false,
                            initialRecord = current,
                            notificationsEnabled = notificationsEnabled
                        )
                    }

                    src.startsWith("http://", ignoreCase = true) || src.startsWith("https://", ignoreCase = true) -> {
                        val isPrivate = current.destination == DownloadDestination.PRIVATE_R8.name
                        val existingBytes = if (isPrivate && resume && current.localPath.isNotBlank()) {
                            File(current.localPath).takeIf { it.exists() }?.length() ?: 0L
                        } else 0L

                        val ua = metaUserAgent.ifBlank {
                            runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
                                ?: DEFAULT_BROWSER_UA
                        }
                        val cookies = runCatching { CookieManager.getInstance().getCookie(src) }.getOrNull()

                        val requestBuilder = Request.Builder()
                            .url(src)
                            .header("User-Agent", ua)
                            .header("Accept", "*/*")
                        if (!cookies.isNullOrBlank()) {
                            requestBuilder.header("Cookie", cookies)
                        }
                        if (metaReferer.isNotBlank()) {
                            requestBuilder.header("Referer", metaReferer)
                        }
                        if (existingBytes > 0L) {
                            requestBuilder.header("Range", "bytes=$existingBytes-")
                        }

                        okHttp.newCall(requestBuilder.build()).execute().use { response ->
                            if (!response.isSuccessful && response.code != 206) {
                                throw IllegalStateException("Server returned HTTP ${response.code}")
                            }
                            val body = response.body ?: throw IllegalStateException("Empty response body")
                            val serverMime = storageManager.normalizeMimeType(response.header("Content-Type"))
                            if (serverMime != "application/octet-stream" &&
                                (current.mimeType == "application/octet-stream" ||
                                    (current.mimeType.startsWith("text/") && (serverMime.startsWith("image/") || serverMime.startsWith("video/"))))
                            ) {
                                val updatedName = storageManager.sanitizeFileName(current.fileName, serverMime)
                                current = current.copy(mimeType = serverMime, fileName = updatedName)
                                downloadDao.update(current)
                            }

                            val appendMode = existingBytes > 0L && response.code == 206
                            val contentLen = body.contentLength()
                            val totalBytes = if (contentLen > 0) {
                                if (appendMode) existingBytes + contentLen else contentLen
                            } else current.totalBytes

                            current = writeStreamToRecordDestination(
                                input = body.byteStream(),
                                totalBytes = totalBytes,
                                startingBytes = if (appendMode) existingBytes else 0L,
                                appendMode = appendMode,
                                initialRecord = current,
                                notificationsEnabled = notificationsEnabled
                            )
                        }
                    }

                    else -> {
                        throw IllegalStateException("Unsupported download URL scheme")
                    }
                }

                val finalBytes = if (current.totalBytes > 0L) current.totalBytes else current.downloadedBytes
                val completed = current.copy(
                    status = DownloadStatus.COMPLETED.name,
                    totalBytes = finalBytes,
                    downloadedBytes = if (current.downloadedBytes > 0L) current.downloadedBytes else finalBytes
                )
                downloadDao.update(completed)
                if (notificationsEnabled) {
                    postNotification(completed.id.toInt(), completed.fileName, "Download complete", 100, ongoing = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = e.localizedMessage?.take(80) ?: "Download failed"
                val failed = current.copy(
                    status = DownloadStatus.FAILED.name,
                    errorMessage = reason
                )
                downloadDao.update(failed)
                if (notificationsEnabled) {
                    postNotification(failed.id.toInt(), failed.fileName, "Failed: $reason", 0, ongoing = false)
                }
            } finally {
                activeJobs.remove(record.id)
                requestMetaById.remove(record.id)
            }
        }
        activeJobs[record.id] = job
    }

    private suspend fun writeStreamToRecordDestination(
        input: java.io.InputStream,
        totalBytes: Long,
        startingBytes: Long,
        appendMode: Boolean,
        initialRecord: DownloadRecordEntity,
        notificationsEnabled: Boolean
    ): DownloadRecordEntity {
        var current = initialRecord
        val wantPrivate = current.destination == DownloadDestination.PRIVATE_R8.name
        if (wantPrivate) {
            val path = current.localPath.ifBlank {
                storageManager.createUniquePrivateFile(current.fileName).absolutePath
            }
            if (path != current.localPath) {
                current = current.copy(localPath = path)
                downloadDao.update(current)
            }
            val file = File(path)
            file.parentFile?.mkdirs()
            FileOutputStream(file, appendMode).use { out ->
                streamCopy(input, out, startingBytes, totalBytes, current, notificationsEnabled) {
                    current = it
                }
            }
            return current
        }

        val mediaUri = storageManager.createPublicMediaStoreUri(current.fileName, current.mimeType)
        if (mediaUri != null) {
            val publicStream = runCatching { storageManager.openPublicOutputStream(mediaUri) }.getOrNull()
            if (publicStream != null) {
                current = current.copy(mediaStoreUri = mediaUri.toString())
                downloadDao.update(current)
                publicStream.use { out ->
                    streamCopy(input, out, 0L, totalBytes, current, notificationsEnabled) {
                        current = it
                    }
                }
                storageManager.finalizePublicMediaStoreUri(mediaUri)
                return current
            }
        }

        // Fallback to R8 Private file if public MediaStore URI cannot be opened (e.g. legacy external permissions)
        val fallbackFile = storageManager.createUniquePrivateFile(current.fileName)
        current = current.copy(
            destination = DownloadDestination.PRIVATE_R8.name,
            localPath = fallbackFile.absolutePath,
            mediaStoreUri = ""
        )
        downloadDao.update(current)
        fallbackFile.parentFile?.mkdirs()
        FileOutputStream(fallbackFile, false).use { out ->
            streamCopy(input, out, 0L, totalBytes, current, notificationsEnabled) {
                current = it
            }
        }
        return current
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
        val buffer = ByteArray(16384)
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
        private const val DEFAULT_BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
