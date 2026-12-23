package com.example.data.computer

import com.example.domain.model.FileScope
import com.example.domain.model.WorkspaceFileEntry
import java.io.File
import java.io.IOException

/**
 * App-private, path-confined file workspace giving every bot its own persistent directory
 * plus a shared team directory for cross-bot handoffs.
 */
class BotFileWorkspace(
    private val workspaceRootDir: File
) {
    private val botsDir = File(workspaceRootDir, "bots").apply { mkdirs() }
    private val sharedDir = File(workspaceRootDir, "shared").apply { mkdirs() }

    fun rootFor(threadId: String, scope: FileScope): File {
        val dir = when (scope) {
            FileScope.BOT -> File(botsDir, sanitizeId(threadId))
            FileScope.SHARED -> sharedDir
        }
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun resolveConfined(
        threadId: String,
        rawPath: String,
        scope: FileScope = FileScope.BOT
    ): File {
        if (rawPath.contains('\u0000')) {
            throw SecurityException("Invalid path containing null byte.")
        }
        val root = rootFor(threadId, scope).canonicalFile
        val normalized = rawPath.trim()
            .replace('\\', '/')
            .trimStart('/')
            .ifBlank { "." }
        val candidate = File(root, normalized).canonicalFile
        val rootPrefix = root.path + File.separator
        if (candidate.path != root.path && !candidate.path.startsWith(rootPrefix)) {
            throw SecurityException("Path escapes sandboxed workspace: $rawPath")
        }
        return candidate
    }

    fun relativePathOf(threadId: String, file: File, scope: FileScope): String {
        val root = rootFor(threadId, scope).canonicalFile
        val canonical = file.canonicalFile
        if (canonical.path == root.path) return "."
        return canonical.path.removePrefix(root.path + File.separator).replace(File.separatorChar, '/')
    }

    fun listFiles(
        threadId: String,
        relativePath: String = ".",
        scope: FileScope = FileScope.BOT,
        recursive: Boolean = true
    ): List<WorkspaceFileEntry> {
        val target = resolveConfined(threadId, relativePath, scope)
        if (!target.exists()) return emptyList()
        if (target.isFile) {
            return listOf(
                WorkspaceFileEntry(
                    relativePath = relativePathOf(threadId, target, scope),
                    isDirectory = false,
                    sizeBytes = target.length(),
                    lastModified = target.lastModified(),
                    scope = scope
                )
            )
        }
        val root = rootFor(threadId, scope).canonicalFile
        val items = if (recursive) {
            target.walkTopDown().filter { it.canonicalFile.path != root.path }.take(MAX_FILES_PER_SCOPE).toList()
        } else {
            target.listFiles()?.toList().orEmpty()
        }
        return items.map { file ->
            WorkspaceFileEntry(
                relativePath = relativePathOf(threadId, file, scope),
                isDirectory = file.isDirectory,
                sizeBytes = if (file.isFile) file.length() else 0L,
                lastModified = file.lastModified(),
                scope = scope
            )
        }.sortedWith(compareBy<WorkspaceFileEntry> { !it.isDirectory }.thenBy { it.relativePath.lowercase() })
    }

    fun readFileText(
        threadId: String,
        relativePath: String,
        scope: FileScope = FileScope.BOT,
        maxChars: Int = MAX_READ_CHARS
    ): String {
        val file = resolveConfined(threadId, relativePath, scope)
        if (!file.exists() || !file.isFile) {
            throw IOException("File not found: $relativePath")
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw IOException("File exceeds ${MAX_FILE_BYTES / 1024} KB workspace limit.")
        }
        val text = file.readText(Charsets.UTF_8)
        return if (text.length > maxChars) {
            text.take(maxChars) + "\n... [truncated at $maxChars chars]"
        } else {
            text
        }
    }

    fun readFileBytes(
        threadId: String,
        relativePath: String,
        scope: FileScope = FileScope.BOT
    ): ByteArray {
        val file = resolveConfined(threadId, relativePath, scope)
        if (!file.exists() || !file.isFile) {
            throw IOException("File not found: $relativePath")
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw IOException("File exceeds ${MAX_FILE_BYTES / 1024} KB workspace limit.")
        }
        return file.readBytes()
    }

    fun writeFile(
        threadId: String,
        relativePath: String,
        content: String,
        scope: FileScope = FileScope.BOT,
        append: Boolean = false
    ): WorkspaceFileEntry {
        val file = resolveConfined(threadId, relativePath, scope)
        val root = rootFor(threadId, scope).canonicalFile
        if (file.canonicalFile.path == root.path) {
            throw IOException("Cannot overwrite workspace root directory.")
        }
        val bytes = content.toByteArray(Charsets.UTF_8)
        val projectedSize = if (append && file.exists()) file.length() + bytes.size else bytes.size.toLong()
        if (projectedSize > MAX_FILE_BYTES) {
            throw IOException("File size exceeds ${MAX_FILE_BYTES / 1024} KB workspace limit.")
        }
        if (!file.exists()) {
            val currentCount = root.walkTopDown().count { it.isFile }
            if (currentCount >= MAX_FILES_PER_SCOPE) {
                throw IOException("Workspace file limit reached ($MAX_FILES_PER_SCOPE files).")
            }
        }
        file.parentFile?.mkdirs()
        if (append) {
            file.appendText(content, Charsets.UTF_8)
        } else {
            file.writeText(content, Charsets.UTF_8)
        }
        return WorkspaceFileEntry(
            relativePath = relativePathOf(threadId, file, scope),
            isDirectory = false,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            scope = scope
        )
    }

    fun writeFileBytes(
        threadId: String,
        relativePath: String,
        bytes: ByteArray,
        scope: FileScope = FileScope.BOT
    ): WorkspaceFileEntry {
        val file = resolveConfined(threadId, relativePath, scope)
        val root = rootFor(threadId, scope).canonicalFile
        if (file.canonicalFile.path == root.path) {
            throw IOException("Cannot overwrite workspace root directory.")
        }
        if (bytes.size.toLong() > MAX_FILE_BYTES) {
            throw IOException("File size exceeds ${MAX_FILE_BYTES / 1024} KB workspace limit.")
        }
        if (!file.exists()) {
            val currentCount = root.walkTopDown().count { it.isFile }
            if (currentCount >= MAX_FILES_PER_SCOPE) {
                throw IOException("Workspace file limit reached ($MAX_FILES_PER_SCOPE files).")
            }
        }
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
        return WorkspaceFileEntry(
            relativePath = relativePathOf(threadId, file, scope),
            isDirectory = false,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            scope = scope
        )
    }

    fun makeDirectory(
        threadId: String,
        relativePath: String,
        scope: FileScope = FileScope.BOT
    ): WorkspaceFileEntry {
        val dir = resolveConfined(threadId, relativePath, scope)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IOException("Failed to create directory: $relativePath")
        }
        return WorkspaceFileEntry(
            relativePath = relativePathOf(threadId, dir, scope),
            isDirectory = true,
            sizeBytes = 0L,
            lastModified = dir.lastModified(),
            scope = scope
        )
    }

    fun deletePath(
        threadId: String,
        relativePath: String,
        scope: FileScope = FileScope.BOT
    ): Boolean {
        val root = rootFor(threadId, scope).canonicalFile
        val target = resolveConfined(threadId, relativePath, scope)
        if (target.canonicalFile.path == root.path) {
            throw SecurityException("Cannot delete workspace root directory.")
        }
        if (!target.exists()) return false
        return if (target.isDirectory) target.deleteRecursively() else target.delete()
    }

    fun copyPath(
        threadId: String,
        sourcePath: String,
        destPath: String,
        scope: FileScope = FileScope.BOT
    ): WorkspaceFileEntry {
        val src = resolveConfined(threadId, sourcePath, scope)
        if (!src.exists() || !src.isFile) throw IOException("Source file not found: $sourcePath")
        val content = readFileText(threadId, sourcePath, scope, maxChars = MAX_FILE_BYTES.toInt())
        return writeFile(threadId, destPath, content, scope, append = false)
    }

    fun movePath(
        threadId: String,
        sourcePath: String,
        destPath: String,
        scope: FileScope = FileScope.BOT
    ): WorkspaceFileEntry {
        val entry = copyPath(threadId, sourcePath, destPath, scope)
        deletePath(threadId, sourcePath, scope)
        return entry
    }

    fun searchFiles(
        threadId: String,
        query: String,
        scope: FileScope = FileScope.BOT,
        maxMatches: Int = 40
    ): List<String> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val results = mutableListOf<String>()
        val entries = listFiles(threadId, ".", scope, recursive = true).filter { !it.isDirectory }
        for (entry in entries) {
            if (results.size >= maxMatches) break
            val file = runCatching { resolveConfined(threadId, entry.relativePath, scope) }.getOrNull() ?: continue
            if (file.length() > MAX_FILE_BYTES) continue
            val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrNull() ?: continue
            lines.forEachIndexed { idx, line ->
                if (results.size < maxMatches && line.lowercase().contains(needle)) {
                    results.add("${entry.relativePath}:${idx + 1}: ${line.take(140)}")
                }
            }
        }
        return results
    }

    fun buildCompactListing(threadId: String, limit: Int = 20): String {
        val botFiles = listFiles(threadId, ".", FileScope.BOT, recursive = true).take(limit)
        val sharedFiles = listFiles(threadId, ".", FileScope.SHARED, recursive = true).take(10)
        return buildString {
            if (botFiles.isEmpty()) {
                appendLine("Bot workspace: (empty)")
            } else {
                appendLine("Bot workspace (${botFiles.size}):")
                botFiles.forEach { e ->
                    val tag = if (e.isDirectory) "dir" else "${e.sizeBytes}B"
                    appendLine("  - ${e.relativePath} ($tag)")
                }
            }
            if (sharedFiles.isNotEmpty()) {
                appendLine("Shared workspace (/shared):")
                sharedFiles.forEach { e ->
                    val tag = if (e.isDirectory) "dir" else "${e.sizeBytes}B"
                    appendLine("  - /shared/${e.relativePath} ($tag)")
                }
            }
        }.trim()
    }

    private fun sanitizeId(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
            .take(64)
            .ifBlank { "default" }

    companion object {
        const val MAX_FILE_BYTES = 2 * 1024 * 1024L // 2 MB per file
        const val MAX_FILES_PER_SCOPE = 200
        const val MAX_READ_CHARS = 16_000
    }
}
