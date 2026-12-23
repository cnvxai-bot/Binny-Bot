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
            "<think>Check JNI exports first.\nVerify symbol hash.</think>\nFound 2 JNI bindings."
        )
        assertEquals("Found 2 JNI bindings.", closed.visibleContent)
        assertEquals("Check JNI exports first.\nVerify symbol hash.", closed.thinkingText)
        assertFalse(closed.isInsideUnclosedThink)

        val unclosed = MessageThinkingHelper.extractThinkingFromRaw(
            "<think>Still tracing RegisterNatives"
        )
        assertEquals("", unclosed.visibleContent)
        assertEquals("Still tracing RegisterNatives", unclosed.thinkingText)
        assertTrue(unclosed.isInsideUnclosedThink)
    }

    @Test
    fun thinkingActionLabel_roundTripsCleanly() {
        val encoded = MessageThinkingHelper.encodeThinkingAction("Step 1: parse DEX header")
        assertEquals("THINK:Step 1: parse DEX header", encoded)
        assertEquals("Step 1: parse DEX header", MessageThinkingHelper.decodeThinkingAction(encoded))
        assertNull(MessageThinkingHelper.decodeThinkingAction("OPEN_BOT:abc"))
        assertNull(MessageThinkingHelper.encodeThinkingAction("   "))
    }

    @Test
    fun openAiSseEvent_capturesReasoningAndContentDeltas() {
        val reasoningLine = """data: {"choices":[{"delta":{"reasoning_content":"Inspecting ELF"}}]}"""
        val reasoningEvent = OpenAiCompatibleService.parseSseEvent(reasoningLine)
        assertEquals("Inspecting ELF", reasoningEvent?.reasoningDelta)
        assertNull(reasoningEvent?.contentDelta)

        val contentLine = """data: {"choices":[{"delta":{"content":"Entry point is 0x1040."}}]}"""
        val contentEvent = OpenAiCompatibleService.parseSseEvent(contentLine)
        assertEquals("Entry point is 0x1040.", contentEvent?.contentDelta)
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
