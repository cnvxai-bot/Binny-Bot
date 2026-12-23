package com.example.data.computer

import com.example.domain.model.FileScope
import com.example.domain.model.ShellCommandResult
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/**
 * Pure-Kotlin sandboxed shell interpreter operating strictly on [BotFileWorkspace].
 * Never invokes Runtime.exec or an OS shell, preventing command injection and sandbox escapes.
 */
class SandboxedShellRunner(
    private val workspace: BotFileWorkspace
) {
    var scriptRunner: SandboxedScriptRunner? = null

    fun execute(threadId: String, rawCommand: String): ShellCommandResult {
        val startNs = System.nanoTime()
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            return ShellCommandResult(
                command = rawCommand,
                output = "",
                isSuccess = true,
                workingDir = "~",
                durationMs = 0L
            )
        }

        return try {
            val (pipelinePart, redirect) = splitRedirection(trimmed)
            val stages = splitPipeStages(pipelinePart)
            var currentOutput = ""
            for (stage in stages) {
                val tokens = tokenize(stage)
                if (tokens.isEmpty()) continue
                currentOutput = runSingleCommand(
                    threadId = threadId,
                    cmd = tokens.first(),
                    args = tokens.drop(1),
                    stdin = currentOutput
                )
            }
            if (redirect != null) {
                val (targetPath, scope) = resolveScopeAndPath(redirect.targetPath)
                workspace.writeFile(
                    threadId = threadId,
                    relativePath = targetPath,
                    content = if (currentOutput.endsWith("\n")) currentOutput else currentOutput + "\n",
                    scope = scope,
                    append = redirect.append
                )
                currentOutput = "Wrote ${currentOutput.length} chars to ${redirect.targetPath}"
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ShellCommandResult(
                command = rawCommand,
                output = currentOutput.trimEnd('\n').take(MAX_OUTPUT_CHARS),
                isSuccess = true,
                workingDir = "~",
                durationMs = elapsedMs
            )
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ShellCommandResult(
                command = rawCommand,
                output = "Error: ${e.message ?: e::class.simpleName}",
                isSuccess = false,
                workingDir = "~",
                durationMs = elapsedMs
            )
        }
    }

    private fun runSingleCommand(
        threadId: String,
        cmd: String,
        args: List<String>,
        stdin: String
    ): String = when (cmd) {
        "help" -> HELP_TEXT
        "pwd" -> "/workspace/$threadId"
        "whoami" -> "binny-agent"
        "uname" -> "BinnyLab Sandbox OS 1.0 (Android App-Private Filesystem)"
        "date" -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        "env" -> listOf(
            "HOME=/workspace/$threadId",
            "SHARED=/shared",
            "USER=binny-agent",
            "SHELL=sandbox-sh",
            "BOT_ID=$threadId"
        ).joinToString("\n")

        "echo" -> args.joinToString(" ")

        "ls" -> {
            val showDetails = args.any { it.startsWith("-") && ('l' in it || 'a' in it) }
            val pathArg = args.firstOrNull { !it.startsWith("-") } ?: "."
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            val entries = workspace.listFiles(threadId, relPath, scope, recursive = false)
            if (entries.isEmpty()) {
                "(empty)"
            } else {
                entries.joinToString("\n") { e ->
                    if (showDetails) {
                        val kind = if (e.isDirectory) "d" else "-"
                        val size = e.sizeBytes.toString().padStart(7)
                        "$kind  $size  ${e.relativePath}"
                    } else {
                        if (e.isDirectory) "${e.relativePath}/" else e.relativePath
                    }
                }
            }
        }

        "find", "tree" -> {
            val pathArg = args.firstOrNull { !it.startsWith("-") } ?: "."
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            val entries = workspace.listFiles(threadId, relPath, scope, recursive = true)
            if (entries.isEmpty()) "(empty)" else entries.joinToString("\n") { e ->
                if (e.isDirectory) "${e.relativePath}/" else e.relativePath
            }
        }

        "cat" -> {
            val pathArg = args.firstOrNull() ?: return stdin
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            workspace.readFileText(threadId, relPath, scope)
        }

        "head" -> {
            val (count, rest) = parseCountFlag(args, defaultCount = 10)
            val source = readArgOrStdin(threadId, rest.firstOrNull(), stdin)
            source.lines().take(count).joinToString("\n")
        }

        "tail" -> {
            val (count, rest) = parseCountFlag(args, defaultCount = 10)
            val source = readArgOrStdin(threadId, rest.firstOrNull(), stdin)
            source.lines().takeLast(count).joinToString("\n")
        }

        "wc" -> {
            val flags = args.filter { it.startsWith("-") }.joinToString("")
            val fileArg = args.firstOrNull { !it.startsWith("-") }
            val content = readArgOrStdin(threadId, fileArg, stdin)
            val lines = if (content.isEmpty()) 0 else content.lines().size
            val words = content.trim().split(Regex("\\s+")).count { it.isNotBlank() }
            val bytes = content.toByteArray(Charsets.UTF_8).size
            when {
                'l' in flags -> "$lines"
                'w' in flags -> "$words"
                'c' in flags -> "$bytes"
                else -> "$lines lines, $words words, $bytes bytes"
            }
        }

        "touch" -> {
            val pathArg = requireArg(args, "touch <file>")
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            val existing = runCatching { workspace.readFileText(threadId, relPath, scope) }.getOrNull()
            workspace.writeFile(threadId, relPath, existing.orEmpty(), scope, append = false)
            "Touched $pathArg"
        }

        "mkdir" -> {
            val pathArg = args.firstOrNull { !it.startsWith("-") }
                ?: throw IllegalArgumentException("Usage: mkdir [-p] <dir>")
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            workspace.makeDirectory(threadId, relPath, scope)
            "Created directory $pathArg"
        }

        "rm" -> {
            val pathArg = args.firstOrNull { !it.startsWith("-") }
                ?: throw IllegalArgumentException("Usage: rm <path>")
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            val removed = workspace.deletePath(threadId, relPath, scope)
            if (removed) "Removed $pathArg" else "Not found: $pathArg"
        }

        "cp" -> {
            val files = args.filter { !it.startsWith("-") }
            if (files.size < 2) throw IllegalArgumentException("Usage: cp <src> <dst>")
            val (src, srcScope) = resolveScopeAndPath(files[0])
            val (dst, dstScope) = resolveScopeAndPath(files[1])
            val content = workspace.readFileText(threadId, src, srcScope, BotFileWorkspace.MAX_FILE_BYTES.toInt())
            workspace.writeFile(threadId, dst, content, dstScope, append = false)
            "Copied ${files[0]} -> ${files[1]}"
        }

        "mv" -> {
            val files = args.filter { !it.startsWith("-") }
            if (files.size < 2) throw IllegalArgumentException("Usage: mv <src> <dst>")
            val (src, srcScope) = resolveScopeAndPath(files[0])
            val (dst, dstScope) = resolveScopeAndPath(files[1])
            val content = workspace.readFileText(threadId, src, srcScope, BotFileWorkspace.MAX_FILE_BYTES.toInt())
            workspace.writeFile(threadId, dst, content, dstScope, append = false)
            workspace.deletePath(threadId, src, srcScope)
            "Moved ${files[0]} -> ${files[1]}"
        }

        "stat" -> {
            val pathArg = requireArg(args, "stat <path>")
            val (relPath, scope) = resolveScopeAndPath(pathArg)
            val f = workspace.resolveConfined(threadId, relPath, scope)
            if (!f.exists()) throw IllegalArgumentException("Not found: $pathArg")
            val kind = if (f.isDirectory) "directory" else "file"
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(f.lastModified()))
            "Path: $pathArg\nType: $kind\nSize: ${f.length()} bytes\nModified: $ts"
        }

        "grep" -> {
            val ignoreCase = args.any { it == "-i" }
            val positional = args.filter { !it.startsWith("-") }
            val pattern = positional.firstOrNull()
                ?: throw IllegalArgumentException("Usage: grep [-i] <pattern> [file]")
            val targetArg = positional.getOrNull(1)
            if (targetArg == null) {
                stdin.lines()
                    .filter { line -> line.contains(pattern, ignoreCase = ignoreCase) }
                    .joinToString("\n")
                    .ifEmpty { "(no matches)" }
            } else if (targetArg == "." || targetArg == "./") {
                val matches = workspace.searchFiles(threadId, pattern, FileScope.BOT)
                if (matches.isEmpty()) "(no matches)" else matches.joinToString("\n")
            } else {
                val (relPath, scope) = resolveScopeAndPath(targetArg)
                val text = workspace.readFileText(threadId, relPath, scope)
                text.lines()
                    .mapIndexedNotNull { idx, line ->
                        if (line.contains(pattern, ignoreCase = ignoreCase)) "${idx + 1}: $line" else null
                    }
                    .joinToString("\n")
                    .ifEmpty { "(no matches)" }
            }
        }

        "sort" -> {
            val reverse = args.any { it == "-r" }
            val fileArg = args.firstOrNull { !it.startsWith("-") }
            val lines = readArgOrStdin(threadId, fileArg, stdin).lines()
            (if (reverse) lines.sortedDescending() else lines.sorted()).joinToString("\n")
        }

        "uniq" -> {
            val fileArg = args.firstOrNull { !it.startsWith("-") }
            readArgOrStdin(threadId, fileArg, stdin).lines().distinct().joinToString("\n")
        }

        "base64" -> {
            val decode = args.any { it == "-d" }
            val target = args.firstOrNull { !it.startsWith("-") }
            val input = readFileIfExistsOrLiteral(threadId, target, stdin)
            if (decode) {
                String(Base64.getDecoder().decode(input.trim()), Charsets.UTF_8)
            } else {
                Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))
            }
        }

        "sha256" -> hashCommand(threadId, args.firstOrNull(), stdin, "SHA-256")
        "md5" -> hashCommand(threadId, args.firstOrNull(), stdin, "MD5")

        "hexdump" -> {
            val (limitBytes, rest) = parseCountFlag(args, defaultCount = 128)
            val fileArg = rest.firstOrNull() ?: throw IllegalArgumentException("Usage: hexdump [-n N] <file>")
            val (relPath, scope) = resolveScopeAndPath(fileArg)
            val bytes = workspace.readFileBytes(threadId, relPath, scope).take(limitBytes.coerceIn(16, 1024))
            formatHexDump(bytes.toByteArray())
        }

        "strings" -> {
            val (minLen, rest) = parseCountFlag(args, defaultCount = 4)
            val fileArg = rest.firstOrNull() ?: throw IllegalArgumentException("Usage: strings [-n N] <file>")
            val (relPath, scope) = resolveScopeAndPath(fileArg)
            val bytes = workspace.readFileBytes(threadId, relPath, scope)
            extractPrintableStrings(bytes, minLen.coerceIn(3, 64))
                .take(80)
                .joinToString("\n")
                .ifEmpty { "(no printable strings)" }
        }

        "sh", "bash", "python", "python3" -> {
            val runner = scriptRunner
                ?: throw IllegalStateException("Script runner is not initialized in this sandbox.")
            val language = if (cmd.startsWith("python")) "python" else "bash"
            val inlineIdx = args.indexOf("-c")
            val (code, scriptPath) = if (inlineIdx >= 0 && inlineIdx + 1 < args.size) {
                args.subList(inlineIdx + 1, args.size).joinToString(" ") to null
            } else {
                val fileArg = args.firstOrNull { !it.startsWith("-") }
                    ?: throw IllegalArgumentException("Usage: $cmd <script_file> or $cmd -c \"<code>\"")
                val (relPath, scope) = resolveScopeAndPath(fileArg)
                workspace.readFileText(threadId, relPath, scope) to relPath
            }
            val result = runner.runScript(
                threadId = threadId,
                language = language,
                code = code,
                scriptPath = scriptPath
            )
            if (!result.isSuccess) {
                throw IllegalStateException(result.output)
            }
            result.output
        }

        else -> throw IllegalArgumentException(
            "Unknown command '$cmd'. Type 'help' for supported sandbox commands."
        )
    }

    private fun hashCommand(
        threadId: String,
        target: String?,
        stdin: String,
        algorithm: String
    ): String {
        val bytes = if (target != null) {
            val (relPath, scope) = resolveScopeAndPath(target)
            val file = runCatching { workspace.resolveConfined(threadId, relPath, scope) }.getOrNull()
            if (file != null && file.isFile) {
                workspace.readFileBytes(threadId, relPath, scope)
            } else {
                target.toByteArray(Charsets.UTF_8)
            }
        } else {
            stdin.toByteArray(Charsets.UTF_8)
        }
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    private fun resolveScopeAndPath(rawPath: String): Pair<String, FileScope> {
        val normalized = rawPath.trim().replace('\\', '/')
        return when {
            normalized == "/shared" || normalized == "shared" -> "." to FileScope.SHARED
            normalized.startsWith("/shared/") -> normalized.removePrefix("/shared/") to FileScope.SHARED
            else -> normalized to FileScope.BOT
        }
    }

    private fun readArgOrStdin(threadId: String, fileArg: String?, stdin: String): String {
        if (fileArg == null) return stdin
        val (relPath, scope) = resolveScopeAndPath(fileArg)
        return workspace.readFileText(threadId, relPath, scope)
    }

    private fun readFileIfExistsOrLiteral(threadId: String, arg: String?, stdin: String): String {
        if (arg == null) return stdin
        val (relPath, scope) = resolveScopeAndPath(arg)
        val file = runCatching { workspace.resolveConfined(threadId, relPath, scope) }.getOrNull()
        return if (file != null && file.isFile) {
            workspace.readFileText(threadId, relPath, scope)
        } else {
            arg
        }
    }

    private fun requireArg(args: List<String>, usage: String): String =
        args.firstOrNull() ?: throw IllegalArgumentException("Usage: $usage")

    private fun parseCountFlag(args: List<String>, defaultCount: Int): Pair<Int, List<String>> {
        var count = defaultCount
        val remaining = mutableListOf<String>()
        var i = 0
        while (i < args.size) {
            val token = args[i]
            if (token == "-n" && i + 1 < args.size) {
                count = args[i + 1].toIntOrNull()?.coerceIn(1, 500) ?: defaultCount
                i += 2
            } else if (token.startsWith("-n") && token.length > 2) {
                count = token.removePrefix("-n").toIntOrNull()?.coerceIn(1, 500) ?: defaultCount
                i++
            } else {
                remaining.add(token)
                i++
            }
        }
        return count to remaining
    }

    private fun formatHexDump(bytes: ByteArray): String = buildString {
        for (offset in bytes.indices step 16) {
            val end = minOf(offset + 16, bytes.size)
            append(String.format(Locale.US, "%04x  ", offset))
            for (i in offset until offset + 16) {
                if (i < end) {
                    append(String.format(Locale.US, "%02x ", bytes[i].toInt() and 0xFF))
                } else {
                    append("   ")
                }
            }
            append(" |")
            for (i in offset until end) {
                val c = bytes[i].toInt() and 0xFF
                append(if (c in 32..126) c.toChar() else '.')
            }
            appendLine("|")
        }
    }.trimEnd()

    private fun extractPrintableStrings(bytes: ByteArray, minLen: Int): List<String> {
        val found = mutableListOf<String>()
        val current = StringBuilder()
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v in 32..126) {
                current.append(v.toChar())
            } else {
                if (current.length >= minLen) found.add(current.toString())
                current.setLength(0)
            }
        }
        if (current.length >= minLen) found.add(current.toString())
        return found
    }

    private data class RedirectSpec(val targetPath: String, val append: Boolean)

    private fun splitRedirection(commandLine: String): Pair<String, RedirectSpec?> {
        var inSingle = false
        var inDouble = false
        for (i in commandLine.indices) {
            val ch = commandLine[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch == '>' && !inSingle && !inDouble -> {
                    val isAppend = i + 1 < commandLine.length && commandLine[i + 1] == '>'
                    val left = commandLine.substring(0, i).trim()
                    val right = commandLine.substring(i + if (isAppend) 2 else 1).trim().trim('"', '\'')
                    if (right.isEmpty()) throw IllegalArgumentException("Missing output file for redirection.")
                    return left to RedirectSpec(right, append = isAppend)
                }
            }
        }
        return commandLine to null
    }

    private fun splitPipeStages(commandLine: String): List<String> {
        val stages = mutableListOf<String>()
        val buf = StringBuilder()
        var inSingle = false
        var inDouble = false
        for (ch in commandLine) {
            when {
                ch == '\'' && !inDouble -> {
                    inSingle = !inSingle
                    buf.append(ch)
                }
                ch == '"' && !inSingle -> {
                    inDouble = !inDouble
                    buf.append(ch)
                }
                ch == '|' && !inSingle && !inDouble -> {
                    stages.add(buf.toString().trim())
                    buf.setLength(0)
                }
                else -> buf.append(ch)
            }
        }
        if (buf.isNotBlank()) stages.add(buf.toString().trim())
        return stages
    }

    internal fun tokenize(command: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (ch in command) {
            when {
                escaped -> {
                    current.append(ch)
                    escaped = false
                }
                ch == '\\' && !inSingle -> escaped = true
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch.isWhitespace() && !inSingle && !inDouble -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.setLength(0)
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }

    companion object {
        private const val MAX_OUTPUT_CHARS = 12_000

        private val HELP_TEXT = """
            Sandboxed Computer Commands (app-private workspace + /shared):
              Files:    ls [-la], find, tree, cat, head [-n N], tail [-n N], wc [-l|-w|-c]
                        touch, mkdir -p, rm, cp, mv, stat
              Text/RE:  echo, grep [-i], sort [-r], uniq, base64 [-d]
                        sha256, md5, hexdump [-n N], strings [-n N]
              Scripts:  bash/sh <file|-c code>, python/python3 <file|-c code>
              System:   pwd, whoami, uname, date, env, help
              Syntax:   Supports pipes (|) and file redirection (> and >>)
        """.trimIndent()
    }
}
