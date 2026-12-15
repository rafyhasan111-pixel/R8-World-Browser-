package com.example.ui.developer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.DevToolsUiState
import com.example.developer.R8_SOURCE_GUARD_MESSAGE
import com.example.ui.components.formatBytes
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Error
import com.example.ui.theme.R8Success
import kotlinx.coroutines.delay

private const val MAX_CODE_PREVIEW_CHARS = 28_000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperToolkitSheet(
    currentUrl: String,
    devState: DevToolsUiState,
    onInspect: (includeLiveDom: Boolean) -> Unit,
    onTestDoh: (host: String) -> Unit,
    onDownloadHtml: (htmlContent: String, pageUrl: String, onResult: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0=HTML Source, 1=JSON, 2=SSL/DNS, 3=Responsive/DOM
    var customJsonInput by remember { mutableStateOf("") }
    var dohHost by remember(currentUrl) {
        mutableStateOf(
            runCatching { android.net.Uri.parse(currentUrl).host }.getOrNull().orEmpty().ifBlank { "example.com" }
        )
    }
    var responsiveWidthDp by remember { mutableIntStateOf(375) }
    var actionFeedback by remember(currentUrl) { mutableStateOf<String?>(null) }
    var justCopied by remember { mutableStateOf(false) }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(2200L)
            justCopied = false
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = R8Cyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("R8 Developer Toolkit", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = currentUrl.ifBlank { "No active webpage" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(onClick = { onInspect(false) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh source inspection")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close DevTools")
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Complete page source (HTML with embedded CSS & JS) is kept unified in HTML format so you can copy or download the full .html file directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("HTML Source", "JSON", "SSL & DNS", "Responsive & DOM").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(label) },
                        modifier = Modifier.testTag("devtools_tab_$idx")
                    )
                }
            }

            if (devState.isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Building unified HTML source and inspecting response...")
                }
            }

            devState.error?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = R8Error.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = R8Error, modifier = Modifier.padding(12.dp))
                }
            }

            val res = devState.inspectionResult
            when (selectedTab) {
                0 -> {
                    if (res != null) {
                        if (res.isR8Protected) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = R8Error.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, R8Error.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                    .testTag("devtools_r8_guard_banner")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Shield, contentDescription = null, tint = R8Error)
                                        Text(
                                            text = "R8 Protected Source Notice",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = R8Error,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = res.rawHtmlSource.ifBlank { R8_SOURCE_GUARD_MESSAGE },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.testTag("devtools_r8_guard_text")
                                    )
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricPill("HTTP ${res.statusCode}", R8Success)
                                MetricPill("${res.latencyMs} ms", R8Cyan)
                                MetricPill(formatBytes(res.contentLengthBytes), R8Cyan)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val html = res.rawHtmlSource
                                        if (html.isBlank()) {
                                            actionFeedback = "No HTML code available to copy."
                                        } else {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            clipboard.setPrimaryClip(ClipData.newPlainText("R8 World HTML Source", html))
                                            justCopied = true
                                            actionFeedback = "Complete HTML code copied to clipboard (${formatBytes(res.contentLengthBytes)})."
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("devtools_copy_html_button")
                                ) {
                                    Icon(
                                        imageVector = if (justCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                        contentDescription = "Copy HTML code",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (justCopied) "Copied!" else "Copy HTML")
                                }

                                FilledTonalButton(
                                    onClick = {
                                        onDownloadHtml(res.rawHtmlSource, res.url) { resultMsg ->
                                            actionFeedback = resultMsg
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("devtools_download_html_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "Download HTML file",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download HTML")
                                }
                            }

                            actionFeedback?.let { msg ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = R8Cyan.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("devtools_action_feedback")
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = R8Cyan,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }

                            val fullHtml = res.rawHtmlSource
                            Text("HTML Source Code (Complete HTML Format)", style = MaterialTheme.typography.titleSmall)
                            if (fullHtml.length > MAX_CODE_PREVIEW_CHARS) {
                                Text(
                                    text = "Previewing first $MAX_CODE_PREVIEW_CHARS of ${fullHtml.length} chars — Copy HTML or Download HTML exports the full file.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            CodeBlockViewer(
                                text = fullHtml.take(MAX_CODE_PREVIEW_CHARS).ifBlank { "No raw source body captured." },
                                maxHeightDp = 280,
                                modifier = Modifier.testTag("devtools_html_code_viewer")
                            )

                            if (res.headers.isNotEmpty()) {
                                Text("Response Headers (${res.headers.size})", style = MaterialTheme.typography.titleSmall)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    res.headers.entries.take(14).forEach { (k, v) ->
                                        Text("$k: $v", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (res?.isR8Protected == true) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = R8Error.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = R8_SOURCE_GUARD_MESSAGE,
                                style = MaterialTheme.typography.bodyMedium,
                                color = R8Error,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        val autoJson = res?.formattedJson
                        if (!autoJson.isNullOrBlank()) {
                            Text("Detected Response JSON", style = MaterialTheme.typography.titleSmall)
                            CodeBlockViewer(autoJson.take(MAX_CODE_PREVIEW_CHARS), maxHeightDp = 240)
                        } else {
                            Text(
                                "Current webpage is not raw JSON. Paste any JSON payload below to format and validate it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = customJsonInput,
                            onValueChange = { customJsonInput = it },
                            label = { Text("JSON Formatter / Validator") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (customJsonInput.isNotBlank()) {
                            val pretty = remember(customJsonInput) {
                                runCatching {
                                    val t = customJsonInput.trim()
                                    if (t.startsWith("[")) org.json.JSONArray(t).toString(2)
                                    else org.json.JSONObject(t).toString(2)
                                }.getOrElse { "Invalid JSON: ${it.localizedMessage}" }
                            }
                            CodeBlockViewer(pretty, maxHeightDp = 200)
                        }
                    }
                }

                2 -> {
                    val ssl = res?.sslDetails
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = R8Success)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("TLS / SSL Certificate Inspector", style = MaterialTheme.typography.titleSmall)
                            }
                            if (ssl != null) {
                                Text("Protocol: ${ssl.tlsProtocol}", style = MaterialTheme.typography.labelMedium, color = R8Cyan)
                                Text("Cipher: ${ssl.cipherSuite}", style = MaterialTheme.typography.bodySmall)
                                Text("Subject: ${ssl.subject}", style = MaterialTheme.typography.bodySmall)
                                Text("Issuer: ${ssl.issuer}", style = MaterialTheme.typography.bodySmall)
                                Text("Valid: ${ssl.validFrom} -> ${ssl.validUntil}", style = MaterialTheme.typography.bodySmall)
                                Text("SHA-256: ${ssl.sha256Fingerprint}", style = MaterialTheme.typography.labelSmall)
                            } else {
                                Text("No TLS handshake details available (open an HTTPS site and refresh).", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = dohHost,
                            onValueChange = { dohHost = it },
                            label = { Text("DoH DNS Lookup Host") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { onTestDoh(dohHost) }) {
                            Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Query")
                        }
                    }

                    devState.dohResult?.let { doh ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("DoH Server: ${doh.server} (${doh.latencyMs} ms)", style = MaterialTheme.typography.labelMedium, color = R8Cyan)
                                if (doh.error != null) {
                                    Text("Error: ${doh.error}", style = MaterialTheme.typography.bodySmall, color = R8Error)
                                } else {
                                    Text(
                                        text = if (doh.resolvedIps.isEmpty()) "No A records returned" else "Resolved IPs: ${doh.resolvedIps.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(375 to "Mobile", 768 to "Tablet", 1280 to "Desktop").forEach { (w, label) ->
                            FilterChip(
                                selected = responsiveWidthDp == w,
                                onClick = { responsiveWidthDp = w },
                                label = { Text("$label (${w}px)") }
                            )
                        }
                    }

                    val targetScale = when (responsiveWidthDp) {
                        375 -> 1f
                        768 -> 0.72f
                        else -> 0.52f
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, R8Cyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Responsive Breakpoint Simulation: ${responsiveWidthDp}px", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Preview ratio: ${(targetScale * 100).toInt()}% • Use Desktop Site Mode in Browser Tools for full desktop User-Agent & wide viewport rendering.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onInspect(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capture_live_dom_button")
                    ) {
                        Text("Capture Live DOM Snapshot (User-Triggered)")
                    }

                    if (devState.liveDomStatsJson.isNotBlank()) {
                        Text("Live Rendered DOM Metrics", style = MaterialTheme.typography.titleSmall)
                        CodeBlockViewer(devState.liveDomStatsJson, maxHeightDp = 220)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MetricPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CodeBlockViewer(
    text: String,
    maxHeightDp: Int = 260,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp, max = maxHeightDp.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .padding(10.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
