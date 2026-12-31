package com.example

import com.example.data.ai.OpenAiCompatibleService
import com.example.domain.model.MessageThinkingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessageThinkingAndSseTest {

    @Test
    fun extractThinkingFromRaw_handlesClosedUnclosedAndPlainReplies() {
        val plain = MessageThinkingHelper.extractThinkingFromRaw("Simple answer.")
        assertEquals("Simple answer.", plain.visibleContent)
        assertNull(plain.thinkingText)
        assertFalse(plain.isInsideUnclosedThink)

        val closed = MessageThinkingHelper.extractThinkingFromRaw(
            "<think>Check state hoisting first.\nVerify UI recomposition.</think>\nFound 2 Compose state issues."
        )
        assertEquals("Found 2 Compose state issues.", closed.visibleContent)
        assertEquals("Check state hoisting first.\nVerify UI recomposition.", closed.thinkingText)
        assertFalse(closed.isInsideUnclosedThink)

        val unclosed = MessageThinkingHelper.extractThinkingFromRaw(
            "<think>Still drafting repository contract"
        )
        assertEquals("", unclosed.visibleContent)
        assertEquals("Still drafting repository contract", unclosed.thinkingText)
        assertTrue(unclosed.isInsideUnclosedThink)
    }

    @Test
    fun thinkingActionLabel_roundTripsCleanly() {
        val encoded = MessageThinkingHelper.encodeThinkingAction("Step 1: design Compose layout")
        assertEquals("THINK:Step 1: design Compose layout", encoded)
        assertEquals("Step 1: design Compose layout", MessageThinkingHelper.decodeThinkingAction(encoded))
        assertNull(MessageThinkingHelper.decodeThinkingAction("OPEN_BOT:abc"))
        assertNull(MessageThinkingHelper.encodeThinkingAction("   "))
    }

    @Test
    fun openAiSseEvent_capturesReasoningAndContentDeltas() {
        val reasoningLine = """data: {"choices":[{"delta":{"reasoning_content":"Reviewing layout"}}]}"""
        val reasoningEvent = OpenAiCompatibleService.parseSseEvent(reasoningLine)
        assertEquals("Reviewing layout", reasoningEvent?.reasoningDelta)
        assertNull(reasoningEvent?.contentDelta)

        val contentLine = """data: {"choices":[{"delta":{"content":"Use Scaffold with padding."}}]}"""
        val contentEvent = OpenAiCompatibleService.parseSseEvent(contentLine)
        assertEquals("Use Scaffold with padding.", contentEvent?.contentDelta)
        assertNull(contentEvent?.reasoningDelta)

        val doneEvent = OpenAiCompatibleService.parseSseEvent("data: [DONE]")
        assertEquals(true, doneEvent?.isDone)
    }

    @Test
    fun openAiNonStreamingJson_wrapsReasoningInThinkBlock() {
        val rawJson = """
            {
              "choices": [
                {
                  "message": {
                    "reasoning_content": "Matched AES-256-GCM S-box.",
                    "content": "The library uses AES-GCM encryption."
                  }
                }
              ]
            }
        """.trimIndent()
        val parsed = OpenAiCompatibleService.parseNonStreamingContent(rawJson)
        val split = MessageThinkingHelper.extractThinkingFromRaw(parsed)
        assertEquals("Matched AES-256-GCM S-box.", split.thinkingText)
        assertEquals("The library uses AES-GCM encryption.", split.visibleContent)
    }
}
