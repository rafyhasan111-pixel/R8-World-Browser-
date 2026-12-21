package com.example.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.AiActionType
import com.example.browser.AiResponseState
import com.example.browser.AiUiState
import com.example.ui.theme.R8Cyan
import com.example.ui.theme.R8Error

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun R8AiSheet(
    aiState: AiUiState,
    currentPageTitle: String,
    currentPageUrl: String,
    onGrantConsent: () -> Unit,
    onRunAction: (AiActionType, String) -> Unit,
    onTargetLanguageChange: (String) -> Unit,
    onClearChat: () -> Unit,
    onDismiss: () -> Unit
) {
    var questionInput by remember { mutableStateOf("") }
    var customTextInput by remember(aiState.selectedText) { mutableStateOf(aiState.selectedText) }
    var showLangMenu by remember { mutableStateOf(false) }

    val languages = listOf("Bengali", "English", "Spanish", "French", "Arabic", "Hindi", "German", "Japanese")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = R8Cyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("R8 AI Assistant", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = currentPageTitle.ifBlank { currentPageUrl.ifBlank { "R8 World" } },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Row {
                    if (aiState.chatMessages.isNotEmpty()) {
                        IconButton(onClick = onClearChat) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear AI chat")
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close R8 AI")
                    }
                }
            }

            // Explicit Privacy Consent Gate before sending webpage text to cloud AI
            if (!aiState.hasUserConsentForCurrentSend) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_consent_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = R8Cyan)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Privacy Notice & Consent", style = MaterialTheme.typography.titleSmall)
                        }
                        Text(
                            text = "R8 AI only sends visible webpage text or your question to Google Gemini via Firebase AI Logic when you approve it. Incognito tabs are never stored in AI history.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onGrantConsent()
                                    aiState.pendingAction?.let { pending ->
                                        onRunAction(
                                            pending,
                                            aiState.pendingInput.ifBlank { questionInput.ifBlank { customTextInput } }
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("ai_consent_allow_button")
                            ) {
                                Text("Allow & Continue")
                            }
                            TextButton(onClick = onDismiss) {
                                Text("Not Now")
                            }
                        }
                    }
                }
            }

            // Quick Actions + Translate Language Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Smart Page Actions", style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { showLangMenu = true }) {
                        Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aiState.targetLanguage)
                    }
                    DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                        languages.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang) },
                                onClick = {
                                    onTargetLanguageChange(lang)
                                    showLangMenu = false
                                }
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    AiActionType.SUMMARIZE,
                    AiActionType.KEY_POINTS,
                    AiActionType.SIMPLIFY,
                    AiActionType.TRANSLATE
                ).forEach { action ->
                    AssistChip(
                        onClick = { onRunAction(action, "") },
                        label = { Text(action.label) },
                        modifier = Modifier.testTag("ai_chip_${action.name.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = customTextInput,
                onValueChange = { customTextInput = it },
                label = { Text("Optional excerpt to explain or rewrite") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (customTextInput.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onRunAction(AiActionType.EXPLAIN, customTextInput) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Explain Excerpt") }
                    OutlinedButton(
                        onClick = { onRunAction(AiActionType.REWRITE, customTextInput) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Rewrite Text") }
                }
            }

            // Multi-turn Chat History
            if (aiState.chatMessages.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    aiState.chatMessages.forEach { msg ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (msg.isUser) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (msg.isUser) "You" else "R8 AI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = R8Cyan
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Active Response Display
            when (val resp = aiState.responseState) {
                AiResponseState.Idle -> Unit
                AiResponseState.Loading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("R8 AI is analyzing the webpage...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AiResponseState.Streaming -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resp.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is AiResponseState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_response_card")
                    ) {
                        Text(
                            text = resp.text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
                is AiResponseState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = R8Error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resp.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = R8Error,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Ask Anything Question Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = { questionInput = it },
                    placeholder = { Text("Ask a question about this page...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_question_input")
                )
                IconButton(
                    onClick = {
                        if (questionInput.isNotBlank()) {
                            val q = questionInput.trim()
                            questionInput = ""
                            onRunAction(AiActionType.ASK, q)
                        }
                    },
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send question to R8 AI",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
