package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "R8AiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

enum class AiActionType(val label: String) {
    SUMMARIZE("Summarize Page"),
    KEY_POINTS("Extract Key Points"),
    SIMPLIFY("Simplify Article"),
    TRANSLATE("Translate Content"),
    EXPLAIN("Explain Selection"),
    REWRITE("Rewrite Text"),
    ASK("Ask About Page")
}

data class AiChatMessage(
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

class AiAssistantRepository {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are R8 AI, the built-in browser assistant inside R8 World. " +
                        "Be concise, accurate, structured, and helpful. Never fabricate URLs or facts not present in the provided webpage context."
                )
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamAction(
        action: AiActionType,
        pageTitle: String,
        pageUrl: String,
        pageText: String,
        customInput: String,
        targetLanguage: String,
        chatHistory: List<AiChatMessage>
    ): Flow<String> = flow {
        val firebaseAvailable = runCatching { FirebaseApp.getInstance() }.isSuccess
        if (!firebaseAvailable) {
            throw IllegalStateException(
                "R8 AI requires Firebase configuration (google-services.json), which is excluded when exporting to GitHub. Generate the APK from AI Studio's menu (or add google-services.json) to enable R8 AI."
            )
        }
        val clippedContext = pageText.take(12_000)
        val prompt = buildPrompt(action, pageTitle, pageUrl, clippedContext, customInput, targetLanguage)

        val historyContents: List<Content> = sanitizeChatHistory(chatHistory.takeLast(8)).map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                text(msg.text)
            }
        }

        val fullReply = runWithFallback { model ->
            val accumulated = StringBuilder()
            val stream = if (historyContents.isNotEmpty() && action == AiActionType.ASK) {
                model.startChat(history = historyContents).sendMessageStream(prompt)
            } else {
                model.generateContentStream(prompt)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (fullReply.isBlank()) {
            throw IllegalStateException("R8 AI returned an empty response.")
        }
    }

    internal companion object {
        fun sanitizeChatHistory(messages: List<AiChatMessage>): List<AiChatMessage> {
            val cleaned = mutableListOf<AiChatMessage>()
            for (msg in messages) {
                if (msg.text.isBlank()) continue
                if (cleaned.isEmpty()) {
                    if (msg.isUser) cleaned.add(msg)
                } else if (cleaned.last().isUser != msg.isUser) {
                    cleaned.add(msg)
                }
            }
            while (cleaned.isNotEmpty() && cleaned.last().isUser) {
                cleaned.removeAt(cleaned.lastIndex)
            }
            return cleaned
        }
    }

    private fun buildPrompt(
        action: AiActionType,
        title: String,
        url: String,
        contextText: String,
        customInput: String,
        targetLanguage: String
    ): String {
        val header = "Webpage Title: $title\nWebpage URL: $url\n\nWebpage Content:\n$contextText\n\n"
        return when (action) {
            AiActionType.SUMMARIZE ->
                "${header}Provide a crisp, structured summary of this webpage with a 2-sentence TL;DR followed by 4-6 bullet highlights."
            AiActionType.KEY_POINTS ->
                "${header}Extract the key takeaways, facts, numbers, and action items from this webpage as concise bullets."
            AiActionType.SIMPLIFY ->
                "${header}Rewrite and explain the main ideas of this article in plain, easy-to-understand language suitable for a quick read."
            AiActionType.TRANSLATE ->
                "${header}Translate the core content and headings of this webpage accurately into $targetLanguage while preserving meaning."
            AiActionType.EXPLAIN ->
                "${header}Explain this specific excerpt or topic clearly in context:\n\"$customInput\""
            AiActionType.REWRITE ->
                "${header}Rewrite the following text to be clearer, polished, and concise:\n\"$customInput\""
            AiActionType.ASK ->
                "${header}User question about this webpage: $customInput"
        }
    }
}
