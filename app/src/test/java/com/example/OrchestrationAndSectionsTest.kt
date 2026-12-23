package com.example

import com.example.data.ai.AgentToolProtocol
import com.example.data.local.PreferencesRepository
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.BotThread
import com.example.domain.model.EndpointConfig
import com.example.domain.model.EndpointType
import com.example.domain.model.EngineSource
import com.example.domain.model.GEMINI_OVERRIDE_PREFIX
import com.example.domain.model.GeminiModelTier
import com.example.domain.model.SectionWorkflow
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.resolveBotEngine
import com.example.domain.model.resolveBotSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun resolveBotEngine_followsBotOverrideThenSectionRouteThenGlobalDefault() {
        val groq = EndpointConfig(
            id = "ep-groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            timeoutMs = 15_000,
            headerKey = "Authorization",
            isEnabled = true,
            type = EndpointType.OPENAI_COMPATIBLE,
            modelName = "llama-3.3-70b-versatile"
        )
        val localOllama = EndpointConfig(
            id = "ep-ollama",
            name = "Ollama",
            baseUrl = "http://127.0.0.1:11434/v1",
            timeoutMs = 30_000,
            headerKey = "Authorization",
            isEnabled = true,
            type = EndpointType.OPENAI_COMPATIBLE,
            modelName = "qwen2.5-coder:7b"
        )
        val customSections = setOf("Native Lab")
        val workflows = mapOf(
            "Native Lab" to SectionWorkflow(
                sectionName = "Native Lab",
                description = "JNI analysis",
                workflowInstruction = "Verify ELF headers first.",
                defaultEndpointId = localOllama.id
            )
        )
        val endpoints = listOf(groq, localOllama)

        // 1. Explicit bot OpenAI profile override beats section route and global default
        val overriddenBot = sampleBot("b1", "Patcher", "Custom", assignedSection = "Native Lab")
            .copy(assignedEndpointId = groq.id)
        val resolvedOverride = resolveBotEngine(
            thread = overriddenBot,
            endpoints = endpoints,
            sectionWorkflows = workflows,
            customSections = customSections,
            globalActiveOpenAiId = null,
            globalGeminiTier = GeminiModelTier.HYDROGEN_BALANCED
        )
        assertEquals(EngineSource.BOT_OVERRIDE, resolvedOverride.source)
        assertEquals("ep-groq", resolvedOverride.openAiEndpoint?.id)
        assertTrue(resolvedOverride.isCustomOpenAi)

        // 2. Explicit Gemini tier override beats section OpenAI route
        val geminiOverrideBot = sampleBot("b2", "Auditor", "Custom", assignedSection = "Native Lab")
            .copy(assignedEndpointId = "${GEMINI_OVERRIDE_PREFIX}${GeminiModelTier.FLASH_LITE_FAST.name}")
        val resolvedGemini = resolveBotEngine(
            thread = geminiOverrideBot,
            endpoints = endpoints,
            sectionWorkflows = workflows,
            customSections = customSections,
            globalActiveOpenAiId = groq.id,
            globalGeminiTier = GeminiModelTier.HYDROGEN_BALANCED
        )
        assertEquals(EngineSource.BOT_OVERRIDE, resolvedGemini.source)
        assertFalse(resolvedGemini.isCustomOpenAi)
        assertEquals(GeminiModelTier.FLASH_LITE_FAST, resolvedGemini.geminiTier)

        // 3. No bot override -> inherits section workflow route
        val sectionBot = sampleBot("b3", "SoTracer", "Custom", assignedSection = "Native Lab")
        val resolvedSection = resolveBotEngine(
            thread = sectionBot,
            endpoints = endpoints,
            sectionWorkflows = workflows,
            customSections = customSections,
            globalActiveOpenAiId = groq.id,
            globalGeminiTier = GeminiModelTier.HYDROGEN_BALANCED
        )
        assertEquals(EngineSource.SECTION_DEFAULT, resolvedSection.source)
        assertEquals("ep-ollama", resolvedSection.openAiEndpoint?.id)

        // 4. Deleted bot override falls back to section route
        val staleOverrideBot = sampleBot("b4", "Stale", "Custom", assignedSection = "Native Lab")
            .copy(assignedEndpointId = "ep-deleted")
        val resolvedStaleFallback = resolveBotEngine(
            thread = staleOverrideBot,
            endpoints = endpoints,
            sectionWorkflows = workflows,
            customSections = customSections,
            globalActiveOpenAiId = null,
            globalGeminiTier = GeminiModelTier.HYDROGEN_BALANCED
        )
        assertEquals(EngineSource.SECTION_DEFAULT, resolvedStaleFallback.source)
        assertEquals("ep-ollama", resolvedStaleFallback.openAiEndpoint?.id)

        // 5. No override and no section route -> falls back to global default
        val unassignedBot = sampleBot("b5", "Helper", "General", assignedSection = WorkspaceSections.UNASSIGNED)
        val resolvedGlobal = resolveBotEngine(
            thread = unassignedBot,
            endpoints = endpoints,
            sectionWorkflows = workflows,
            customSections = customSections,
            globalActiveOpenAiId = null,
            globalGeminiTier = GeminiModelTier.FLASH_LITE_FAST
        )
        assertEquals(EngineSource.GLOBAL_DEFAULT, resolvedGlobal.source)
        assertNull(resolvedGlobal.openAiEndpoint)
        assertEquals(GeminiModelTier.FLASH_LITE_FAST, resolvedGlobal.geminiTier)
    }

    @Test
    fun preferencesRepository_encodesAndDecodesSectionWorkflowsRoundTrip() {
        val input = linkedMapOf(
            "Native Lab" to SectionWorkflow(
                sectionName = "Native Lab",
                description = "SO unpacking & JNI tracing",
                workflowInstruction = "Always log exported symbols to /shared.",
                defaultEndpointId = "ep-ollama"
            ),
            "Clean-room" to SectionWorkflow(
                sectionName = "Clean-room",
                description = "Spec writing only",
                workflowInstruction = "",
                defaultEndpointId = null
            )
        )
        val encoded = PreferencesRepository.encodeWorkflows(input)
        val decoded = PreferencesRepository.decodeWorkflows(encoded)
        assertEquals(input, decoded)
        assertEquals(emptyMap<String, SectionWorkflow>(), PreferencesRepository.decodeWorkflows("broken-json"))
    }

    @Test
    fun agentToolProtocol_injectsSectionWorkflowDirectiveWhenProvided() {
        val prompt = AgentToolProtocol.buildAugmentedSystemInstruction(
            baseInstruction = "Base prompt.",
            botTitle = "SoTracer",
            memories = emptyList(),
            workspaceListing = "lib/arm64-v8a/libnative.so",
            existingBots = emptyList(),
            allowSpawningAndHelpers = false,
            customSections = setOf("Native Lab"),
            sectionWorkflow = SectionWorkflow(
                sectionName = "Native Lab",
                description = "Inspect ELF and JNI registrations",
                workflowInstruction = "Check RegisterNatives offsets before summarizing."
            )
        )
        assertTrue(prompt.contains("Native Lab"))
        assertTrue(prompt.contains("Inspect ELF and JNI registrations"))
        assertTrue(prompt.contains("Check RegisterNatives offsets before summarizing."))
    }
}
