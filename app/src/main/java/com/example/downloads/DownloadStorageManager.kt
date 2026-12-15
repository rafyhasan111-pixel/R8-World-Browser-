package com.example.downloads

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.database.DownloadDestination
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream

class DownloadStorageManager(private val context: Context) {

    fun getPrivateDownloadsDir(): File {
        val dir = File(context.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        // Add .nomedia so media scanners never index private browser downloads
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun getOfflinePagesDir(): File {
        val dir = File(context.filesDir, "offline_pages")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun sanitizeFileName(rawName: String, mimeType: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .ifBlank { "download_${System.currentTimeMillis()}" }
        if (cleaned.contains(".")) return cleaned
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        return if (!ext.isNullOrBlank()) "$cleaned.$ext" else cleaned
    }

    fun createUniquePrivateFile(fileName: String): File {
        val dir = getPrivateDownloadsDir()
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast(".")
        val ext = fileName.substringAfterLast(".", "")
        var index = 1
        while (candidate.exists()) {
            val nextName = if (ext.isNotEmpty() && base != fileName) {
                "$base ($index).$ext"
            } else {
                "$fileName ($index)"
            }
            candidate = File(dir, nextName)
            index++
        }
        return candidate
    }

    fun saveBitmapToDestination(
        bitmap: Bitmap,
        baseName: String,
        destination: DownloadDestination
    ): Result<Pair<String, String>> {
        return try {
            val fileName = sanitizeFileName("$baseName.png", "image/png")
            if (destination == DownloadDestination.PRIVATE_R8) {
                val target = createUniquePrivateFile(fileName)
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                Result.success(target.absolutePath to "")
            } else {
                val uri = createPublicMediaStoreUri(fileName, "image/png")
                    ?: return Result.failure(IllegalStateException("Unable to create MediaStore entry"))
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: return Result.failure(IllegalStateException("Unable to open MediaStore stream"))
                finalizePublicMediaStoreUri(uri)
                Result.success("" to uri.toString())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveTextToDestination(
        content: String,
        rawFileName: String,
        mimeType: String,
        destination: DownloadDestination
    ): Result<Pair<String, String>> {
        return try {
            val fileName = sanitizeFileName(rawFileName, mimeType)
            val bytes = content.toByteArray(Charsets.UTF_8)
            if (destination == DownloadDestination.PRIVATE_R8) {
                val target = createUniquePrivateFile(fileName)
                FileOutputStream(target).use { out -> out.write(bytes) }
                Result.success(target.absolutePath to "")
            } else {
                val uri = createPublicMediaStoreUri(fileName, mimeType)
                if (uri != null) {
                    val written = runCatching {
                        openPublicOutputStream(uri)?.use { out -> out.write(bytes) }
                            ?: throw IllegalStateException("Unable to open public output stream")
                        finalizePublicMediaStoreUri(uri)
                    }
                    if (written.isSuccess) {
                        return Result.success("" to uri.toString())
                    }
                }
                val fallback = createUniquePrivateFile(fileName)
                FileOutputStream(fallback).use { out -> out.write(bytes) }
                Result.success(fallback.absolutePath to "")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun createPublicMediaStoreUri(fileName: String, mimeType: String): Uri? {
        val resolver = context.contentResolver
        val isImage = mimeType.startsWith("image/", ignoreCase = true)
        val isVideo = mimeType.startsWith("video/", ignoreCase = true)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = when {
                isImage -> "${Environment.DIRECTORY_PICTURES}/R8 World"
                isVideo -> "${Environment.DIRECTORY_MOVIES}/R8 World"
                else -> "${Environment.DIRECTORY_DOWNLOADS}/R8 World"
            }
            val collection = when {
                isImage -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                isVideo -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            resolver.insert(collection, values)
        } else {
            val subDir = when {
                isImage -> Environment.DIRECTORY_PICTURES
                isVideo -> Environment.DIRECTORY_MOVIES
                else -> Environment.DIRECTORY_DOWNLOADS
            }
            @Suppress("DEPRECATION")
            val publicRoot = Environment.getExternalStoragePublicDirectory(subDir)
            val targetDir = File(publicRoot, "R8 World").apply { if (!exists()) mkdirs() }
            var candidate = File(targetDir, fileName)
            var counter = 1
            val base = fileName.substringBeforeLast(".")
            val ext = fileName.substringAfterLast(".", "")
            while (candidate.exists()) {
                val nextName = if (ext.isNotEmpty() && base != fileName) "$base ($counter).$ext" else "$fileName ($counter)"
                candidate = File(targetDir, nextName)
                counter++
            }
            Uri.fromFile(candidate)
        }
    }

    fun openPublicOutputStream(uri: Uri): OutputStream? {
        return if (uri.scheme == "file") {
            FileOutputStream(File(uri.path ?: return null))
        } else {
            context.contentResolver.openOutputStream(uri)
        }
    }

    fun finalizePublicMediaStoreUri(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            runCatching { context.contentResolver.update(uri, values, null, null) }
        } else if (uri.scheme == "file") {
            val scanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE, uri)
            @Suppress("DEPRECATION")
            runCatching { context.sendBroadcast(scanIntent) }
        }
    }

    fun exportPrivateFileToPublicGallery(
        localPath: String,
        fileName: String,
        mimeType: String
    ): Result<Uri> {
        return try {
            val source = File(localPath)
            if (!source.exists()) {
                return Result.failure(IllegalStateException("Private file does not exist"))
            }
            val safeName = sanitizeFileName(fileName, mimeType)
            val destUri = createPublicMediaStoreUri(safeName, mimeType)
                ?: return Result.failure(IllegalStateException("Could not allocate MediaStore destination"))
            openPublicOutputStream(destUri)?.use { out ->
                FileInputStream(source).use { input ->
                    input.copyTo(out)
                }
            } ?: return Result.failure(IllegalStateException("Could not write to public storage"))
            finalizePublicMediaStoreUri(destUri)
            Result.success(destUri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getShareableUri(localPath: String, mediaStoreUri: String): Uri? {
        return when {
            mediaStoreUri.isNotBlank() -> Uri.parse(mediaStoreUri)
            localPath.isNotBlank() -> {
                val file = File(localPath)
                if (!file.exists()) return null
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            else -> null
        }
    }

    fun renamePrivateFile(localPath: String, newName: String): Result<File> {
        return try {
            val oldFile = File(localPath)
            if (!oldFile.exists()) return Result.failure(IllegalStateException("File missing"))
            val safeNew = newName.trim().replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            if (safeNew.isBlank()) return Result.failure(IllegalArgumentException("Invalid file name"))
            val target = createUniquePrivateFile(safeNew)
            if (oldFile.renameTo(target)) Result.success(target)
            else Result.failure(IllegalStateException("Rename failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun deleteFile(localPath: String, mediaStoreUri: String): Boolean {
        return try {
            if (mediaStoreUri.isNotBlank()) {
                val uri = Uri.parse(mediaStoreUri)
                if (uri.scheme == "content") {
                    context.contentResolver.delete(uri, null, null) > 0
                } else {
                    File(uri.path ?: "").delete()
                }
            } else if (localPath.isNotBlank()) {
                File(localPath).delete()
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openFileExternally(context: Context, localPath: String, mediaStoreUri: String, mimeType: String): Boolean {
        val uri = getShareableUri(localPath, mediaStoreUri) ?: return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareFile(context: Context, localPath: String, mediaStoreUri: String, mimeType: String, title: String): Boolean {
        val uri = getShareableUri(localPath, mediaStoreUri) ?: return false
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Share via R8 World").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
