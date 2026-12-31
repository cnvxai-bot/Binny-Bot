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
        val customSections = setOf("Design Studio")
        val explicitBuiltIn = sampleBot(
            id = "b1",
            title = "SpecWriter",
            role = "Specs",
            assignedSection = WorkspaceSections.APP_BUILDING
        )
        assertEquals(
            WorkspaceSections.APP_BUILDING,
            resolveBotSection(explicitBuiltIn, customSections)
        )

        val explicitCustom = sampleBot(
            id = "b2",
            title = "UICrafter",
            role = "Custom",
            assignedSection = "Design Studio"
        )
        assertEquals("Design Studio", resolveBotSection(explicitCustom, customSections))

        // If custom section was deleted, fall back cleanly to heuristic/unassigned
        val deletedCustomFallback = sampleBot(
            id = "b3",
            title = "CodePro",
            role = "Kotlin & API Engineer",
            assignedSection = "Deleted Section"
        )
        assertEquals(
            WorkspaceSections.CODING,
            resolveBotSection(deletedCustomFallback, customSections)
        )
    }

    @Test
    fun preferencesRepository_encodesAndDecodesSectionAssignmentsRoundTrip() {
        val input = linkedMapOf(
            "app-studio" to WorkspaceSections.APP_BUILDING,
            "bot-123" to "Design Studio",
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
            Let me delegate UI review to Composer.
            <tool_call>{"tool":"delegate_to_bot","args":{"bot":"Composer","task":"Review MainScreen layout","sharedFile":"design_notes.txt"}}</tool_call>
        """.trimIndent()

        val call = AgentToolProtocol.extractToolCall(raw)
        assertNotNull(call)
        assertEquals("delegate_to_bot", call!!.tool)
        assertEquals("Composer", call.args["bot"])
        assertEquals("Review MainScreen layout", call.args["task"])
        assertEquals("design_notes.txt", call.args["sharedFile"])
        assertEquals("Delegating to Composer…", AgentToolProtocol.describeToolStart(call))

        val prompt = AgentToolProtocol.buildAugmentedSystemInstruction(
            baseInstruction = "You are Lead Builder.",
            botTitle = "Lead Builder",
            memories = emptyList(),
            workspaceListing = "app/MainScreen.kt",
            existingBots = listOf(
                sampleBot("composer", "Composer", "UI Design", assignedSection = "Design Studio")
            ),
            allowSpawningAndHelpers = true,
            customSections = setOf("Design Studio")
        )
        assertTrue(prompt.contains("delegate_to_bot"))
        assertTrue(prompt.contains("section=Design Studio"))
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
        val customSections = setOf("App Studio")
        val workflows = mapOf(
            "App Studio" to SectionWorkflow(
                sectionName = "App Studio",
                description = "Compose UI & architecture",
                workflowInstruction = "Verify accessibility and state hoisting first.",
                defaultEndpointId = localOllama.id
            )
        )
        val endpoints = listOf(groq, localOllama)

        // 1. Explicit bot OpenAI profile override beats section route and global default
        val overriddenBot = sampleBot("b1", "Builder", "Custom", assignedSection = "App Studio")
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
        val geminiOverrideBot = sampleBot("b2", "Reviewer", "Custom", assignedSection = "App Studio")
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
        val sectionBot = sampleBot("b3", "UiDesigner", "Custom", assignedSection = "App Studio")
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
        val staleOverrideBot = sampleBot("b4", "Stale", "Custom", assignedSection = "App Studio")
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
            "Design Studio" to SectionWorkflow(
                sectionName = "Design Studio",
                description = "UI review and prototyping",
                workflowInstruction = "Always log component notes to /shared.",
                defaultEndpointId = "ep-ollama"
            ),
            "Writing" to SectionWorkflow(
                sectionName = "Writing",
                description = "Docs and release notes",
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
            botTitle = "Builder",
            memories = emptyList(),
            workspaceListing = "src/MainScreen.kt",
            existingBots = emptyList(),
            allowSpawningAndHelpers = false,
            customSections = setOf("Design Studio"),
            sectionWorkflow = SectionWorkflow(
                sectionName = "Design Studio",
                description = "Compose UI and accessibility checks",
                workflowInstruction = "Verify 48dp touch targets before summarizing."
            )
        )
        assertTrue(prompt.contains("Design Studio"))
        assertTrue(prompt.contains("Compose UI and accessibility checks"))
        assertTrue(prompt.contains("Verify 48dp touch targets before summarizing."))
    }
}
