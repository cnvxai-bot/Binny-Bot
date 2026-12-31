package com.example.data.computer

import com.example.domain.model.FileScope
import com.example.domain.model.ShellCommandResult
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Real Linux shell runner backed by Android's built-in `/system/bin/sh` (mksh/toybox),
 * scoped to the app-private UID and starting inside each bot's workspace directory.
 * Falls back cleanly to [SandboxedShellRunner] when no POSIX shell binary is available
 * (for example in constrained JVM unit test environments).
 */
class RealLinuxShellService(
    private val workspace: BotFileWorkspace,
    private val fallbackSandbox: SandboxedShellRunner
) {
    private val cwdByThread = ConcurrentHashMap<String, File>()
    private val activeProcess = AtomicReference<Process?>()

    val shellBinaryPath: String? = listOf("/system/bin/sh", "/bin/sh")
        .firstOrNull { path ->
            val f = File(path)
            f.exists() && f.canExecute()
        }

    val isRealShellAvailable: Boolean
        get() = shellBinaryPath != null

    fun currentWorkingDirDisplay(threadId: String): String {
        val botRoot = workspace.rootFor(threadId, FileScope.BOT).canonicalFile
        val sharedRoot = workspace.rootFor(threadId, FileScope.SHARED).canonicalFile
        val appRoot = sharedRoot.parentFile?.canonicalFile ?: botRoot
        val cwd = currentWorkingDir(threadId, botRoot, sharedRoot, appRoot)
        return formatDisplayDir(cwd, botRoot, sharedRoot, appRoot)
    }

    fun cancelCurrent(): Boolean {
        val proc = activeProcess.getAndSet(null) ?: return false
        return try {
            proc.destroyForcibly()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun execute(threadId: String, rawCommand: String): ShellCommandResult {
        val trimmed = rawCommand.trim()
        val botRoot = workspace.rootFor(threadId, FileScope.BOT).canonicalFile
        val sharedRoot = workspace.rootFor(threadId, FileScope.SHARED).canonicalFile
        val appRoot = sharedRoot.parentFile?.canonicalFile ?: botRoot
        val currentCwd = currentWorkingDir(threadId, botRoot, sharedRoot, appRoot)
        val displayCwd = formatDisplayDir(currentCwd, botRoot, sharedRoot, appRoot)

        if (trimmed.isEmpty()) {
            return ShellCommandResult(
                command = rawCommand,
                output = "",
                isSuccess = true,
                workingDir = displayCwd,
                durationMs = 0L,
                exitCode = 0,
                isRealShell = isRealShellAvailable
            )
        }

        val shellPath = shellBinaryPath ?: return fallbackSandbox.execute(threadId, rawCommand)

        val startNs = System.nanoTime()

        // Handle standalone `cd` directly so working directory stays confined to app-private workspace.
        if (isStandaloneCd(trimmed)) {
            return handleCdCommand(
                threadId = threadId,
                rawCommand = rawCommand,
                trimmed = trimmed,
                currentCwd = currentCwd,
                botRoot = botRoot,
                sharedRoot = sharedRoot,
                appRoot = appRoot,
                startNs = startNs
            )
        }

        // Provide a friendly built-in helper for checking available shell tools.
        if (trimmed == "help") {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            return ShellCommandResult(
                command = rawCommand,
                output = buildLinuxHelpText(shellPath, displayCwd),
                isSuccess = true,
                workingDir = displayCwd,
                durationMs = elapsedMs,
                exitCode = 0,
                isRealShell = true
            )
        }

        val tmpDir = File(appRoot, ".tmp").apply { mkdirs() }
        val wrappedCommand = "$trimmed\n__EC__=$?\necho \"$PWD_MARKER\$PWD\"\nexit \$__EC__"

        var process: Process? = null
        return try {
            val builder = ProcessBuilder(shellPath, "-c", wrappedCommand)
                .directory(currentCwd)
                .redirectErrorStream(true)

            val env = builder.environment()
            env["HOME"] = botRoot.path
            env["PWD"] = currentCwd.path
            env["BOT_ID"] = threadId
            env["SHARED"] = sharedRoot.path
            env["TMPDIR"] = tmpDir.path
            env["TERM"] = "xterm-256color"
            val existingPath = System.getenv("PATH")
            env["PATH"] = existingPath?.takeIf { it.isNotBlank() }
                ?: "/system/bin:/system/xbin:/usr/bin:/bin"

            process = builder.start()
            activeProcess.set(process)

            val outputBuilder = StringBuilder()
            var truncated = false
            val readerThread = Thread {
                try {
                    InputStreamReader(process.inputStream, Charsets.UTF_8).use { reader ->
                        val buffer = CharArray(2048)
                        while (true) {
                            val read = reader.read(buffer)
                            if (read == -1) break
                            synchronized(outputBuilder) {
                                val remaining = MAX_READ_CHARS - outputBuilder.length
                                if (remaining > 0) {
                                    outputBuilder.append(buffer, 0, minOf(read, remaining))
                                } else {
                                    truncated = true
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Process destroyed or stream closed during cancellation/timeout.
                }
            }.apply {
                isDaemon = true
                start()
            }

            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(400L)
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                val partial = synchronized(outputBuilder) { outputBuilder.toString() }
                    .let { stripPwdMarker(it).first }
                    .trimEnd('\n')
                    .take(MAX_OUTPUT_CHARS)
                val timeoutMsg = buildString {
                    if (partial.isNotEmpty()) appendLine(partial)
                    append("Process timed out after ${TIMEOUT_SECONDS}s and was terminated.")
                }
                return ShellCommandResult(
                    command = rawCommand,
                    output = timeoutMsg,
                    isSuccess = false,
                    workingDir = displayCwd,
                    durationMs = elapsedMs,
                    exitCode = 124,
                    isRealShell = true
                )
            }

            readerThread.join(800L)
            val exitCode = process.exitValue()
            val rawOut = synchronized(outputBuilder) { outputBuilder.toString() }
            val (cleanOut, reportedPwd) = stripPwdMarker(rawOut)

            val updatedCwd = if (!reportedPwd.isNullOrBlank()) {
                val candidate = File(reportedPwd).canonicalFile
                if (candidate.exists() && candidate.isDirectory && isWithin(candidate, appRoot)) {
                    cwdByThread[threadId] = candidate
                    candidate
                } else {
                    currentCwd
                }
            } else {
                currentCwd
            }

            val finalOutput = buildString {
                val trimmedBody = cleanOut.trimEnd('\n').take(MAX_OUTPUT_CHARS)
                append(trimmedBody)
                if (truncated || cleanOut.length > MAX_OUTPUT_CHARS) {
                    if (isNotEmpty()) append('\n')
                    append("... (output truncated at ${MAX_OUTPUT_CHARS} chars)")
                }
            }

            workspace.invalidateListingCache(threadId)

            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ShellCommandResult(
                command = rawCommand,
                output = finalOutput,
                isSuccess = exitCode == 0,
                workingDir = formatDisplayDir(updatedCwd, botRoot, sharedRoot, appRoot),
                durationMs = elapsedMs,
                exitCode = exitCode,
                isRealShell = true
            )
        } catch (e: Exception) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            ShellCommandResult(
                command = rawCommand,
                output = "Shell error: ${e.message ?: e::class.simpleName}",
                isSuccess = false,
                workingDir = displayCwd,
                durationMs = elapsedMs,
                exitCode = 1,
                isRealShell = true
            )
        } finally {
            activeProcess.compareAndSet(process, null)
        }
    }

    private fun handleCdCommand(
        threadId: String,
        rawCommand: String,
        trimmed: String,
        currentCwd: File,
        botRoot: File,
        sharedRoot: File,
        appRoot: File,
        startNs: Long
    ): ShellCommandResult {
        val arg = trimmed.removePrefix("cd").trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")

        val target = when {
            arg.isEmpty() || arg == "~" -> botRoot
            arg.startsWith("~/") -> File(botRoot, arg.removePrefix("~/"))
            arg == "/shared" -> sharedRoot
            arg.startsWith("/shared/") -> File(sharedRoot, arg.removePrefix("/shared/"))
            arg.startsWith("/") -> File(arg)
            else -> File(currentCwd, arg)
        }.canonicalFile

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        return when {
            !isWithin(target, appRoot) -> ShellCommandResult(
                command = rawCommand,
                output = "cd: restricted to app workspace directory",
                isSuccess = false,
                workingDir = formatDisplayDir(currentCwd, botRoot, sharedRoot, appRoot),
                durationMs = elapsedMs,
                exitCode = 1,
                isRealShell = true
            )

            !target.exists() || !target.isDirectory -> ShellCommandResult(
                command = rawCommand,
                output = "cd: $arg: No such directory",
                isSuccess = false,
                workingDir = formatDisplayDir(currentCwd, botRoot, sharedRoot, appRoot),
                durationMs = elapsedMs,
                exitCode = 1,
                isRealShell = true
            )

            else -> {
                cwdByThread[threadId] = target
                val newDisplay = formatDisplayDir(target, botRoot, sharedRoot, appRoot)
                ShellCommandResult(
                    command = rawCommand,
                    output = "",
                    isSuccess = true,
                    workingDir = newDisplay,
                    durationMs = elapsedMs,
                    exitCode = 0,
                    isRealShell = true
                )
            }
        }
    }

    private fun isStandaloneCd(trimmed: String): Boolean {
        if (trimmed != "cd" && !trimmed.startsWith("cd ")) return false
        return !trimmed.contains("&&") &&
            !trimmed.contains("||") &&
            !trimmed.contains(';') &&
            !trimmed.contains('|')
    }

    private fun currentWorkingDir(
        threadId: String,
        botRoot: File,
        sharedRoot: File,
        appRoot: File
    ): File {
        val existing = cwdByThread[threadId]?.canonicalFile
        if (existing != null && existing.exists() && existing.isDirectory && isWithin(existing, appRoot)) {
            return existing
        }
        cwdByThread[threadId] = botRoot
        return botRoot
    }

    private fun formatDisplayDir(cwd: File, botRoot: File, sharedRoot: File, appRoot: File): String {
        val cwdPath = cwd.canonicalPath
        val botPath = botRoot.canonicalPath
        val sharedPath = sharedRoot.canonicalPath
        val appPath = appRoot.canonicalPath
        return when {
            cwdPath == botPath -> "~"
            cwdPath.startsWith(botPath + File.separator) ->
                "~/" + cwdPath.removePrefix(botPath + File.separator).replace(File.separatorChar, '/')
            cwdPath == sharedPath -> "/shared"
            cwdPath.startsWith(sharedPath + File.separator) ->
                "/shared/" + cwdPath.removePrefix(sharedPath + File.separator).replace(File.separatorChar, '/')
            cwdPath == appPath -> "/workspace"
            cwdPath.startsWith(appPath + File.separator) ->
                "/" + cwdPath.removePrefix(appPath + File.separator).replace(File.separatorChar, '/')
            else -> cwdPath
        }
    }

    private fun isWithin(candidate: File, root: File): Boolean {
        val cPath = candidate.canonicalPath
        val rPath = root.canonicalPath
        return cPath == rPath || cPath.startsWith(rPath + File.separator)
    }

    private fun stripPwdMarker(raw: String): Pair<String, String?> {
        val markerIdx = raw.lastIndexOf(PWD_MARKER)
        if (markerIdx < 0) return raw to null
        val before = raw.substring(0, markerIdx)
        val after = raw.substring(markerIdx + PWD_MARKER.length)
            .lineSequence()
            .firstOrNull()
            ?.trim()
        return before to after
    }

    private fun buildLinuxHelpText(shellPath: String, displayCwd: String): String = """
        Real Linux Shell ($shellPath)
        Working Dir: $displayCwd (bot workspace root: ~)
        Shared Dir:  ${'$'}SHARED (/shared)

        Supports real POSIX/toybox commands, pipes (|), redirects (>, >>), && and ||:
          ls -la, pwd, cd <dir>, cat, grep, find, sed, awk, wc, head, tail
          mkdir, rm, cp, mv, chmod, touch, stat, du -sh *, df -h
          uname -a, id, whoami, ps, free -h, uptime, env, date, echo

        Type 'clear' to clear output or switch to Sandbox mode in the toolbar.
    """.trimIndent()

    private companion object {
        const val TIMEOUT_SECONDS = 15L
        const val MAX_OUTPUT_CHARS = 24_000
        const val MAX_READ_CHARS = 32_000
        const val PWD_MARKER = "__OPENCODE_PWD__:"
    }
}
