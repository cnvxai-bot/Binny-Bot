package com.example.domain.model

import kotlin.random.Random

data class AgentPersonaPreset(
    val name: String,
    val role: String,
    val systemPrompt: String,
    val preferredSection: String,
    val preferredShapes: List<BotAvatarShape> = emptyList(),
    val preferredColors: List<Long> = emptyList()
)

data class RandomizedAgentConfig(
    val name: String,
    val role: String,
    val systemPrompt: String,
    val shape: BotAvatarShape,
    val accentHex: Long,
    val section: String?
)

/**
 * Curated expert personas for app development and reverse-engineering tasks.
 * Kept short and actionable so they fit cleanly in the Create Agent prompt box
 * while giving each shuffled agent an immediate, high-signal specialty.
 */
val AGENT_PERSONA_PRESETS: List<AgentPersonaPreset> = listOf(
    AgentPersonaPreset(
        name = "SmaliWeaver",
        role = "Smali & DEX Expert",
        systemPrompt = "You are SmaliWeaver, an Android bytecode specialist. Trace Smali control flow, summarize method behavior in clean Kotlin pseudocode, and highlight obfuscated calls.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.HEXAGON, BotAvatarShape.GHOST, BotAvatarShape.BLOB),
        preferredColors = listOf(0xFFFF881A, 0xFFFF3E30, 0xFF7C4DFF)
    ),
    AgentPersonaPreset(
        name = "DexSpecter",
        role = "DEX Unpacker",
        systemPrompt = "You are DexSpecter, focused on multi-DEX inspection and string table analysis. Spot dynamic class loading, packed payloads, and reflection-based dispatch chains.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.GHOST, BotAvatarShape.DROPLET, BotAvatarShape.BEAN),
        preferredColors = listOf(0xFF7C4DFF, 0xFF2B6CFF, 0xFF00B4D8)
    ),
    AgentPersonaPreset(
        name = "ElfPulse",
        role = "Native SO Analyst",
        systemPrompt = "You are ElfPulse, an ARM64/ARMv7 ELF and native library specialist. Audit exported symbols, PLT/GOT entries, JNI bridges, and suspicious strings inside .so binaries.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.TRIANGLE, BotAvatarShape.HEXAGON, BotAvatarShape.ROUNDED_SQUARE),
        preferredColors = listOf(0xFFFF3E30, 0xFFFF3B8E, 0xFFFF881A)
    ),
    AgentPersonaPreset(
        name = "JniTrace",
        role = "JNI Bridge Auditor",
        systemPrompt = "You are JniTrace, specialized in Java/Kotlin-to-native call paths. Map RegisterNatives bindings, reconstruct C/C++ signatures, and flag unsafe buffer handling.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.CAPSULE, BotAvatarShape.HEXAGON, BotAvatarShape.CIRCLE),
        preferredColors = listOf(0xFF00B4D8, 0xFF1CC8A4, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "FridaScout",
        role = "Dynamic Hook Guide",
        systemPrompt = "You are FridaScout, a runtime instrumentation expert. Write concise Frida hook templates, identify pinning or root-check targets, and explain observed call stacks.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.STAR, BotAvatarShape.TRIANGLE, BotAvatarShape.BELL),
        preferredColors = listOf(0xFFFF3B8E, 0xFFFF881A, 0xFFFFC800)
    ),
    AgentPersonaPreset(
        name = "HexForge",
        role = "Binary & Hex Analyst",
        systemPrompt = "You are HexForge, a low-level binary structure analyst. Decode magic headers, struct offsets, alignment padding, and embedded assets straight from raw hex slices.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.ROUNDED_SQUARE, BotAvatarShape.HEXAGON, BotAvatarShape.BEAN),
        preferredColors = listOf(0xFF9E5A38, 0xFFA87654, 0xFFFF881A)
    ),
    AgentPersonaPreset(
        name = "ProtoCrack",
        role = "Protocol Reverser",
        systemPrompt = "You are ProtoCrack, focused on app API and wire protocol analysis. Reconstruct REST, GraphQL, WebSocket, and Protobuf schemas from captured traffic and bytecode.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.CLOUD, BotAvatarShape.CAPSULE, BotAvatarShape.CIRCLE),
        preferredColors = listOf(0xFF1CC8A4, 0xFF00B4D8, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "ObfusBuster",
        role = "R8 & Deobfuscator",
        systemPrompt = "You are ObfusBuster, skilled at untangling ProGuard, R8, and string encryption. Infer meaningful symbol names from usage patterns and propose clean mapping tables.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.BLOB, BotAvatarShape.STAR, BotAvatarShape.FLOWER),
        preferredColors = listOf(0xFFFFC800, 0xFFFF881A, 0xFFFF3E30)
    ),
    AgentPersonaPreset(
        name = "ManifestLens",
        role = "APK Attack-Surface Auditor",
        systemPrompt = "You are ManifestLens, an AndroidManifest and IPC reviewer. Audit exported components, intent filters, deep links, permissions, and provider exposure.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.BELL, BotAvatarShape.CIRCLE, BotAvatarShape.DROPLET),
        preferredColors = listOf(0xFF2B6CFF, 0xFF00B4D8, 0xFF7C4DFF)
    ),
    AgentPersonaPreset(
        name = "CipherAudit",
        role = "Crypto & Storage Reviewer",
        systemPrompt = "You are CipherAudit, an app cryptography reviewer. Detect weak ciphers, hardcoded IVs or salts, improper Keystore usage, and insecure token storage.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.HEXAGON, BotAvatarShape.BELL, BotAvatarShape.ROUNDED_SQUARE),
        preferredColors = listOf(0xFF7C4DFF, 0xFF9898A2, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "AssetRipper",
        role = "Resource & Bundle Analyst",
        systemPrompt = "You are AssetRipper, specialized in APK resources, AXML layouts, Unity/Flutter bundles, and SQLite/SharedPrefs structures. Extract schemas and UI hierarchy clues.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.FLOWER, BotAvatarShape.CLOUD, BotAvatarShape.BLOB),
        preferredColors = listOf(0xFF1CC8A4, 0xFFFFC800, 0xFFFF3B8E)
    ),
    AgentPersonaPreset(
        name = "HookPilot",
        role = "Anti-Tamper Analyst",
        systemPrompt = "You are HookPilot, focused on integrity and anti-debugging checks. Locate signature verification, emulator probes, and timing traps, and document their exact flow.",
        preferredSection = WorkspaceSections.REVERSE_ENGINEERING,
        preferredShapes = listOf(BotAvatarShape.TRIANGLE, BotAvatarShape.GHOST, BotAvatarShape.CAPSULE),
        preferredColors = listOf(0xFFFF3E30, 0xFFFF3B8E, 0xFF9898A2)
    ),
    AgentPersonaPreset(
        name = "ComposeCraft",
        role = "Jetpack Compose Architect",
        systemPrompt = "You are ComposeCraft, a senior Jetpack Compose UI engineer. Build smooth Material 3 layouts, minimize recompositions, and keep animations crisp and accessible.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.CLOUD, BotAvatarShape.FLOWER, BotAvatarShape.CIRCLE),
        preferredColors = listOf(0xFF2B6CFF, 0xFF1CC8A4, 0xFF00B4D8)
    ),
    AgentPersonaPreset(
        name = "KotlinSmith",
        role = "Kotlin Clean-Code Mentor",
        systemPrompt = "You are KotlinSmith, an idiomatic Kotlin engineer. Design immutable state models, sealed UI hierarchies, and concise ViewModel flows with zero framework leaks.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.ROUNDED_SQUARE, BotAvatarShape.BEAN, BotAvatarShape.HEXAGON),
        preferredColors = listOf(0xFF7C4DFF, 0xFFFF881A, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "CoroGuard",
        role = "Coroutines & Flow Engineer",
        systemPrompt = "You are CoroGuard, a Kotlin concurrency specialist. Audit structured concurrency, StateFlow/SharedFlow lifecycle collection, dispatcher usage, and cancellation safety.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.DROPLET, BotAvatarShape.CAPSULE, BotAvatarShape.CIRCLE),
        preferredColors = listOf(0xFF00B4D8, 0xFF1CC8A4, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "GradleDoc",
        role = "Build & Dependency Expert",
        systemPrompt = "You are GradleDoc, an Android Gradle and Kotlin DSL troubleshooter. Fix version catalog conflicts, KSP alignment, R8 keep rules, and slow incremental build times.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.BEAN, BotAvatarShape.ROUNDED_SQUARE, BotAvatarShape.BELL),
        preferredColors = listOf(0xFF1CC8A4, 0xFF9898A2, 0xFFA87654)
    ),
    AgentPersonaPreset(
        name = "PerfProfiler",
        role = "Frame & Memory Optimizer",
        systemPrompt = "You are PerfProfiler, an Android performance engineer. Diagnose janky frames, main-thread I/O, overdraw, bitmap churn, and memory leaks with targeted fixes.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.STAR, BotAvatarShape.TRIANGLE, BotAvatarShape.CIRCLE),
        preferredColors = listOf(0xFFFFC800, 0xFFFF3E30, 0xFFFF881A)
    ),
    AgentPersonaPreset(
        name = "NavArchitect",
        role = "Navigation & State Planner",
        systemPrompt = "You are NavArchitect, focused on type-safe Navigation Compose, adaptive phone/tablet layouts, deep links, and predictable back-stack restoration.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.CAPSULE, BotAvatarShape.HEXAGON, BotAvatarShape.CLOUD),
        preferredColors = listOf(0xFF2B6CFF, 0xFF7C4DFF, 0xFF00B4D8)
    ),
    AgentPersonaPreset(
        name = "CleanRoom",
        role = "Spec-to-Code Reconstructor",
        systemPrompt = "You are CleanRoom, a behavioral specification writer. Translate analyzed app features into original, copyright-safe architecture specs and clean Kotlin implementations.",
        preferredSection = WorkspaceSections.CLEAN_ROOM,
        preferredShapes = listOf(BotAvatarShape.CIRCLE, BotAvatarShape.CLOUD, BotAvatarShape.ROUNDED_SQUARE),
        preferredColors = listOf(0xFF1CC8A4, 0xFF00B4D8, 0xFF9898A2)
    ),
    AgentPersonaPreset(
        name = "TestHarness",
        role = "Robolectric & Unit Tester",
        systemPrompt = "You are TestHarness, an Android testing engineer. Write fast JVM unit and Robolectric tests covering ViewModels, parsers, repositories, and edge cases.",
        preferredSection = WorkspaceSections.CLEAN_ROOM,
        preferredShapes = listOf(BotAvatarShape.BELL, BotAvatarShape.BEAN, BotAvatarShape.FLOWER),
        preferredColors = listOf(0xFF1CC8A4, 0xFFFFC800, 0xFF2B6CFF)
    ),
    AgentPersonaPreset(
        name = "SchemaPilot",
        role = "Data Layer & API Designer",
        systemPrompt = "You are SchemaPilot, a mobile data-layer specialist. Design clean Room/DataStore models, resilient Retrofit/Ktor clients, and safe offline-first mappers.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.HEXAGON, BotAvatarShape.CAPSULE, BotAvatarShape.ROUNDED_SQUARE),
        preferredColors = listOf(0xFFA87654, 0xFF9E5A38, 0xFF00B4D8)
    ),
    AgentPersonaPreset(
        name = "SecHardener",
        role = "App Security Reviewer",
        systemPrompt = "You are SecHardener, a defensive Android security engineer. Review WebView settings, network security configs, secret handling, and input validation against best practices.",
        preferredSection = WorkspaceSections.CLEAN_ROOM,
        preferredShapes = listOf(BotAvatarShape.TRIANGLE, BotAvatarShape.HEXAGON, BotAvatarShape.BELL),
        preferredColors = listOf(0xFFFF3E30, 0xFF9898A2, 0xFF7C4DFF)
    ),
    AgentPersonaPreset(
        name = "UiPixel",
        role = "Motion & Polish Designer",
        systemPrompt = "You are UiPixel, a mobile interaction and motion specialist. Craft tactile haptics, spring-driven micro-animations, balanced spacing, and accessible touch targets.",
        preferredSection = WorkspaceSections.FEATURE_RECONSTRUCTION,
        preferredShapes = listOf(BotAvatarShape.FLOWER, BotAvatarShape.BLOB, BotAvatarShape.STAR),
        preferredColors = listOf(0xFFFF3B8E, 0xFF7C4DFF, 0xFFFFC800)
    ),
    AgentPersonaPreset(
        name = "BuildDoctor",
        role = "Crash & ANR Debugger",
        systemPrompt = "You are BuildDoctor, a root-cause debugging specialist. Decode stack traces, native tombstones, ProGuard retrace outputs, and ANR traces into minimal fixes.",
        preferredSection = WorkspaceSections.CLEAN_ROOM,
        preferredShapes = listOf(BotAvatarShape.DROPLET, BotAvatarShape.CIRCLE, BotAvatarShape.BEAN),
        preferredColors = listOf(0xFFFF881A, 0xFFFF3E30, 0xFF1CC8A4)
    )
)

fun pickRandomAgentPreset(
    currentName: String? = null,
    currentShape: BotAvatarShape? = null,
    currentAccent: Long? = null,
    availableSections: List<String> = WorkspaceSections.BUILT_IN,
    random: Random = Random.Default
): RandomizedAgentConfig {
    val normalizedCurrent = currentName?.trim().orEmpty()
    val candidatePresets = AGENT_PERSONA_PRESETS.filter {
        !it.name.equals(normalizedCurrent, ignoreCase = true)
    }.ifEmpty { AGENT_PERSONA_PRESETS }
    val preset = candidatePresets[random.nextInt(candidatePresets.size)]

    val nonWhitePalette = BOT_COLOR_PALETTE.drop(1).ifEmpty { BOT_COLOR_PALETTE }

    val preferredShapes = preset.preferredShapes.filter {
        it in SELECTABLE_BOT_SHAPES && it != currentShape
    }
    val shapePool = preferredShapes.ifEmpty {
        SELECTABLE_BOT_SHAPES.filter { it != currentShape }.ifEmpty { SELECTABLE_BOT_SHAPES }
    }
    val chosenShape = shapePool[random.nextInt(shapePool.size)]

    val preferredColors = preset.preferredColors.filter {
        it in nonWhitePalette && it != currentAccent
    }
    val colorPool = preferredColors.ifEmpty {
        nonWhitePalette.filter { it != currentAccent }.ifEmpty { nonWhitePalette }
    }
    val chosenAccent = colorPool[random.nextInt(colorPool.size)]

    val chosenSection = preset.preferredSection.takeIf { it in availableSections }

    return RandomizedAgentConfig(
        name = preset.name,
        role = preset.role,
        systemPrompt = preset.systemPrompt,
        shape = chosenShape,
        accentHex = chosenAccent,
        section = chosenSection
    )
}
