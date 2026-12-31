package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.domain.model.ChatMessage
import com.example.domain.model.EndpointConfig
import com.example.domain.model.MessageSenderType
import com.example.domain.model.StructuredTriageResult
import com.example.domain.validation.EndpointValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OpenAiModelsResult(
    val models: List<String>,
    val latencyMs: Long
)

class OpenAiCompatibleService(
    private val baseClient: OkHttpClient = OkHttpClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchAvailableModels(
        endpoint: EndpointConfig,
        apiKey: String?
    ): OpenAiModelsResult = withContext(Dispatchers.IO) {
        val url = EndpointValidator.resolveOpenAiModelsUrl(endpoint.baseUrl)
        val startNs = System.nanoTime()
        val request = buildBaseRequest(url, endpoint, apiKey)
            .get()
            .build()

        val client = clientFor(endpoint.timeoutMs)
        executeCancellable(client.newCall(request)).use { response ->
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(extractErrorMessage(response.code, response.message, bodyText))
            }
            val models = parseModelsResponse(bodyText)
            OpenAiModelsResult(models = models, latencyMs = elapsedMs)
        }
    }

    suspend fun streamChatReply(
        endpoint: EndpointConfig,
        apiKey: String?,
        systemInstruction: String,
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachedBitmap: Bitmap?,
        onPartialText: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (endpoint.modelName.isBlank()) {
            throw IllegalStateException("No model configured for ${endpoint.name}.")
        }

        val url = EndpointValidator.resolveOpenAiChatCompletionsUrl(endpoint.baseUrl)
        val messagesArray = buildMessagesJson(
            systemInstruction = systemInstruction,
            historyMessages = historyMessages,
            userPrompt = userPrompt,
            attachedImageDataUrl = attachedBitmap?.let(::encodeBitmapAsDataUrl)
        )

        val payload = JSONObject().apply {
            put("model", endpoint.modelName.trim())
            put("stream", true)
            put("messages", messagesArray)
        }

        val request = buildBaseRequest(url, endpoint, apiKey)
            .header("Accept", "text/event-stream, application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val client = clientFor(endpoint.timeoutMs)
        val result = executeCancellable(client.newCall(request)).use { response ->
            if (!response.isSuccessful) {
                val errorBody = response.body?.string().orEmpty()
                throw IOException(extractErrorMessage(response.code, response.message, errorBody))
            }

            val body = response.body ?: throw IOException("Empty response body from endpoint.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()

            if ("application/json" in contentType && "event-stream" !in contentType) {
                val rawJson = body.string()
                val text = parseNonStreamingContent(rawJson)
                if (text.isNotEmpty()) {
                    onPartialText(text)
                }
                text
            } else {
                val accumulated = StringBuilder()
                var isInReasoningBlock = false
                val source = body.source()
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val event = parseSseEvent(line) ?: continue
                    if (event.isDone) {
                        break
                    }
                    if (!event.reasoningDelta.isNullOrEmpty()) {
                        if (!isInReasoningBlock) {
                            accumulated.append("<think>")
                            isInReasoningBlock = true
                        }
                        accumulated.append(event.reasoningDelta)
                        onPartialText(accumulated.toString())
                    }
                    if (!event.contentDelta.isNullOrEmpty()) {
                        if (isInReasoningBlock) {
                            accumulated.append("</think>\n")
                            isInReasoningBlock = false
                        }
                        accumulated.append(event.contentDelta)
                        onPartialText(accumulated.toString())
                    }
                }
                if (isInReasoningBlock) {
                    accumulated.append("</think>\n")
                }
                if (accumulated.isEmpty()) {
                    throw IOException("Endpoint stream completed without text content.")
                }
                accumulated.toString()
            }
        }

        if (result.isBlank()) {
            throw IOException("${endpoint.name} returned an empty response.")
        }
        result
    }

    suspend fun generateStructuredTriage(
        endpoint: EndpointConfig,
        apiKey: String?,
        threadTitle: String,
        targetSnippet: String
    ): StructuredTriageResult = withContext(Dispatchers.IO) {
        if (endpoint.modelName.isBlank()) {
            throw IllegalStateException("No model configured for ${endpoint.name}.")
        }

        val url = EndpointValidator.resolveOpenAiChatCompletionsUrl(endpoint.baseUrl)
        val systemPrompt = "You are OpenCode Bot's Structured Review Assistant. " +
            "Respond strictly with valid JSON containing keys: " +
            "riskLevel (complexity/priority: one of LOW, MEDIUM, HIGH, CRITICAL), " +
            "summary (string), indicators (array of key findings/components), " +
            "recommendedBot (string), nextSteps (array of actionable coding or app-building steps)."
        val userPrompt = "Workspace Channel: $threadTitle\nTarget Snippet / Context:\n$targetSnippet"

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        val rawContent = try {
            requestTriageCompletion(
                url = url,
                endpoint = endpoint,
                apiKey = apiKey,
                messages = messages,
                useJsonObjectFormat = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            // Some OpenAI-compatible servers reject response_format: json_object with HTTP 400
            if (e.code == 400) {
                requestTriageCompletion(
                    url = url,
                    endpoint = endpoint,
                    apiKey = apiKey,
                    messages = messages,
                    useJsonObjectFormat = false
                )
            } else {
                throw e
            }
        }

        parseStructuredTriageJson(rawContent)
    }

    private suspend fun requestTriageCompletion(
        url: String,
        endpoint: EndpointConfig,
        apiKey: String?,
        messages: JSONArray,
        useJsonObjectFormat: Boolean
    ): String {
        val payload = JSONObject().apply {
            put("model", endpoint.modelName.trim())
            put("stream", false)
            put("messages", messages)
            if (useJsonObjectFormat) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
        }
        val request = buildBaseRequest(url, endpoint, apiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return executeCancellable(clientFor(endpoint.timeoutMs).newCall(request)).use { response ->
            val bodyText = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpStatusException(
                    code = response.code,
                    message = extractErrorMessage(response.code, response.message, bodyText)
                )
            }
            parseNonStreamingContent(bodyText)
        }
    }

    private fun buildBaseRequest(
        url: String,
        endpoint: EndpointConfig,
        apiKey: String?
    ): Request.Builder {
        val builder = Request.Builder().url(url)
        if (!apiKey.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        if (endpoint.headerKey.isNotBlank() && !endpoint.headerKey.equals("Authorization", ignoreCase = true)) {
            builder.header(endpoint.headerKey.trim(), "opencode-bot-client")
        }
        return builder
    }

    private fun clientFor(timeoutMs: Int): OkHttpClient {
        val connectMs = timeoutMs.coerceIn(1_000, 30_000).toLong()
        val readMs = timeoutMs.coerceIn(5_000, 120_000).toLong()
        return baseClient.newBuilder()
            .connectTimeout(connectMs, TimeUnit.MILLISECONDS)
            .readTimeout(readMs, TimeUnit.MILLISECONDS)
            .writeTimeout(connectMs, TimeUnit.MILLISECONDS)
            .build()
    }

    private suspend fun executeCancellable(call: Call): Response =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    private fun encodeBitmapAsDataUrl(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }

    private class HttpStatusException(val code: Int, message: String) : IOException(message)

    companion object {
        const val SSE_DONE_SENTINEL = "\u0000__BINNY_SSE_DONE__\u0000"

        internal fun buildMessagesJson(
            systemInstruction: String,
            historyMessages: List<ChatMessage>,
            userPrompt: String,
            attachedImageDataUrl: String?
        ): JSONArray {
            val array = JSONArray()
            if (systemInstruction.isNotBlank()) {
                array.put(
                    JSONObject()
                        .put("role", "system")
                        .put("content", systemInstruction.trim())
                )
            }
            historyMessages
                .filter { it.senderType == MessageSenderType.USER || it.senderType == MessageSenderType.BOT }
                .takeLast(20)
                .forEach { msg ->
                    val role = if (msg.senderType == MessageSenderType.USER) "user" else "assistant"
                    array.put(
                        JSONObject()
                            .put("role", role)
                            .put("content", msg.content)
                    )
                }

            val userMessageObj = JSONObject().put("role", "user")
            if (!attachedImageDataUrl.isNullOrBlank()) {
                val contentArray = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", userPrompt))
                    .put(
                        JSONObject()
                            .put("type", "image_url")
                            .put("image_url", JSONObject().put("url", attachedImageDataUrl))
                    )
                userMessageObj.put("content", contentArray)
            } else {
                userMessageObj.put("content", userPrompt)
            }
            array.put(userMessageObj)
            return array
        }

        internal data class SseEvent(
            val contentDelta: String? = null,
            val reasoningDelta: String? = null,
            val isDone: Boolean = false
        )

        internal fun parseSseEvent(line: String): SseEvent? {
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return null
            val payload = trimmed.removePrefix("data:").trim()
            if (payload.isEmpty()) return null
            if (payload == "[DONE]") return SseEvent(isDone = true)

            return runCatching {
                val root = JSONObject(payload)
                val choices = root.optJSONArray("choices") ?: return@runCatching null
                if (choices.length() == 0) return@runCatching null
                val first = choices.getJSONObject(0)
                val delta = first.optJSONObject("delta")
                val msg = first.optJSONObject("message")

                val content = (delta?.opt("content") as? String)
                    ?: (msg?.opt("content") as? String)
                val reasoning = (delta?.opt("reasoning_content") as? String)
                    ?: (delta?.opt("reasoning") as? String)
                    ?: (msg?.opt("reasoning_content") as? String)
                    ?: (msg?.opt("reasoning") as? String)

                if (content.isNullOrEmpty() && reasoning.isNullOrEmpty()) {
                    null
                } else {
                    SseEvent(contentDelta = content, reasoningDelta = reasoning)
                }
            }.getOrNull()
        }

        internal fun parseSseDataLine(line: String): String? {
            val event = parseSseEvent(line) ?: return null
            if (event.isDone) return SSE_DONE_SENTINEL
            return event.contentDelta
        }

        internal fun parseNonStreamingContent(rawJson: String): String {
            val root = JSONObject(rawJson)
            val choices = root.optJSONArray("choices")
                ?: throw IOException("Response JSON missing 'choices' array.")
            if (choices.length() == 0) {
                throw IOException("Response JSON returned empty 'choices'.")
            }
            val message = choices.getJSONObject(0).optJSONObject("message")
                ?: throw IOException("Response JSON missing 'message' object.")
            val reasoning = (message.opt("reasoning_content") as? String)
                ?: (message.opt("reasoning") as? String)
            val content = message.opt("content")
            val text = when (content) {
                is String -> content
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        val part = content.optJSONObject(i)
                        if (part?.optString("type") == "text") {
                            append(part.optString("text"))
                        }
                    }
                }
                null -> ""
                else -> ""
            }
            return if (!reasoning.isNullOrBlank()) {
                "<think>${reasoning.trim()}</think>\n$text"
            } else {
                text
            }
        }

        internal fun parseModelsResponse(rawJson: String): List<String> {
            val root = JSONObject(rawJson)
            val data = root.optJSONArray("data") ?: return emptyList()
            return buildList {
                for (i in 0 until data.length()) {
                    val id = data.optJSONObject(i)?.optString("id")?.trim().orEmpty()
                    if (id.isNotEmpty()) add(id)
                }
            }.distinct().sorted()
        }

        internal fun extractErrorMessage(code: Int, httpMessage: String, bodyText: String): String {
            val parsedError = runCatching {
                val root = JSONObject(bodyText)
                val err = root.opt("error")
                when (err) {
                    is JSONObject -> err.optString("message").takeIf { it.isNotBlank() }
                    is String -> err.takeIf { it.isNotBlank() }
                    null -> null
                    else -> root.optString("message").takeIf { it.isNotBlank() }
                }
            }.getOrNull()
            return if (!parsedError.isNullOrBlank()) {
                "HTTP $code: $parsedError"
            } else {
                "HTTP $code ${httpMessage.ifBlank { "Request failed" }}".trim()
            }
        }

        internal fun parseStructuredTriageJson(rawText: String): StructuredTriageResult {
            val cleaned = stripOptionalCodeFence(rawText)
            val json = JSONObject(cleaned)
            val indicatorsJson = json.optJSONArray("indicators")
            val indicators = buildList {
                if (indicatorsJson != null) {
                    for (i in 0 until indicatorsJson.length()) {
                        val value = indicatorsJson.optString(i).trim()
                        if (value.isNotEmpty()) add(value)
                    }
                }
            }
            val stepsJson = json.optJSONArray("nextSteps")
            val nextSteps = buildList {
                if (stepsJson != null) {
                    for (i in 0 until stepsJson.length()) {
                        val value = stepsJson.optString(i).trim()
                        if (value.isNotEmpty()) add(value)
                    }
                }
            }
            return StructuredTriageResult(
                riskLevel = json.optString("riskLevel", "MEDIUM").uppercase(),
                summary = json.optString("summary", "Analysis completed."),
                indicators = indicators,
                recommendedBot = json.optString("recommendedBot", "Assistant"),
                nextSteps = nextSteps
            )
        }

        private fun stripOptionalCodeFence(raw: String): String {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("```")) return trimmed
            val firstNewline = trimmed.indexOf('\n')
            if (firstNewline == -1) return trimmed
            val withoutOpening = trimmed.substring(firstNewline + 1)
            val closingIdx = withoutOpening.lastIndexOf("```")
            return if (closingIdx >= 0) {
                withoutOpening.substring(0, closingIdx).trim()
            } else {
                withoutOpening.trim()
            }
        }
    }
}
