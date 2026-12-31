package com.example

import com.example.data.ai.OpenAiCompatibleService
import com.example.domain.model.ChatMessage
import com.example.domain.model.MessageSenderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpenAiCompatibleServiceTest {

    @Test
    fun parseSseDataLine_whenValidDelta_returnsContent() {
        val line = """data: {"choices":[{"delta":{"content":"Hello "}}]}"""
        assertEquals("Hello ", OpenAiCompatibleService.parseSseDataLine(line))
    }

    @Test
    fun parseSseDataLine_whenDoneSentinel_returnsSentinel() {
        assertEquals(
            OpenAiCompatibleService.SSE_DONE_SENTINEL,
            OpenAiCompatibleService.parseSseDataLine("data: [DONE]")
        )
    }

    @Test
    fun parseSseDataLine_whenCommentOrEmpty_returnsNull() {
        assertNull(OpenAiCompatibleService.parseSseDataLine(": keep-alive"))
        assertNull(OpenAiCompatibleService.parseSseDataLine(""))
    }

    @Test
    fun parseModelsResponse_sortsAndDeduplicatesIds() {
        val json = """{"data":[{"id":"llama3.2"},{"id":"gpt-4o-mini"},{"id":"llama3.2"}]}"""
        assertEquals(
            listOf("gpt-4o-mini", "llama3.2"),
            OpenAiCompatibleService.parseModelsResponse(json)
        )
    }

    @Test
    fun parseNonStreamingContent_extractsMessageText() {
        val json = """{"choices":[{"message":{"role":"assistant","content":"CFG patched."}}]}"""
        assertEquals("CFG patched.", OpenAiCompatibleService.parseNonStreamingContent(json))
    }

    @Test
    fun extractErrorMessage_parsesOpenAiErrorObject() {
        val json = """{"error":{"message":"Incorrect API key provided","type":"invalid_request_error"}}"""
        assertEquals(
            "HTTP 401: Incorrect API key provided",
            OpenAiCompatibleService.extractErrorMessage(401, "Unauthorized", json)
        )
    }

    @Test
    fun parseStructuredTriageJson_handlesOptionalMarkdownFence() {
        val fenced = """
            ```json
            {"riskLevel":"high","summary":"Missing error handling on HTTP call","indicators":["Unchecked response body"],"recommendedBot":"Code Architect","nextSteps":["Wrap call in runCatching"]}
            ```
        """.trimIndent()

        val result = OpenAiCompatibleService.parseStructuredTriageJson(fenced)
        assertEquals("HIGH", result.riskLevel)
        assertEquals("Missing error handling on HTTP call", result.summary)
        assertEquals(listOf("Unchecked response body"), result.indicators)
        assertEquals("Code Architect", result.recommendedBot)
        assertEquals(listOf("Wrap call in runCatching"), result.nextSteps)
    }

    @Test
    fun buildMessagesJson_mapsRolesAndSystemInstruction() {
        val history = listOf(
            ChatMessage(
                threadId = "t1",
                senderType = MessageSenderType.USER,
                senderName = "You",
                accentHex = 0xFF000000,
                content = "Check MainActivity"
            ),
            ChatMessage(
                threadId = "t1",
                senderType = MessageSenderType.STATUS_CARD,
                senderName = "Guard",
                accentHex = 0xFF000000,
                content = "Ignored status card"
            ),
            ChatMessage(
                threadId = "t1",
                senderType = MessageSenderType.BOT,
                senderName = "Chief",
                accentHex = 0xFF000000,
                content = "Looks clean."
            )
        )

        val arr = OpenAiCompatibleService.buildMessagesJson(
            systemInstruction = "Be concise.",
            historyMessages = history,
            userPrompt = "Next?",
            attachedImageDataUrl = null
        )

        assertEquals(4, arr.length())
        assertEquals("system", arr.getJSONObject(0).getString("role"))
        assertEquals("user", arr.getJSONObject(1).getString("role"))
        assertEquals("assistant", arr.getJSONObject(2).getString("role"))
        assertEquals("user", arr.getJSONObject(3).getString("role"))
        assertEquals("Next?", arr.getJSONObject(3).getString("content"))
    }
}
