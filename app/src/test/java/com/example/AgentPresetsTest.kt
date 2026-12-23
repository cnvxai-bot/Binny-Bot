package com.example

import com.example.domain.model.AGENT_PERSONA_PRESETS
import com.example.domain.model.BOT_COLOR_PALETTE
import com.example.domain.model.BotAvatarShape
import com.example.domain.model.SELECTABLE_BOT_SHAPES
import com.example.domain.model.WorkspaceSections
import com.example.domain.model.pickRandomAgentPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AgentPresetsTest {

    @Test
    fun agentPersonaPresets_areConciseUniqueAndComplete() {
        assertTrue(AGENT_PERSONA_PRESETS.size >= 20)
        val uniqueNames = AGENT_PERSONA_PRESETS.map { it.name.lowercase() }.toSet()
        assertEquals(AGENT_PERSONA_PRESETS.size, uniqueNames.size)

        AGENT_PERSONA_PRESETS.forEach { preset ->
            assertTrue("Blank name", preset.name.isNotBlank())
            assertTrue("Blank role", preset.role.isNotBlank())
            assertTrue("Blank prompt for ${preset.name}", preset.systemPrompt.isNotBlank())
            assertTrue(
                "Prompt too long for ${preset.name}: ${preset.systemPrompt.length}",
                preset.systemPrompt.length <= 220
            )
            assertTrue(
                "Invalid section for ${preset.name}",
                preset.preferredSection in WorkspaceSections.BUILT_IN
            )
        }
    }

    @Test
    fun pickRandomAgentPreset_changesNameShapeAndColorAcrossShuffles() {
        val rng = Random(42)
        var currentName: String? = null
        var currentShape: BotAvatarShape? = BotAvatarShape.CIRCLE
        var currentAccent: Long? = BOT_COLOR_PALETTE[1]

        repeat(20) {
            val next = pickRandomAgentPreset(
                currentName = currentName,
                currentShape = currentShape,
                currentAccent = currentAccent,
                availableSections = WorkspaceSections.BUILT_IN,
                random = rng
            )
            assertNotEquals(currentName, next.name)
            assertNotEquals(currentShape, next.shape)
            assertNotEquals(currentAccent, next.accentHex)
            assertTrue(next.shape in SELECTABLE_BOT_SHAPES)
            assertTrue(next.accentHex in BOT_COLOR_PALETTE.drop(1))
            assertTrue(next.systemPrompt.isNotBlank())
            assertTrue(next.role.isNotBlank())

            currentName = next.name
            currentShape = next.shape
            currentAccent = next.accentHex
        }
    }

    @Test
    fun pickRandomAgentPreset_omitsUnavailableSection() {
        val next = pickRandomAgentPreset(
            availableSections = listOf("Only Custom Section"),
            random = Random(7)
        )
        assertEquals(null, next.section)
    }
}
