package com.example.domain.model

enum class ApkSource(val displayLabel: String) {
    SAF_FILE("APK File"),
    INSTALLED_APP("Installed App")
}

data class InstalledAppInfo(
    val packageName: String,
    val appLabel: String,
    val versionName: String,
    val versionCode: Long,
    val sourceDir: String,
    val splitCount: Int,
    val apkSizeBytes: Long,
    val isSystemApp: Boolean
)

enum class BinaryArtifactKind(val label: String) {
    DEX("DEX Bytecode"),
    NATIVE_SO("Native Shared Library (.so)"),
    MANIFEST("Binary Manifest")
}

data class ExtractedApkBinary(
    val archivePath: String,
    val workspacePath: String,
    val kind: BinaryArtifactKind,
    val totalBytes: Long,
    val extractedBytes: Long,
    val isTruncated: Boolean = false
)

data class ApkInspectionReport(
    val source: ApkSource,
    val displayName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int?,
    val targetSdk: Int?,
    val apkSizeBytes: Long,
    val splitCount: Int,
    val dexCount: Int,
    val nativeAbis: List<String>,
    val nativeLibsSample: List<String>,
    val permissions: List<String>,
    val detectedFrameworks: List<String>,
    val signingCertSha256: String?,
    val componentsSummary: String,
    val entryCount: Int,
    val isTruncated: Boolean = false,
    val extractedBinaries: List<ExtractedApkBinary> = emptyList()
) {
    fun toShortSummary(formattedSize: String): String {
        val parts = buildList {
            if (formattedSize.isNotBlank()) add(formattedSize)
            if (dexCount > 0) add("$dexCount DEX")
            if (nativeAbis.isNotEmpty()) add(nativeAbis.joinToString("/"))
            if (detectedFrameworks.isNotEmpty()) add(detectedFrameworks.first())
            if (extractedBinaries.isNotEmpty()) add("${extractedBinaries.size} extracted")
        }
        return parts.joinToString(" · ")
    }

    fun toPromptContext(formattedSize: String): String = buildString {
        appendLine("=== TARGET APK STATIC METADATA (${source.displayLabel}) ===")
        appendLine("Label: $displayName")
        appendLine("Package: $packageName")
        appendLine("Version: $versionName (code $versionCode)")
        if (minSdk != null || targetSdk != null) {
            appendLine("SDK: minSdk=${minSdk ?: "unknown"}, targetSdk=${targetSdk ?: "unknown"}")
        }
        appendLine("Base APK Size: $formattedSize${if (splitCount > 0) " (+ $splitCount split APKs)" else ""}")
        appendLine("ZIP Entries Scanned: $entryCount${if (isTruncated) " (capped)" else ""}")
        appendLine("DEX Files: $dexCount")
        appendLine("Native ABIs: ${if (nativeAbis.isEmpty()) "none" else nativeAbis.joinToString(", ")}")
        if (nativeLibsSample.isNotEmpty()) {
            appendLine("Native Libs (sample): ${nativeLibsSample.joinToString(", ")}")
        }
        appendLine("Detected Frameworks: ${if (detectedFrameworks.isEmpty()) "standard Android/Java" else detectedFrameworks.joinToString(", ")}")
        appendLine("Components: $componentsSummary")
        if (!signingCertSha256.isNullOrBlank()) {
            appendLine("Signing Cert SHA-256: $signingCertSha256")
        }
        if (extractedBinaries.isNotEmpty()) {
            appendLine("Extracted Workspace Binaries (${extractedBinaries.size}, inspect via hexdump/strings/read_file):")
            extractedBinaries.forEach { bin ->
                val sliceNote = if (bin.isTruncated) {
                    " [first ${bin.extractedBytes} of ${bin.totalBytes} bytes]"
                } else {
                    " [${bin.extractedBytes} bytes]"
                }
                appendLine("- ${bin.workspacePath} (${bin.kind.label}, archive: ${bin.archivePath}$sliceNote)")
            }
        }
        if (permissions.isNotEmpty()) {
            val preview = permissions.take(25)
            appendLine("Requested Permissions (${permissions.size}): ${preview.joinToString(", ")}")
            if (permissions.size > preview.size) {
                appendLine("...and ${permissions.size - preview.size} more permissions.")
            }
        } else {
            appendLine("Requested Permissions: none declared")
        }
        appendLine("=== END APK METADATA ===")
    }.trim()
}
