package com.example.ui.downloads

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.database.DownloadRecordEntity
import com.example.database.DownloadStatus
import com.example.downloads.DownloadStorageManager
import com.example.ui.components.formatBytes
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Error
import com.example.ui.theme.R8Success
import com.example.ui.theme.R8Warning
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DownloadsScreen(
    privateDownloads: List<DownloadRecordEntity>,
    publicDownloads: List<DownloadRecordEntity>,
    storageManager: DownloadStorageManager,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRetry: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onDelete: (DownloadRecordEntity) -> Unit,
    onRenamePrivate: (DownloadRecordEntity, String) -> Unit,
    onExportToGallery: (DownloadRecordEntity) -> Unit,
    onManualUrlDownload: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedFolderTab by remember { mutableIntStateOf(0) } // 0 = R8 World Private, 1 = Phone Gallery / Public
    var previewingRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }
    var renamingRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }
    var exportConfirmRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }
    var showNewDownloadDialog by remember { mutableStateOf(false) }

    val items = if (selectedFolderTab == 0) privateDownloads else publicDownloads

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Download Manager", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = if (selectedFolderTab == 0) {
                            "Folder 1: Private R8 World Vault (files/downloads/)"
                        } else {
                            "Folder 2: Phone Gallery / Public Storage (MediaStore)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = R8Cyan
                    )
                }
                OutlinedButton(
                    onClick = { showNewDownloadDialog = true },
                    modifier = Modifier.testTag("manual_download_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("URL")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedFolderTab == 0,
                    onClick = { selectedFolderTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("downloads_private_tab")
                ) {
                    Text("R8 Private (${privateDownloads.size})", maxLines = 1)
                }
                SegmentedButton(
                    selected = selectedFolderTab == 1,
                    onClick = { selectedFolderTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Default.PermMedia, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("downloads_public_tab")
                ) {
                    Text("Phone Gallery (${publicDownloads.size})", maxLines = 1)
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (selectedFolderTab == 0) {
                        "Private downloads stay isolated inside R8 World (files/downloads/) and never appear in your phone Gallery unless you explicitly export them."
                    } else {
                        "Public files are stored via Android MediaStore in Pictures/R8 World/, Movies/R8 World/, or Downloads/R8 World/ so Gallery & Files apps can view them."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (items.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (selectedFolderTab == 0) Icons.Default.Lock else Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (selectedFolderTab == 0) "No private downloads yet" else "No Gallery/Public downloads yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            } else {
                val dateFmt = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { record ->
                        DownloadItemCard(
                            record = record,
                            isPrivate = selectedFolderTab == 0,
                            dateLabel = dateFmt.format(Date(record.createdAtMs)),
                            onPause = { onPause(record.id) },
                            onResume = { onResume(record.id) },
                            onRetry = { onRetry(record.id) },
                            onCancel = { onCancel(record.id) },
                            onPreview = { previewingRecord = record },
                            onOpen = {
                                storageManager.openFileExternally(
                                    context,
                                    record.localPath,
                                    record.mediaStoreUri,
                                    record.mimeType
                                )
                            },
                            onShare = {
                                storageManager.shareFile(
                                    context,
                                    record.localPath,
                                    record.mediaStoreUri,
                                    record.mimeType,
                                    record.fileName
                                )
                            },
                            onRename = { renamingRecord = record },
                            onExport = { exportConfirmRecord = record },
                            onDelete = { onDelete(record) }
                        )
                    }
                }
            }
        }
    }

    // Preview Modal for Private & Public Supported Files (Images / Text)
    previewingRecord?.let { rec ->
        Dialog(onDismissRequest = { previewingRecord = null }) {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(rec.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    when {
                        rec.mimeType.startsWith("image/") -> {
                            if (rec.localPath.isNotBlank() && File(rec.localPath).exists()) {
                                val bmp = remember(rec.localPath) { BitmapFactory.decodeFile(rec.localPath) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = rec.fileName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp))
                                    )
                                }
                            } else if (rec.mediaStoreUri.isNotBlank()) {
                                AsyncImage(
                                    model = Uri.parse(rec.mediaStoreUri),
                                    contentDescription = rec.fileName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(14.dp))
                                )
                            }
                        }
                        rec.mimeType.startsWith("text/") || rec.fileName.endsWith(".json") || rec.fileName.endsWith(".html") -> {
                            val snippet = remember(rec.localPath) {
                                runCatching { File(rec.localPath).readText().take(4000) }.getOrDefault("Preview unavailable")
                            }
                            Text(
                                text = snippet,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .verticalScroll(rememberScrollState())
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            )
                        }
                        else -> {
                            Text(
                                text = "In-app preview supports images and text files. Use 'Open' to launch an external viewer for ${rec.mimeType}.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { previewingRecord = null }) { Text("Close") }
                    }
                }
            }
        }
    }

    renamingRecord?.let { rec ->
        var newName by remember(rec.id) { mutableStateOf(rec.fileName) }
        AlertDialog(
            onDismissRequest = { renamingRecord = null },
            title = { Text("Rename Private File") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("File Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenamePrivate(rec, newName)
                    renamingRecord = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renamingRecord = null }) { Text("Cancel") }
            }
        )
    }

    exportConfirmRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { exportConfirmRecord = null },
            title = { Text("Export to Phone Gallery / Public Storage?") },
            text = {
                Text(
                    "\"${rec.fileName}\" is currently stored privately inside R8 World. " +
                        "Exporting copies it into your phone's shared MediaStore storage where Gallery and other apps can access it."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onExportToGallery(rec)
                    exportConfirmRecord = null
                }) { Text("Export Copy") }
            },
            dismissButton = {
                TextButton(onClick = { exportConfirmRecord = null }) { Text("Keep Private") }
            }
        )
    }

    if (showNewDownloadDialog) {
        var urlInput by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showNewDownloadDialog = false },
            title = { Text("Download File by URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Direct File URL") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (urlInput.startsWith("http")) {
                        onManualUrlDownload(urlInput.trim())
                        showNewDownloadDialog = false
                    }
                }) { Text("Next") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDownloadDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DownloadItemCard(
    record: DownloadRecordEntity,
    isPrivate: Boolean,
    dateLabel: String,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onPreview: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (record.status) {
        DownloadStatus.COMPLETED.name -> R8Success
        DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name -> R8Error
        DownloadStatus.PAUSED.name -> R8Warning
        else -> R8Cyan
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${record.mimeType} • ${formatBytes(if (record.totalBytes > 0) record.totalBytes else record.downloadedBytes)} • $dateLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = record.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (record.status == DownloadStatus.DOWNLOADING.name || record.status == DownloadStatus.PAUSED.name) {
                val progress = if (record.totalBytes > 0) {
                    (record.downloadedBytes.toFloat() / record.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else null
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            if (record.errorMessage.isNotBlank()) {
                Text(record.errorMessage, style = MaterialTheme.typography.labelSmall, color = R8Error)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (record.status) {
                    DownloadStatus.DOWNLOADING.name -> {
                        IconButton(onClick = onPause) { Icon(Icons.Default.Pause, contentDescription = "Pause") }
                        IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = "Cancel") }
                    }
                    DownloadStatus.PAUSED.name -> {
                        IconButton(onClick = onResume) { Icon(Icons.Default.PlayArrow, contentDescription = "Resume") }
                        IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = "Cancel") }
                    }
                    DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name -> {
                        IconButton(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = "Retry") }
                    }
                    DownloadStatus.COMPLETED.name -> {
                        IconButton(onClick = onPreview) { Icon(Icons.Default.Preview, contentDescription = "Preview") }
                        IconButton(onClick = onOpen) { Icon(Icons.Default.OpenInNew, contentDescription = "Open") }
                        IconButton(onClick = onShare) { Icon(Icons.Default.Share, contentDescription = "Share") }
                        if (isPrivate) {
                            IconButton(onClick = onRename) {
                                Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename")
                            }
                            TextButton(onClick = onExport) {
                                Text("Export to Gallery", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete download")
                }
            }
        }
    }
}
