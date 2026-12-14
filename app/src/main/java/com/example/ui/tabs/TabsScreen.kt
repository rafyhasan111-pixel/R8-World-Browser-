package com.example.ui.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.tabs.BrowserTab
import com.example.browser.tabs.TabsUiState
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8IncognitoAccent
import com.example.ui.theme.R8IncognitoSurface

@Composable
fun TabsScreen(
    tabsState: TabsUiState,
    onSelectTab: (String) -> Unit,
    onNewTab: (incognito: Boolean) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseAllTabs: (incognitoOnly: Boolean) -> Unit,
    onReopenClosed: () -> Unit,
    onSetGroup: (tabId: String, group: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showIncognitoOnly by remember { mutableStateOf(false) }
    var selectedGroup by remember { mutableStateOf("All") }
    var editingGroupForTab by remember { mutableStateOf<BrowserTab?>(null) }

    val baseTabs = tabsState.tabs.filter { if (showIncognitoOnly) it.isIncognito else !it.isIncognito }
    val groups = listOf("All") + baseTabs.map { it.groupName }.distinct()
    val visibleTabs = if (selectedGroup == "All") baseTabs else baseTabs.filter { it.groupName == selectedGroup }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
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
                    Text("Tab Manager", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "${tabsState.tabs.size} open • ${tabsState.activeWebViewCount} live WebViews in memory",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tabsState.recentlyClosed.isNotEmpty()) {
                        IconButton(
                            onClick = onReopenClosed,
                            modifier = Modifier.testTag("reopen_closed_tab_button")
                        ) {
                            Icon(Icons.Default.History, contentDescription = "Reopen recently closed tab")
                        }
                    }
                    IconButton(
                        onClick = { onCloseAllTabs(showIncognitoOnly) },
                        modifier = Modifier.testTag("close_all_tabs_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Close all tabs")
                    }
                }
            }

            // Mode & New Tab Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showIncognitoOnly,
                    onClick = { showIncognitoOnly = false; selectedGroup = "All" },
                    label = { Text("Standard (${tabsState.tabs.count { !it.isIncognito }})") }
                )
                FilterChip(
                    selected = showIncognitoOnly,
                    onClick = { showIncognitoOnly = true; selectedGroup = "All" },
                    label = { Text("Incognito (${tabsState.tabs.count { it.isIncognito }})") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = R8IncognitoAccent
                        )
                    }
                )
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = { onNewTab(showIncognitoOnly) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("new_tab_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (showIncognitoOnly) "Private" else "New Tab")
                }
            }

            // Group Chips
            if (groups.size > 2) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(groups) { grp ->
                        FilterChip(
                            selected = selectedGroup == grp,
                            onClick = { selectedGroup = grp },
                            label = { Text(grp) }
                        )
                    }
                }
            }

            if (visibleTabs.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            if (showIncognitoOnly) Icons.Default.VisibilityOff else Icons.Default.Language,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (showIncognitoOnly) "No Incognito tabs open" else "No tabs in this group",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedButton(onClick = { onNewTab(showIncognitoOnly) }) {
                            Text(if (showIncognitoOnly) "Open Incognito Tab" else "Create New Tab")
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 165.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visibleTabs, key = { it.id }) { tab ->
                        val isActive = tab.id == tabsState.activeTabId
                        val borderColor = when {
                            isActive && tab.isIncognito -> R8IncognitoAccent
                            isActive -> R8Cyan
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(if (isActive) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
                                .clickable { onSelectTab(tab.id) }
                                .testTag("tab_card_${tab.id}"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (tab.isIncognito) R8IncognitoSurface else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 2.dp, top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tab.title.ifBlank { "New Tab" },
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCloseTab(tab.id) },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Close tab", modifier = Modifier.size(16.dp))
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .padding(horizontal = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    val bmp = tab.previewBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Tab preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(10.dp),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                if (tab.isIncognito) Icons.Default.VisibilityOff else Icons.Default.Language,
                                                contentDescription = null,
                                                tint = if (tab.isIncognito) R8IncognitoAccent else R8Cyan
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = tab.url.ifBlank { "R8 World Home" },
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.8f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = tab.groupName,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(onClick = { editingGroupForTab = tab }) {
                                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Group", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(onClick = { onDuplicateTab(tab.id) }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Clone", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingGroupForTab?.let { target ->
        var groupText by remember(target.id) { mutableStateOf(target.groupName) }
        AlertDialog(
            onDismissRequest = { editingGroupForTab = null },
            title = { Text("Assign Tab Group") },
            text = {
                OutlinedTextField(
                    value = groupText,
                    onValueChange = { groupText = it },
                    label = { Text("Group Name (e.g. Work, Research)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSetGroup(target.id, groupText)
                    editingGroupForTab = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingGroupForTab = null }) { Text("Cancel") }
            }
        )
    }
}
