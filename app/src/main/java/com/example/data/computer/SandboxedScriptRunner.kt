package com.example.data.computer

import com.example.domain.model.FileScope
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale

data class ScriptExecutionResult(
    val language: String,
    val scriptPath: String?,
    val output: String,
    val isSuccess: Boolean,
    val durationMs: Long
)

/**
 * Pure-Kotlin sandboxed interpreter for agent-authored Bash and Python-subset scripts.
 * Operates strictly on [BotFileWorkspace] with hard step/loop/output limits and zero OS exec calls.
 */
class SandboxedScriptRunner(
    private val workspace: BotFileWorkspace,
    private val shellRunner: SandboxedShellRunner
) {
    fun runScript(
        threadId: String,
        language: String,
        code: String,
        scriptPath: String? = null,
        customEnvVars: Map<String, String> = emptyMap()
    ): ScriptExecutionResult {
        val startNs = System.nanoTime()
        val normLang = language.trim().lowercase(Locale.ROOT)
        val isPython = normLang in setOf("py", "python", "python3")
        val isBash = normLang in setOf("sh", "bash", "shell", "zsh")
        if (!isPython && !isBash) {
            return ScriptExecutionResult(
                language = language,
                scriptPath = scriptPath,
                output = "Error: Unsupported script language '$language'. Use 'bash' or 'python'.",
                isSuccess = false,
                durationMs = elapsedMs(startNs)
            )
        }

        val out = StringBuilder()
        var steps = 0

        return try {
            if (isBash) {
                executeBash(threadId, code, customEnvVars, out) {
                    if (++steps > MAX_STEPS) throw IllegalStateException("Script exceeded max step limit ($MAX_STEPS).")
                }
            } else {
                executePythonSubset(threadId, code, customEnvVars, out) {
                    if (++steps > MAX_STEPS) throw IllegalStateException("Script exceeded max step limit ($MAX_STEPS).")
                }
            }
            val text = out.toString().trimEnd('\n').take(MAX_OUTPUT_CHARS)
            ScriptExecutionResult(
                language = if (isPython) "python" else "bash",
                scriptPath = scriptPath,
                output = text.ifBlank { "(script completed with no stdout)" },
                isSuccess = true,
                durationMs = elapsedMs(startNs)
            )
        } catch (e: Exception) {
            val partial = out.toString().trimEnd('\n')
            val msg = buildString {
                if (partial.isNotBlank()) appendLine(partial)
                append("Error: ${e.message ?: e::class.simpleName}")
            }
            ScriptExecutionResult(
                language = if (isPython) "python" else "bash",
                scriptPath = scriptPath,
                output = msg.take(MAX_OUTPUT_CHARS),
                isSuccess = false,
                durationMs = elapsedMs(startNs)
            )
        }
    }

    // -------------------------------------------------------------------------
    // Sandboxed Bash Interpreter
    // -------------------------------------------------------------------------

    private fun executeBash(
        threadId: String,
        code: String,
        customEnvVars: Map<String, String>,
        out: StringBuilder,
        tick: () -> Unit
    ) {
        val vars = linkedMapOf(
            "HOME" to "/workspace/$threadId",
            "SHARED" to "/shared",
            "BOT_ID" to threadId,
            "PWD" to "/workspace/$threadId"
        ).apply {
            putAll(customEnvVars)
        }
        val lines = code.replace("\r\n", "\n").split('\n')
        execBashBlock(threadId, lines, 0, lines.size, vars, out, tick)
    }

    private fun execBashBlock(
        threadId: String,
        lines: List<String>,
        start: Int,
        end: Int,
        vars: MutableMap<String, String>,
        out: StringBuilder,
        tick: () -> Unit
    ) {
        var i = start
        while (i < end) {
            tick()
            val raw = lines[i].trim()
            if (raw.isEmpty() || raw.startsWith("#")) {
                i++
                continue
            }

            if (raw.startsWith("for ") && raw.contains(" in ")) {
                val doIdx = findBlockKeyword(lines, i, end, "do")
                val doneIdx = findMatchingBashEnd(lines, i, end, "for ", "done")
                val header = raw.removePrefix("for ").substringBefore(";").trim()
                val varName = header.substringBefore(" in ").trim()
                val itemsExpr = header.substringAfter(" in ").trim()
                val expandedItems = expandBashVars(threadId, itemsExpr, vars, tick)
                    .split(Regex("\\s+"))
                    .filter { it.isNotEmpty() }
                val bodyStart = if (raw.contains("; do")) i + 1 else (doIdx + 1)
                var iter = 0
                for (item in expandedItems) {
                    if (++iter > MAX_LOOP_ITERS) break
                    vars[varName] = item.trim('"', '\'')
                    execBashBlock(threadId, lines, bodyStart, doneIdx, vars, out, tick)
                }
                i = doneIdx + 1
                continue
            }

            if (raw.startsWith("if ")) {
                val fiIdx = findMatchingBashEnd(lines, i, end, "if ", "fi")
                val cond = raw.removePrefix("if ").substringBefore(";").trim()
                val condTrue = evalBashCondition(threadId, cond, vars, tick)
                val thenStart = if (raw.contains("; then")) i + 1 else findBlockKeyword(lines, i, fiIdx, "then") + 1
                val elseIdx = findTopLevelElse(lines, thenStart, fiIdx)
                if (condTrue) {
                    execBashBlock(threadId, lines, thenStart, elseIdx ?: fiIdx, vars, out, tick)
                } else if (elseIdx != null) {
                    execBashBlock(threadId, lines, elseIdx + 1, fiIdx, vars, out, tick)
                }
                i = fiIdx + 1
                continue
            }

            if (raw == "then" || raw == "do" || raw == "done" || raw == "fi" || raw == "else") {
                i++
                continue
            }

            val strippedExport = raw.removePrefix("export ").trim()
            val assignMatch = BASH_ASSIGN_REGEX.matchEntire(strippedExport)
            if (assignMatch != null) {
                val name = assignMatch.groupValues[1]
                val rawVal = assignMatch.groupValues[2].trim()
                vars[name] = expandBashVars(threadId, unquote(rawVal), vars, tick)
                i++
                continue
            }

            val expanded = expandBashVars(threadId, raw, vars, tick)
            val res = shellRunner.execute(threadId, expanded, vars)
            if (!res.isSuccess) {
                throw IllegalStateException("Line ${i + 1} failed: ${res.output}")
            }
            if (res.output.isNotEmpty()) {
                out.appendLine(res.output)
            }
            i++
        }
    }

    private fun evalBashCondition(
        threadId: String,
        cond: String,
        vars: MutableMap<String, String>,
        tick: () -> Unit
    ): Boolean {
        val cleaned = cond.trim().removeSurrounding("[[", "]]").removeSurrounding("[", "]").trim()
        val expanded = expandBashVars(threadId, cleaned, vars, tick)
        val tokens = shellRunner.tokenize(expanded)
        if (tokens.isEmpty()) return false
        return when {
            tokens[0] == "-f" && tokens.size >= 2 -> {
                val (rel, scope) = resolveScopePath(tokens[1])
                runCatching { workspace.resolveConfined(threadId, rel, scope).isFile }.getOrDefault(false)
            }
            tokens[0] == "-d" && tokens.size >= 2 -> {
                val (rel, scope) = resolveScopePath(tokens[1])
                runCatching { workspace.resolveConfined(threadId, rel, scope).isDirectory }.getOrDefault(false)
            }
            tokens[0] == "-n" && tokens.size >= 2 -> tokens[1].isNotEmpty()
            tokens[0] == "-z" && tokens.size >= 2 -> tokens[1].isEmpty()
            tokens.size >= 3 && (tokens[1] == "=" || tokens[1] == "==") -> tokens[0] == tokens[2]
            tokens.size >= 3 && tokens[1] == "!=" -> tokens[0] != tokens[2]
            else -> shellRunner.execute(threadId, expanded).isSuccess
        }
    }

    private fun expandBashVars(
        threadId: String,
        input: String,
        vars: Map<String, String>,
        tick: () -> Unit
    ): String {
        var result = input
        // Command substitution $(...)
        var guard = 0
        while (result.contains("$(") && guard++ < 8) {
            tick()
            val start = result.indexOf("$(")
            val end = findMatchingParen(result, start + 1)
            if (end <= start + 1) break
            val innerCmd = result.substring(start + 2, end).trim()
            val subExpanded = expandBashVars(threadId, innerCmd, vars, tick)
            val subRes = shellRunner.execute(threadId, subExpanded)
            result = result.substring(0, start) + subRes.output.trim() + result.substring(end + 1)
        }
        // ${VAR} and $VAR
        result = Regex("""\$\{([A-Za-z_][A-Za-z0-9_]*)\}""").replace(result) { m ->
            vars[m.groupValues[1]].orEmpty()
        }
        result = Regex("""\$([A-Za-z_][A-Za-z0-9_]*)""").replace(result) { m ->
            vars[m.groupValues[1]].orEmpty()
        }
        return result
    }

    private fun findBlockKeyword(lines: List<String>, start: Int, end: Int, kw: String): Int {
        for (i in start until end) {
            val t = lines[i].trim()
            if (t == kw || t.endsWith("; $kw")) return i
        }
        throw IllegalStateException("Missing '$kw' keyword in script.")
    }

    private fun findMatchingBashEnd(lines: List<String>, start: Int, end: Int, openPrefix: String, closeKw: String): Int {
        var depth = 0
        for (i in start until end) {
            val t = lines[i].trim()
            if (t.startsWith(openPrefix)) depth++
            if (t == closeKw) {
                depth--
                if (depth == 0) return i
            }
        }
        throw IllegalStateException("Missing '$closeKw' in script.")
    }

    private fun findTopLevelElse(lines: List<String>, start: Int, end: Int): Int? {
        var depth = 0
        for (i in start until end) {
            val t = lines[i].trim()
            if (t.startsWith("if ")) depth++
            else if (t == "fi") depth--
            else if (t == "else" && depth == 0) return i
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Sandboxed Python-Subset Interpreter (RE / Data Automation)
    // -------------------------------------------------------------------------

    private fun executePythonSubset(
        threadId: String,
        code: String,
        customEnvVars: Map<String, String>,
        out: StringBuilder,
        tick: () -> Unit
    ) {
        val pyEnvVars = linkedMapOf(
            "HOME" to "/workspace/$threadId",
            "SHARED" to "/shared",
            "BOT_ID" to threadId
        ).apply {
            putAll(customEnvVars)
        }
        val env = linkedMapOf<String, Any?>(
            PY_ENV_STORAGE_KEY to pyEnvVars
        )
        val lines = code.replace("\r\n", "\n").split('\n')
        execPyBlock(threadId, lines, 0, lines.size, 0, env, out, tick)
    }

    private fun execPyBlock(
        threadId: String,
        lines: List<String>,
        start: Int,
        end: Int,
        baseIndent: Int,
        env: MutableMap<String, Any?>,
        out: StringBuilder,
        tick: () -> Unit
    ) {
        var i = start
        while (i < end) {
            tick()
            val rawLine = lines[i]
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                i++
                continue
            }
            val indent = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            if (indent < baseIndent) return

            // Allow standard helper module imports as no-ops (built-in safe equivalents)
            if (trimmed.startsWith("import ") || trimmed.startsWith("from ")) {
                val allowed = listOf("base64", "hashlib", "re", "json", "binascii", "math", "os", "sys", "time")
                val mentioned = trimmed.removePrefix("import ").removePrefix("from ").trim().substringBefore(' ').substringBefore(',')
                if (mentioned !in allowed) {
                    throw IllegalArgumentException(
                        "Unsupported Python import '$mentioned'. Sandbox supports: ${allowed.joinToString(", ")}."
                    )
                }
                i++
                continue
            }

            if (trimmed.startsWith("for ") && trimmed.endsWith(":")) {
                val bodyRange = findPyBlockEnd(lines, i + 1, end, indent)
                val header = trimmed.removePrefix("for ").removeSuffix(":").trim()
                val varName = header.substringBefore(" in ").trim()
                val iterExpr = header.substringAfter(" in ").trim()
                val iterable = toPyList(evalPyExpr(threadId, iterExpr, env))
                var count = 0
                for (item in iterable) {
                    if (++count > MAX_LOOP_ITERS) break
                    env[varName] = item
                    execPyBlock(threadId, lines, i + 1, bodyRange, indent + 1, env, out, tick)
                }
                i = bodyRange
                continue
            }

            if (trimmed.startsWith("if ") && trimmed.endsWith(":")) {
                val cond = evalPyExpr(threadId, trimmed.removePrefix("if ").removeSuffix(":").trim(), env)
                val ifBodyEnd = findPyBlockEnd(lines, i + 1, end, indent)
                var nextIdx = ifBodyEnd
                var elseStart: Int? = null
                var elseEnd = ifBodyEnd
                if (ifBodyEnd < end) {
                    val maybeElse = lines[ifBodyEnd].trim()
                    val maybeIndent = lines[ifBodyEnd].indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                    if (maybeElse == "else:" && maybeIndent == indent) {
                        elseStart = ifBodyEnd + 1
                        elseEnd = findPyBlockEnd(lines, elseStart, end, indent)
                        nextIdx = elseEnd
                    }
                }
                if (isTruthy(cond)) {
                    execPyBlock(threadId, lines, i + 1, ifBodyEnd, indent + 1, env, out, tick)
                } else if (elseStart != null) {
                    execPyBlock(threadId, lines, elseStart, elseEnd, indent + 1, env, out, tick)
                }
                i = nextIdx
                continue
            }

            if (trimmed.startsWith("print(") && trimmed.endsWith(")")) {
                val inner = trimmed.removePrefix("print(").removeSuffix(")")
                val args = splitTopLevelArgs(inner)
                val rendered = args.joinToString(" ") { arg ->
                    formatPyVal(evalPyExpr(threadId, arg.trim(), env))
                }
                out.appendLine(rendered)
                i++
                continue
            }

            // open(path, 'w'|'a').write(content)
            val writeMatch = PY_OPEN_WRITE_REGEX.matchEntire(trimmed)
            if (writeMatch != null) {
                val pathVal = formatPyVal(evalPyExpr(threadId, writeMatch.groupValues[1].trim(), env))
                val mode = writeMatch.groupValues[2].trim().trim('"', '\'')
                val contentVal = formatPyVal(evalPyExpr(threadId, writeMatch.groupValues[3].trim(), env))
                val (rel, scope) = resolveScopePath(pathVal)
                workspace.writeFile(
                    threadId = threadId,
                    relativePath = rel,
                    content = contentVal,
                    scope = scope,
                    append = mode.contains("a")
                )
                i++
                continue
            }

            val assignMatch = PY_ASSIGN_REGEX.matchEntire(trimmed)
            if (assignMatch != null) {
                val name = assignMatch.groupValues[1]
                val expr = assignMatch.groupValues[2].trim()
                env[name] = evalPyExpr(threadId, expr, env)
                i++
                continue
            }

            throw IllegalArgumentException(
                "Unsupported Python statement on line ${i + 1}: '$trimmed'"
            )
        }
    }

    private fun evalPyExpr(threadId: String, rawExpr: String, env: Map<String, Any?>): Any? {
        val expr = rawExpr.trim()
        if (expr.isEmpty()) return ""
        if (expr == "True") return true
        if (expr == "False") return false
        if (expr == "None") return null

        // f-string
        if ((expr.startsWith("f\"") && expr.endsWith("\"")) || (expr.startsWith("f'") && expr.endsWith("'"))) {
            val inner = expr.substring(2, expr.length - 1)
            return Regex("""\{([^}]+)\}""").replace(inner) { m ->
                formatPyVal(evalPyExpr(threadId, m.groupValues[1], env))
            }
        }
        // Regular string literal
        if ((expr.startsWith("\"") && expr.endsWith("\"") && countOuterQuotes(expr, '"')) ||
            (expr.startsWith("'") && expr.endsWith("'") && countOuterQuotes(expr, '\''))
        ) {
            return unescapeString(expr.substring(1, expr.length - 1))
        }
        // Hex / Int literals
        if (expr.startsWith("0x") || expr.startsWith("0X")) {
            return expr.substring(2).toLongOrNull(16) ?: expr
        }
        expr.toLongOrNull()?.let { return it }
        // List literal [...]
        if (expr.startsWith("[") && expr.endsWith("]")) {
            val inside = expr.substring(1, expr.length - 1).trim()
            if (inside.isEmpty()) return emptyList<Any?>()
            return splitTopLevelArgs(inside).map { evalPyExpr(threadId, it, env) }
        }

        // open(path).read() or open(path, 'r').read()
        PY_OPEN_READ_REGEX.matchEntire(expr)?.let { m ->
            val pathVal = formatPyVal(evalPyExpr(threadId, m.groupValues[1].trim(), env))
            val (rel, scope) = resolveScopePath(pathVal)
            return workspace.readFileText(threadId, rel, scope)
        }

        // Common module helpers
        @Suppress("UNCHECKED_CAST")
        val pyEnvVars = env[PY_ENV_STORAGE_KEY] as? Map<String, String> ?: emptyMap()
        when {
            expr == "sys.version" -> return "3.11.0 (OpenCode Sandbox VM)"
            expr == "sys.platform" -> return "android-sandbox"
            expr == "time.time()" -> return System.currentTimeMillis() / 1000L
            expr == "os.environ" -> return pyEnvVars.entries.joinToString(", ", "{", "}") { (k, v) -> "'$k': '$v'" }
            (expr.startsWith("os.getenv(") || expr.startsWith("os.environ.get(")) && expr.endsWith(")") -> {
                val prefix = if (expr.startsWith("os.getenv(")) "os.getenv(" else "os.environ.get("
                val args = splitTopLevelArgs(expr.removePrefix(prefix).removeSuffix(")"))
                val key = formatPyVal(evalPyExpr(threadId, args.firstOrNull().orEmpty(), env))
                val fallback = args.getOrNull(1)?.let { formatPyVal(evalPyExpr(threadId, it, env)) } ?: ""
                return pyEnvVars[key] ?: fallback
            }
            expr.startsWith("os.environ[") && expr.endsWith("]") -> {
                val keyExpr = expr.removePrefix("os.environ[").removeSuffix("]")
                val key = formatPyVal(evalPyExpr(threadId, keyExpr, env))
                return pyEnvVars[key] ?: throw IllegalArgumentException("KeyError: '$key'")
            }
            expr.startsWith("base64.b64encode(") && expr.endsWith(")") -> {
                val arg = evalPyExpr(threadId, expr.removePrefix("base64.b64encode(").removeSuffix(")"), env)
                return Base64.getEncoder().encodeToString(formatPyVal(arg).toByteArray(Charsets.UTF_8))
            }
            expr.startsWith("base64.b64decode(") && expr.endsWith(")") -> {
                val arg = evalPyExpr(threadId, expr.removePrefix("base64.b64decode(").removeSuffix(")"), env)
                return String(Base64.getDecoder().decode(formatPyVal(arg).trim()), Charsets.UTF_8)
            }
            expr.startsWith("hashlib.sha256(") && expr.endsWith(".hexdigest()") -> {
                val inner = expr.removePrefix("hashlib.sha256(").removeSuffix(").hexdigest()")
                val arg = formatPyVal(evalPyExpr(threadId, inner, env))
                return digestHex("SHA-256", arg.toByteArray(Charsets.UTF_8))
            }
            expr.startsWith("hashlib.md5(") && expr.endsWith(".hexdigest()") -> {
                val inner = expr.removePrefix("hashlib.md5(").removeSuffix(").hexdigest()")
                val arg = formatPyVal(evalPyExpr(threadId, inner, env))
                return digestHex("MD5", arg.toByteArray(Charsets.UTF_8))
            }
            expr.startsWith("re.findall(") && expr.endsWith(")") -> {
                val args = splitTopLevelArgs(expr.removePrefix("re.findall(").removeSuffix(")"))
                if (args.size >= 2) {
                    val pattern = formatPyVal(evalPyExpr(threadId, args[0].removePrefix("r"), env))
                    val target = formatPyVal(evalPyExpr(threadId, args[1], env))
                    return Regex(pattern).findAll(target).map { it.value }.toList()
                }
            }
            expr.startsWith("len(") && expr.endsWith(")") -> {
                val v = evalPyExpr(threadId, expr.removePrefix("len(").removeSuffix(")"), env)
                return when (v) {
                    is List<*> -> v.size.toLong()
                    else -> formatPyVal(v).length.toLong()
                }
            }
            expr.startsWith("str(") && expr.endsWith(")") -> {
                return formatPyVal(evalPyExpr(threadId, expr.removePrefix("str(").removeSuffix(")"), env))
            }
            expr.startsWith("int(") && expr.endsWith(")") -> {
                val args = splitTopLevelArgs(expr.removePrefix("int(").removeSuffix(")"))
                val text = formatPyVal(evalPyExpr(threadId, args[0], env)).trim()
                val radix = args.getOrNull(1)?.trim()?.toIntOrNull() ?: 10
                return text.removePrefix("0x").removePrefix("0X").toLong(radix)
            }
            expr.startsWith("hex(") && expr.endsWith(")") -> {
                val num = toLong(evalPyExpr(threadId, expr.removePrefix("hex(").removeSuffix(")"), env))
                return "0x${num.toString(16)}"
            }
            expr.startsWith("ord(") && expr.endsWith(")") -> {
                val s = formatPyVal(evalPyExpr(threadId, expr.removePrefix("ord(").removeSuffix(")"), env))
                return s.firstOrNull()?.code?.toLong() ?: 0L
            }
            expr.startsWith("chr(") && expr.endsWith(")") -> {
                val n = toLong(evalPyExpr(threadId, expr.removePrefix("chr(").removeSuffix(")"), env))
                return n.toInt().toChar().toString()
            }
            expr.startsWith("range(") && expr.endsWith(")") -> {
                val args = splitTopLevelArgs(expr.removePrefix("range(").removeSuffix(")"))
                    .map { toLong(evalPyExpr(threadId, it, env)) }
                val r = when (args.size) {
                    1 -> 0L until args[0]
                    else -> args[0] until args[1]
                }
                return r.take(MAX_LOOP_ITERS)
            }
            expr.endsWith(".splitlines()") -> {
                val target = formatPyVal(evalPyExpr(threadId, expr.removeSuffix(".splitlines()"), env))
                return target.lines()
            }
            expr.endsWith(".strip()") -> {
                return formatPyVal(evalPyExpr(threadId, expr.removeSuffix(".strip()"), env)).trim()
            }
            expr.endsWith(".lower()") -> {
                return formatPyVal(evalPyExpr(threadId, expr.removeSuffix(".lower()"), env)).lowercase(Locale.ROOT)
            }
            expr.endsWith(".upper()") -> {
                return formatPyVal(evalPyExpr(threadId, expr.removeSuffix(".upper()"), env)).uppercase(Locale.ROOT)
            }
        }

        // Binary comparisons & arithmetic / XOR
        for (op in listOf("==", "!=", ">=", "<=", ">", "<")) {
            val idx = findTopLevelOperator(expr, op)
            if (idx > 0) {
                val left = evalPyExpr(threadId, expr.substring(0, idx), env)
                val right = evalPyExpr(threadId, expr.substring(idx + op.length), env)
                return when (op) {
                    "==" -> formatPyVal(left) == formatPyVal(right)
                    "!=" -> formatPyVal(left) != formatPyVal(right)
                    ">=" -> toLong(left) >= toLong(right)
                    "<=" -> toLong(left) <= toLong(right)
                    ">" -> toLong(left) > toLong(right)
                    else -> toLong(left) < toLong(right)
                }
            }
        }
        for (op in listOf("+", "-", "*", "/", "%", "^")) {
            val idx = findTopLevelOperator(expr, op)
            if (idx > 0) {
                val left = evalPyExpr(threadId, expr.substring(0, idx), env)
                val right = evalPyExpr(threadId, expr.substring(idx + 1), env)
                if (op == "+" && (left is String || right is String)) {
                    return formatPyVal(left) + formatPyVal(right)
                }
                val l = toLong(left)
                val r = toLong(right)
                return when (op) {
                    "+" -> l + r
                    "-" -> l - r
                    "*" -> l * r
                    "/" -> if (r == 0L) throw ArithmeticException("Division by zero") else l / r
                    "%" -> if (r == 0L) throw ArithmeticException("Modulo by zero") else l % r
                    else -> l xor r
                }
            }
        }

        if (env.containsKey(expr)) return env[expr]
        throw IllegalArgumentException("Unknown Python expression: '$expr'")
    }

    private fun findPyBlockEnd(lines: List<String>, start: Int, end: Int, parentIndent: Int): Int {
        var i = start
        while (i < end) {
            val t = lines[i].trim()
            if (t.isNotEmpty() && !t.startsWith("#")) {
                val indent = lines[i].indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                if (indent <= parentIndent) return i
            }
            i++
        }
        return end
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        val result = mutableListOf<String>()
        val buf = StringBuilder()
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (ch in input) {
            when {
                ch == '\'' && !inDouble -> { inSingle = !inSingle; buf.append(ch) }
                ch == '"' && !inSingle -> { inDouble = !inDouble; buf.append(ch) }
                !inSingle && !inDouble && (ch == '(' || ch == '[') -> { depth++; buf.append(ch) }
                !inSingle && !inDouble && (ch == ')' || ch == ']') -> { depth--; buf.append(ch) }
                !inSingle && !inDouble && depth == 0 && ch == ',' -> {
                    result.add(buf.toString())
                    buf.setLength(0)
                }
                else -> buf.append(ch)
            }
        }
        if (buf.isNotBlank()) result.add(buf.toString())
        return result
    }

    private fun findTopLevelOperator(expr: String, op: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i <= expr.length - op.length) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble && (ch == '(' || ch == '[') -> depth++
                !inSingle && !inDouble && (ch == ')' || ch == ']') -> depth--
                !inSingle && !inDouble && depth == 0 && expr.startsWith(op, i) -> {
                    if (op == "+" || op == "-") {
                        val prev = expr.substring(0, i).trimEnd().lastOrNull()
                        if (prev != null && prev !in listOf('(', '[', ',')) return i
                    } else {
                        return i
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun findMatchingParen(s: String, openIdx: Int): Int {
        var depth = 0
        for (i in openIdx until s.length) {
            if (s[i] == '(') depth++
            else if (s[i] == ')') {
                depth--
                if (depth == 0) return i
            }
        }
        return -1
    }

    private fun countOuterQuotes(s: String, quote: Char): Boolean {
        var escaped = false
        for (i in 1 until s.length - 1) {
            val c = s[i]
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == quote) {
                return false
            }
        }
        return true
    }

    private fun unescapeString(s: String): String =
        s.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"").replace("\\'", "'")

    private fun unquote(s: String): String =
        if ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'"))) {
            s.substring(1, s.length - 1)
        } else s

    private fun resolveScopePath(rawPath: String): Pair<String, FileScope> {
        val norm = rawPath.trim().replace('\\', '/')
        return when {
            norm == "/shared" -> "." to FileScope.SHARED
            norm.startsWith("/shared/") -> norm.removePrefix("/shared/") to FileScope.SHARED
            else -> norm to FileScope.BOT
        }
    }

    private fun digestHex(alg: String, bytes: ByteArray): String =
        MessageDigest.getInstance(alg).digest(bytes)
            .joinToString("") { String.format(Locale.US, "%02x", it) }

    private fun formatPyVal(v: Any?): String = when (v) {
        null -> "None"
        is List<*> -> v.joinToString(", ", "[", "]") { formatPyVal(it) }
        else -> v.toString()
    }

    private fun toPyList(v: Any?): List<Any?> = when (v) {
        is List<*> -> v
        is String -> v.map { it.toString() }
        else -> listOf(v)
    }

    private fun toLong(v: Any?): Long = when (v) {
        is Long -> v
        is Int -> v.toLong()
        is Boolean -> if (v) 1L else 0L
        else -> v?.toString()?.trim()?.toLongOrNull()
            ?: throw IllegalArgumentException("Expected integer value, got '$v'")
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Long -> v != 0L
        is String -> v.isNotEmpty()
        is List<*> -> v.isNotEmpty()
        else -> true
    }

    private fun elapsedMs(startNs: Long): Long = (System.nanoTime() - startNs) / 1_000_000L

    companion object {
        private const val MAX_STEPS = 800
        private const val MAX_LOOP_ITERS = 200
        private const val MAX_OUTPUT_CHARS = 12_000
        private const val PY_ENV_STORAGE_KEY = "__py_sandbox_env__"
        private val BASH_ASSIGN_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)=(.*)$""")
        private val PY_ASSIGN_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+)$""")
        private val PY_OPEN_READ_REGEX = Regex("""^open\(([^,)]+)(?:,\s*[^)]+)?\)\.read\(\)$""")
        private val PY_OPEN_WRITE_REGEX = Regex("""^open\(([^,]+),\s*([^)]+)\)\.write\((.+)\)$""")
    }
}
