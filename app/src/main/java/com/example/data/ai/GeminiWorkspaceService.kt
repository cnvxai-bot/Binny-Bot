package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.model.ChatMessage
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.MessageSenderType
import com.example.domain.model.StructuredTriageResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiWorkspaceService"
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

class GeminiWorkspaceService {

    private val triageSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "riskLevel" to Schema.enumeration(
                    values = listOf("LOW", "MEDIUM", "HIGH", "CRITICAL"),
                    description = "Assessed task complexity or priority level"
                ),
                "summary" to Schema.string(
                    description = "Concise 1-2 sentence technical or project assessment"
                ),
                "indicators" to Schema.array(
                    items = Schema.string(),
                    description = "Key findings, patterns, or components observed"
                ),
                "recommendedBot" to Schema.string(
                    description = "Best specialist bot to handle next steps"
                ),
                "nextSteps" to Schema.array(
                    items = Schema.string(),
                    description = "Ordered actionable coding, app-building, or follow-up steps"
                )
            )
        )
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstructionText) }
    )

    private fun createTriageModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = triageSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(
                "You are OpenCode Bot's automated Structured Review Assistant. " +
                    "Inspect the provided question, code snippet, app idea, or conversation context and return a concise JSON review report."
            )
        }
    )

    private val primaryTriageModel: GenerativeModel by lazy {
        createTriageModel(
            modelName = GeminiModelTier.HYDROGEN_BALANCED.modelId,
            level = ThinkingLevel.LOW
        )
    }

    private val fallbackTriageModel: GenerativeModel by lazy {
        createTriageModel(
            modelName = GeminiModelTier.FLASH_LITE_FAST.modelId,
            level = ThinkingLevel.MINIMAL
        )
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatReply(
        systemInstruction: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        preferredTier: GeminiModelTier,
        onPartialText: (String) -> Unit
    ): String {
        val chatHistory: List<Content> = historyMessages
            .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
            .takeLast(20)
            .map { msg ->
                val role = if (msg.senderType == MessageSenderType.USER) "user" else "model"
                content(role) { text(msg.content) }
            }

        val inputContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(userPrompt)
        }

        val primaryModel by lazy {
            when (preferredTier) {
                GeminiModelTier.HYDROGEN_BALANCED -> createChatModel(
                    modelName = GeminiModelTier.HYDROGEN_BALANCED.modelId,
                    level = ThinkingLevel.LOW,
                    systemInstructionText = systemInstruction
                )
                GeminiModelTier.FLASH_LITE_FAST -> createChatModel(
                    modelName = GeminiModelTier.FLASH_LITE_FAST.modelId,
                    level = ThinkingLevel.MINIMAL,
                    systemInstructionText = systemInstruction
                )
            }
        }

        val fallbackModel by lazy {
            createChatModel(
                modelName = GeminiModelTier.FLASH_LITE_FAST.modelId,
                level = ThinkingLevel.MINIMAL,
                systemInstructionText = systemInstruction
            )
        }

        val fullText = if (preferredTier == GeminiModelTier.FLASH_LITE_FAST) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                collectChatStream(primaryModel, chatHistory, inputContent, onPartialText)
            }
        } else {
            runWithFallback(primaryModel, fallbackModel) { model ->
                collectChatStream(model, chatHistory, inputContent, onPartialText)
            }
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return fullText
    }

    private suspend fun collectChatStream(
        model: GenerativeModel,
        history: List<Content>,
        inputContent: Content,
        onPartialText: (String) -> Unit
    ): String {
        val chat = model.startChat(history = history)
        val buffer = StringBuilder()
        chat.sendMessageStream(inputContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onPartialText(buffer.toString())
            }
        }
        return buffer.toString()
    }

    suspend fun generateStructuredTriage(
        threadTitle: String,
        targetSnippet: String,
        preferredTier: GeminiModelTier
    ): StructuredTriageResult {
        val prompt = """
            Workspace Channel: $threadTitle
            Target Snippet / Context:
            $targetSnippet
        """.trimIndent()

        val jsonString = if (preferredTier == GeminiModelTier.FLASH_LITE_FAST) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                collectTriageJson(fallbackTriageModel, prompt)
            }
        } else {
            runWithFallback(primaryTriageModel, fallbackTriageModel) { model ->
                collectTriageJson(model, prompt)
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned empty triage JSON.")
        }

        val json = JSONObject(jsonString)
        val indicatorsJson = json.optJSONArray("indicators")
        val indicators = buildList {
            if (indicatorsJson != null) {
                for (i in 0 until indicatorsJson.length()) {
                    add(indicatorsJson.getString(i))
                }
            }
        }
        val stepsJson = json.optJSONArray("nextSteps")
        val nextSteps = buildList {
            if (stepsJson != null) {
                for (i in 0 until stepsJson.length()) {
                    add(stepsJson.getString(i))
                }
            }
        }

        return StructuredTriageResult(
            riskLevel = json.optString("riskLevel", "MEDIUM"),
            summary = json.optString("summary", "Analysis completed."),
            indicators = indicators,
            recommendedBot = json.optString("recommendedBot", "Assistant"),
            nextSteps = nextSteps
        )
    }

    private suspend fun collectTriageJson(
        model: GenerativeModel,
        prompt: String
    ): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }
}
