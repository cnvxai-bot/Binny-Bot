package com.example

import com.example.data.ai.AgentToolProtocol
import com.example.data.local.PreferencesRepository
import com.example.domain.model.BotThread
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OrchestrationAndSectionsTest {

    private fun sampleBot(
        id: String,
        title: String,
        role: String,
        assignedSection: String? = null
    ) = BotThread(
        id = id,
        title = title,
        roleLabel = role,
        avatarShape = BotAvatarShape.CIRCLE,
        accentHex = 0xFFFF3E30L,
        isFeatured = false,
        isGroup = false,
        systemInstruction = "Test",
        timestampLabel = "Today",
        lastPreview = "",
        sortOrder = 0,
        assignedSection = assignedSection
    )

    @Test
    fun resolveBotSection_respectsExplicitOverrideAndValidatesCustomSections() {
        val customSections = setOf("Android Crackmes")
        val explicitBuiltIn = sampleBot(
            id = "b1",
            title = "SmaliHelper",
            role = "Smali",
            assignedSection = WorkspaceSections.CLEAN_ROOM
        )
        assertEquals(
            WorkspaceSections.CLEAN_ROOM,
            resolveBotSection(explicitBuiltIn, customSections)
        )

        val explicitCustom = sampleBot(
            id = "b2",
            title = "Patcher",
            role = "Custom",
            assignedSection = "Android Crackmes"
        )
        assertEquals("Android Crackmes", resolveBotSection(explicitCustom, customSections))

        // If custom section was deleted, fall back cleanly to heuristic/unassigned
        val deletedCustomFallback = sampleBot(
            id = "b3",
            title = "HexProbe",
            role = "APK & ELF Analyzer",
            assignedSection = "Deleted Section"
        )
        assertEquals(
            WorkspaceSections.REVERSE_ENGINEERING,
            resolveBotSection(deletedCustomFallback, customSections)
        )
    }

    @Test
    fun preferencesRepository_encodesAndDecodesSectionAssignmentsRoundTrip() {
        val input = linkedMapOf(
            "reverse-engineering" to "Reverse Engineering",
            "bot-123" to "Malware Triage",
            "pr-reviewer" to "Unassigned"
        )
        val encoded = PreferencesRepository.encodeAssignments(input)
        val decoded = PreferencesRepository.decodeAssignments(encoded)
        assertEquals(input, decoded)
        assertEquals(emptyMap<String, String>(), PreferencesRepository.decodeAssignments("not-json"))
    }

    @Test
    fun agentToolProtocol_extractsDelegateToBotAndBuildsSectionAwarePrompt() {
        val raw = """
            Let me delegate DEX string inspection to Smali.
            <tool_call>{"tool":"delegate_to_bot","args":{"bot":"Smali","task":"Inspect apk/classes.dex strings","sharedFile":"apk_report.txt"}}</tool_call>
        """.trimIndent()

        val call = AgentToolProtocol.extractToolCall(raw)
        assertNotNull(call)
        assertEquals("delegate_to_bot", call!!.tool)
        assertEquals("Smali", call.args["bot"])
        assertEquals("Inspect apk/classes.dex strings", call.args["task"])
        assertEquals("apk_report.txt", call.args["sharedFile"])
        assertEquals("Delegating to Smali…", AgentToolProtocol.describeToolStart(call))

        val prompt = AgentToolProtocol.buildAugmentedSystemInstruction(
            baseInstruction = "You are Lead RE.",
            botTitle = "Lead RE",
            memories = emptyList(),
            workspaceListing = "apk/classes.dex",
            existingBots = listOf(
                sampleBot("smali", "Smali", "Bytecode", assignedSection = "Native Lab")
            ),
            allowSpawningAndHelpers = true,
            customSections = setOf("Native Lab")
        )
        assertTrue(prompt.contains("delegate_to_bot"))
        assertTrue(prompt.contains("section=Native Lab"))
        assertTrue(prompt.contains("spawn_bot: args {name, role?, section?, instruction, initialMessage?}"))
    }
}
