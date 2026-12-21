package com.example.domain.decompiler

import com.example.domain.hex.HexByteCodec
import java.util.Locale

enum class DecompilerInputMode(val label: String) {
    AUTO("Auto"),
    SMALI("Smali"),
    HEX_BYTECODE("Hex")
}

data class DecompilerStats(
    val className: String? = null,
    val methodCount: Int = 0,
    val instructionCount: Int = 0,
    val branchCount: Int = 0,
    val callCount: Int = 0,
    val stringLiterals: List<String> = emptyList()
)

data class DecompilerOutput(
    val detectedMode: DecompilerInputMode,
    val pseudoCode: String,
    val disassembly: String,
    val stats: DecompilerStats,
    val warning: String? = null
)

/**
 * Pure-Kotlin offline pseudo-code decompiler that translates raw Smali or
 * little-endian Dalvik hex bytecode into readable high-level Kotlin-like logic.
 */
object PseudoCodeDecompiler {

    val SAMPLE_SMALI: String = """
        .class public final Lcom/example/security/LicenseCheck;
        .super Ljava/lang/Object;

        .field private static final DEBUG:Z = false

        .method public verify(Ljava/lang/String;I)Z
            .registers 5
            const-string v0, "BINNY-PRO"
            const/4 v1, 0x0
            if-eqz p1, :cond_fail
            invoke-virtual {p1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v2
            if-eqz v2, :cond_ok
            const/4 v3, 0x7
            if-ge p2, v3, :cond_fail
            :cond_ok
            const/4 v1, 0x1
            return v1
            :cond_fail
            return v1
        .end method
    """.trimIndent()

    fun decompile(
        rawInput: String,
        mode: DecompilerInputMode = DecompilerInputMode.AUTO
    ): DecompilerOutput {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return DecompilerOutput(
                detectedMode = if (mode == DecompilerInputMode.AUTO) DecompilerInputMode.SMALI else mode,
                pseudoCode = "",
                disassembly = "",
                stats = DecompilerStats()
            )
        }

        val resolvedMode = when (mode) {
            DecompilerInputMode.AUTO -> if (looksLikeHexBytecode(trimmed)) {
                DecompilerInputMode.HEX_BYTECODE
            } else {
                DecompilerInputMode.SMALI
            }
            else -> mode
        }

        return when (resolvedMode) {
            DecompilerInputMode.HEX_BYTECODE -> decompileDalvikHex(trimmed)
            DecompilerInputMode.SMALI, DecompilerInputMode.AUTO -> decompileSmali(trimmed)
        }
    }

    fun looksLikeHexBytecode(input: String): Boolean {
        val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.startsWith(".") || it.startsWith(":") || it.startsWith("invoke-") || it.startsWith("const") || it.startsWith("if-") || it.startsWith("return") }) {
            return false
        }
        val cleaned = input
            .replace("0x", "", ignoreCase = true)
            .replace(",", "")
            .replace(Regex("\\s+"), "")
        return cleaned.length >= 4 && cleaned.length % 2 == 0 && cleaned.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
    }

    fun decompileDalvikHex(rawHex: String): DecompilerOutput {
        val bytes = runCatching { HexByteCodec.parseHexInput(rawHex) }.getOrElse { err ->
            return DecompilerOutput(
                detectedMode = DecompilerInputMode.HEX_BYTECODE,
                pseudoCode = "// Could not parse hex bytecode: ${err.message}",
                disassembly = "",
                stats = DecompilerStats(),
                warning = err.message
            )
        }

        val disasmLines = mutableListOf<String>()
        val syntheticSmali = mutableListOf<String>()
        syntheticSmali.add(".method public decodedSlice()V")

        var pc = 0
        var unknownCount = 0
        while (pc + 1 < bytes.size) {
            val opcode = bytes[pc].toInt() and 0xFF
            val argByte = bytes[pc + 1].toInt() and 0xFF
            val unitOffset = pc / 2
            val hexPair = "${HexByteCodec.formatByte(bytes[pc])} ${HexByteCodec.formatByte(bytes[pc + 1])}"

            val (consumedBytes, smaliLine, extraHex) = decodeDalvikInstruction(
                opcode = opcode,
                argByte = argByte,
                bytes = bytes,
                pc = pc,
                unitOffset = unitOffset
            )
            if (smaliLine.startsWith("// unknown")) unknownCount++
            val fullHex = if (extraHex.isNotEmpty()) "$hexPair $extraHex" else hexPair
            disasmLines.add(String.format(Locale.US, "%04X:  %-14s %s", pc, fullHex, smaliLine))
            if (!smaliLine.startsWith("//")) {
                syntheticSmali.add("    $smaliLine")
            } else {
                syntheticSmali.add("    # $smaliLine")
            }
            pc += consumedBytes.coerceAtLeast(2)
        }

        if (pc < bytes.size) {
            val trailing = HexByteCodec.formatByte(bytes[pc])
            disasmLines.add(String.format(Locale.US, "%04X:  %-14s // trailing byte", pc, trailing))
        }
        syntheticSmali.add(".end method")

        val translated = decompileSmali(syntheticSmali.joinToString("\n"))
        val warning = when {
            unknownCount > 0 -> "Decoded with $unknownCount unrecognized opcode(s); paste Smali or ask the bot for full context."
            else -> null
        }

        return DecompilerOutput(
            detectedMode = DecompilerInputMode.HEX_BYTECODE,
            pseudoCode = translated.pseudoCode,
            disassembly = disasmLines.joinToString("\n"),
            stats = translated.stats,
            warning = warning
        )
    }

    private data class DecodedInsn(
        val consumedBytes: Int,
        val smali: String,
        val extraHex: String = ""
    )

    private fun decodeDalvikInstruction(
        opcode: Int,
        argByte: Int,
        bytes: ByteArray,
        pc: Int,
        unitOffset: Int
    ): DecodedInsn {
        val loNibble = argByte and 0x0F
        val hiNibble = (argByte ushr 4) and 0x0F

        fun readU16(byteOffset: Int): Int? =
            if (byteOffset + 1 < bytes.size) {
                (bytes[byteOffset].toInt() and 0xFF) or
                    ((bytes[byteOffset + 1].toInt() and 0xFF) shl 8)
            } else null

        fun readS16(byteOffset: Int): Int? = readU16(byteOffset)?.toShort()?.toInt()

        fun extraHexSlice(from: Int, count: Int): String =
            (from until minOf(from + count, bytes.size))
                .joinToString(" ") { HexByteCodec.formatByte(bytes[it]) }

        return when (opcode) {
            0x00 -> DecodedInsn(2, "nop")
            0x01 -> DecodedInsn(2, "move v$loNibble, v$hiNibble")
            0x04 -> DecodedInsn(2, "move-wide v$loNibble, v$hiNibble")
            0x07 -> DecodedInsn(2, "move-object v$loNibble, v$hiNibble")
            0x0A -> DecodedInsn(2, "move-result v$argByte")
            0x0B -> DecodedInsn(2, "move-result-wide v$argByte")
            0x0C -> DecodedInsn(2, "move-result-object v$argByte")
            0x0D -> DecodedInsn(2, "move-exception v$argByte")
            0x0E -> DecodedInsn(2, "return-void")
            0x0F -> DecodedInsn(2, "return v$argByte")
            0x10 -> DecodedInsn(2, "return-wide v$argByte")
            0x11 -> DecodedInsn(2, "return-object v$argByte")
            0x12 -> {
                val signed = if (hiNibble >= 8) hiNibble - 16 else hiNibble
                DecodedInsn(2, "const/4 v$loNibble, $signed")
            }
            0x13 -> {
                val imm = readS16(pc + 2)
                if (imm != null) {
                    DecodedInsn(4, "const/16 v$argByte, $imm", extraHexSlice(pc + 2, 2))
                } else {
                    DecodedInsn(2, "// truncated const/16 v$argByte")
                }
            }
            0x14 -> {
                if (pc + 5 < bytes.size) {
                    val v = (bytes[pc + 2].toInt() and 0xFF) or
                        ((bytes[pc + 3].toInt() and 0xFF) shl 8) or
                        ((bytes[pc + 4].toInt() and 0xFF) shl 16) or
                        ((bytes[pc + 5].toInt() and 0xFF) shl 24)
                    DecodedInsn(6, "const v$argByte, 0x${Integer.toHexString(v)}", extraHexSlice(pc + 2, 4))
                } else {
                    DecodedInsn(2, "// truncated const v$argByte")
                }
            }
            0x1A -> {
                val idx = readU16(pc + 2)
                if (idx != null) {
                    DecodedInsn(4, "const-string v$argByte, \"str@0x${idx.toString(16)}\"", extraHexSlice(pc + 2, 2))
                } else {
                    DecodedInsn(2, "// truncated const-string v$argByte")
                }
            }
            0x21 -> DecodedInsn(2, "array-length v$loNibble, v$hiNibble")
            0x27 -> DecodedInsn(2, "throw v$argByte")
            0x28 -> {
                val rel = argByte.toByte().toInt()
                val target = (unitOffset + rel) * 2
                DecodedInsn(2, "goto :off_${String.format(Locale.US, "%04X", target.coerceAtLeast(0))}")
            }
            in 0x32..0x37 -> {
                val opName = when (opcode) {
                    0x32 -> "if-eq"
                    0x33 -> "if-ne"
                    0x34 -> "if-lt"
                    0x35 -> "if-ge"
                    0x36 -> "if-gt"
                    else -> "if-le"
                }
                val rel = readS16(pc + 2)
                if (rel != null) {
                    val target = (unitOffset + rel) * 2
                    DecodedInsn(
                        4,
                        "$opName v$loNibble, v$hiNibble, :off_${String.format(Locale.US, "%04X", target.coerceAtLeast(0))}",
                        extraHexSlice(pc + 2, 2)
                    )
                } else {
                    DecodedInsn(2, "// truncated $opName")
                }
            }
            in 0x38..0x3D -> {
                val opName = when (opcode) {
                    0x38 -> "if-eqz"
                    0x39 -> "if-nez"
                    0x3A -> "if-ltz"
                    0x3B -> "if-gez"
                    0x3C -> "if-gtz"
                    else -> "if-lez"
                }
                val rel = readS16(pc + 2)
                if (rel != null) {
                    val target = (unitOffset + rel) * 2
                    DecodedInsn(
                        4,
                        "$opName v$argByte, :off_${String.format(Locale.US, "%04X", target.coerceAtLeast(0))}",
                        extraHexSlice(pc + 2, 2)
                    )
                } else {
                    DecodedInsn(2, "// truncated $opName")
                }
            }
            in 0x7B..0x80 -> {
                val opName = when (opcode) {
                    0x7B -> "neg-int"
                    0x7C -> "not-int"
                    0x7D -> "neg-long"
                    0x7E -> "not-long"
                    0x7F -> "neg-float"
                    else -> "neg-double"
                }
                DecodedInsn(2, "$opName v$loNibble, v$hiNibble")
            }
            in 0x90..0x9B -> {
                val opName = binaryIntOpcodeName(opcode - 0x90)
                if (pc + 3 < bytes.size) {
                    val vB = bytes[pc + 2].toInt() and 0xFF
                    val vC = bytes[pc + 3].toInt() and 0xFF
                    DecodedInsn(4, "$opName v$argByte, v$vB, v$vC", extraHexSlice(pc + 2, 2))
                } else {
                    DecodedInsn(2, "// truncated $opName")
                }
            }
            in 0xB0..0xBB -> {
                val opName = "${binaryIntOpcodeName(opcode - 0xB0)}/2addr"
                DecodedInsn(2, "$opName v$loNibble, v$hiNibble")
            }
            in 0x6E..0x72 -> {
                val invokeType = when (opcode) {
                    0x6E -> "invoke-virtual"
                    0x6F -> "invoke-super"
                    0x70 -> "invoke-direct"
                    0x71 -> "invoke-static"
                    else -> "invoke-interface"
                }
                val methodIdx = readU16(pc + 2)
                if (methodIdx != null && pc + 5 < bytes.size) {
                    val argCount = hiNibble
                    val regs = decodeInvokeRegs(argCount, loNibble, bytes[pc + 4].toInt() and 0xFF, bytes[pc + 5].toInt() and 0xFF)
                    DecodedInsn(
                        6,
                        "$invokeType {$regs}, Lref;->method_0x${methodIdx.toString(16)}()V",
                        extraHexSlice(pc + 2, 4)
                    )
                } else {
                    DecodedInsn(2, "// truncated $invokeType")
                }
            }
            else -> DecodedInsn(2, "// unknown opcode 0x${HexByteCodec.formatByte(opcode.toByte())}")
        }
    }

    private fun decodeInvokeRegs(count: Int, g: Int, cd: Int, ef: Int): String {
        val c = cd and 0x0F
        val d = (cd ushr 4) and 0x0F
        val e = ef and 0x0F
        val f = (ef ushr 4) and 0x0F
        return listOf(c, d, e, f, g).take(count.coerceIn(0, 5)).joinToString(", ") { "v$it" }
    }

    private fun binaryIntOpcodeName(index: Int): String = when (index) {
        0 -> "add-int"
        1 -> "sub-int"
        2 -> "mul-int"
        3 -> "div-int"
        4 -> "rem-int"
        5 -> "and-int"
        6 -> "or-int"
        7 -> "xor-int"
        8 -> "shl-int"
        9 -> "shr-int"
        10 -> "ushr-int"
        else -> "add-int"
    }

    fun decompileSmali(source: String): DecompilerOutput {
        val lines = source.lines()
        val out = mutableListOf<String>()
        var indent = 0
        var className: String? = null
        var methodCount = 0
        var instructionCount = 0
        var branchCount = 0
        var callCount = 0
        val strings = linkedSetOf<String>()
        var lastCallExpr: String? = null
        val newInstanceHints = mutableMapOf<String, String>()

        fun emit(text: String) {
            out.add("    ".repeat(indent.coerceAtLeast(0)) + text)
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                emit("// ${line.removePrefix("#").trim()}")
                continue
            }

            when {
                line.startsWith(".class ") -> {
                    val descriptor = line.substringAfterLast(" ")
                    className = formatType(descriptor)
                    val mods = line.removePrefix(".class ").substringBeforeLast(" ").trim()
                    val header = if (mods.isNotBlank()) "$mods class $className {" else "class $className {"
                    emit(header)
                    indent++
                }

                line.startsWith(".super ") -> {
                    val superType = formatType(line.removePrefix(".super ").trim())
                    if (superType != "Object") {
                        emit("// extends $superType")
                    }
                }

                line.startsWith(".implements ") -> {
                    emit("// implements ${formatType(line.removePrefix(".implements ").trim())}")
                }

                line.startsWith(".field ") -> {
                    val fieldSpec = line.removePrefix(".field ").trim()
                    val eqSplit = fieldSpec.split("=", limit = 2)
                    val left = eqSplit[0].trim()
                    val initVal = eqSplit.getOrNull(1)?.trim()
                    val nameAndType = left.substringAfterLast(" ")
                    val mods = left.substringBeforeLast(" ", "").trim()
                    val name = nameAndType.substringBefore(":")
                    val type = formatType(nameAndType.substringAfter(":", "Any"))
                    val valOrVar = if ("final" in mods) "val" else "var"
                    val assign = if (initVal != null) " = $initVal" else ""
                    emit("$valOrVar $name: $type$assign")
                }

                line.startsWith(".method ") -> {
                    methodCount++
                    val spec = line.removePrefix(".method ").trim()
                    val signature = parseMethodSignature(spec)
                    emit("")
                    emit("$signature {")
                    indent++
                    lastCallExpr = null
                    newInstanceHints.clear()
                }

                line == ".end method" -> {
                    indent = (indent - 1).coerceAtLeast(if (className != null) 1 else 0)
                    emit("}")
                }

                line.startsWith(".registers ") || line.startsWith(".locals ") || line.startsWith(".line ") ||
                    line.startsWith(".source ") || line.startsWith(".annotation") || line.startsWith(".end annotation") -> {
                    // Metadata directives omitted for clean pseudo-code
                }

                line.startsWith(":") -> {
                    emit("$line")
                }

                line.startsWith("const-string") -> {
                    instructionCount++
                    val reg = line.substringAfter(" ").substringBefore(",").trim()
                    val strVal = line.substringAfter(",", "").trim()
                    val unquoted = strVal.removeSurrounding("\"")
                    strings.add(unquoted)
                    emit("$reg = $strVal")
                }

                line.startsWith("const") -> {
                    instructionCount++
                    val body = line.substringAfter(" ")
                    val reg = body.substringBefore(",").trim()
                    val literal = body.substringAfter(",").trim()
                    emit("$reg = $literal")
                }

                line.startsWith("move-result") -> {
                    instructionCount++
                    val reg = line.substringAfter(" ").trim()
                    val expr = lastCallExpr ?: "result"
                    emit("$reg = $expr")
                    lastCallExpr = null
                }

                line.startsWith("move-exception") -> {
                    instructionCount++
                    val reg = line.substringAfter(" ").trim()
                    emit("$reg = caughtException")
                }

                line.startsWith("move") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 2) {
                        emit("${parts[0]} = ${parts[1]}")
                    }
                }

                line.startsWith("new-instance") -> {
                    instructionCount++
                    val reg = line.substringAfter(" ").substringBefore(",").trim()
                    val type = formatType(line.substringAfter(",").trim())
                    newInstanceHints[reg] = type
                    emit("$reg = allocate $type()")
                }

                line.startsWith("check-cast") -> {
                    instructionCount++
                    val reg = line.substringAfter(" ").substringBefore(",").trim()
                    val type = formatType(line.substringAfter(",").trim())
                    emit("$reg = $reg as $type")
                }

                line.startsWith("instance-of") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 3) {
                        emit("${parts[0]} = ${parts[1]} is ${formatType(parts[2])}")
                    }
                }

                line.startsWith("array-length") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 2) {
                        emit("${parts[0]} = ${parts[1]}.size")
                    }
                }

                line.startsWith("aget") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 3) {
                        emit("${parts[0]} = ${parts[1]}[${parts[2]}]")
                    }
                }

                line.startsWith("aput") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 3) {
                        emit("${parts[1]}[${parts[2]}] = ${parts[0]}")
                    }
                }

                line.startsWith("iget") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 3) {
                        val fieldName = parts[2].substringAfter("->").substringBefore(":")
                        emit("${parts[0]} = ${parts[1]}.$fieldName")
                    }
                }

                line.startsWith("iput") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 3) {
                        val fieldName = parts[2].substringAfter("->").substringBefore(":")
                        emit("${parts[1]}.$fieldName = ${parts[0]}")
                    }
                }

                line.startsWith("sget") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 2) {
                        val owner = formatType(parts[1].substringBefore("->"))
                        val fieldName = parts[1].substringAfter("->").substringBefore(":")
                        emit("${parts[0]} = $owner.$fieldName")
                    }
                }

                line.startsWith("sput") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    if (parts.size >= 2) {
                        val owner = formatType(parts[1].substringBefore("->"))
                        val fieldName = parts[1].substringAfter("->").substringBefore(":")
                        emit("$owner.$fieldName = ${parts[0]}")
                    }
                }

                line.startsWith("invoke-") -> {
                    instructionCount++
                    callCount++
                    val invokeKind = line.substringBefore(" ")
                    val regsBlock = line.substringAfter("{", "").substringBefore("}", "").trim()
                    val regs = if (regsBlock.isEmpty()) emptyList() else regsBlock.split(",").map { it.trim() }
                    val target = line.substringAfter("},", "").trim()
                    val owner = formatType(target.substringBefore("->"))
                    val methodName = target.substringAfter("->").substringBefore("(")
                    val isStatic = invokeKind.startsWith("invoke-static")
                    val expr = when {
                        methodName == "<init>" && regs.isNotEmpty() -> {
                            val args = regs.drop(1).joinToString(", ")
                            val type = newInstanceHints[regs[0]] ?: owner
                            "${regs[0]} = $type($args)"
                        }
                        isStatic -> "$owner.$methodName(${regs.joinToString(", ")})"
                        regs.isNotEmpty() -> "${regs[0]}.$methodName(${regs.drop(1).joinToString(", ")})"
                        else -> "$owner.$methodName()"
                    }
                    lastCallExpr = expr
                    emit(expr)
                }

                line.startsWith("if-") -> {
                    instructionCount++
                    branchCount++
                    val op = line.substringBefore(" ")
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    val cond = when (op) {
                        "if-eqz" -> "${parts.getOrNull(0)} == 0"
                        "if-nez" -> "${parts.getOrNull(0)} != 0"
                        "if-ltz" -> "${parts.getOrNull(0)} < 0"
                        "if-gez" -> "${parts.getOrNull(0)} >= 0"
                        "if-gtz" -> "${parts.getOrNull(0)} > 0"
                        "if-lez" -> "${parts.getOrNull(0)} <= 0"
                        "if-eq" -> "${parts.getOrNull(0)} == ${parts.getOrNull(1)}"
                        "if-ne" -> "${parts.getOrNull(0)} != ${parts.getOrNull(1)}"
                        "if-lt" -> "${parts.getOrNull(0)} < ${parts.getOrNull(1)}"
                        "if-ge" -> "${parts.getOrNull(0)} >= ${parts.getOrNull(1)}"
                        "if-gt" -> "${parts.getOrNull(0)} > ${parts.getOrNull(1)}"
                        "if-le" -> "${parts.getOrNull(0)} <= ${parts.getOrNull(1)}"
                        else -> line
                    }
                    val label = parts.lastOrNull().orEmpty()
                    emit("if ($cond) goto $label")
                }

                line.startsWith("goto") -> {
                    instructionCount++
                    branchCount++
                    emit("goto ${line.substringAfter(" ").trim()}")
                }

                line == "return-void" -> {
                    instructionCount++
                    emit("return")
                }

                line.startsWith("return") -> {
                    instructionCount++
                    emit("return ${line.substringAfter(" ").trim()}")
                }

                line.startsWith("throw ") -> {
                    instructionCount++
                    emit("throw ${line.substringAfter(" ").trim()}")
                }

                line.startsWith("nop") -> {
                    instructionCount++
                }

                line.startsWith("neg-") || line.startsWith("not-") -> {
                    instructionCount++
                    val parts = line.substringAfter(" ").split(",").map { it.trim() }
                    val sym = if (line.startsWith("neg-")) "-" else "~"
                    if (parts.size >= 2) emit("${parts[0]} = $sym${parts[1]}")
                }

                else -> {
                    val mathOp = parseArithmeticOp(line)
                    instructionCount++
                    if (mathOp != null) {
                        emit(mathOp)
                    } else {
                        emit("// $line")
                    }
                }
            }
        }

        if (className != null) {
            indent = 0
            emit("}")
        }

        return DecompilerOutput(
            detectedMode = DecompilerInputMode.SMALI,
            pseudoCode = out.joinToString("\n").trim(),
            disassembly = source,
            stats = DecompilerStats(
                className = className,
                methodCount = methodCount,
                instructionCount = instructionCount,
                branchCount = branchCount,
                callCount = callCount,
                stringLiterals = strings.toList()
            )
        )
    }

    private fun parseArithmeticOp(line: String): String? {
        val opToken = line.substringBefore(" ")
        val symbol = when {
            opToken.startsWith("add-") -> "+"
            opToken.startsWith("sub-") -> "-"
            opToken.startsWith("mul-") -> "*"
            opToken.startsWith("div-") -> "/"
            opToken.startsWith("rem-") -> "%"
            opToken.startsWith("and-") -> "&"
            opToken.startsWith("or-") -> "|"
            opToken.startsWith("xor-") -> "^"
            opToken.startsWith("shl-") -> "shl"
            opToken.startsWith("shr-") -> "shr"
            opToken.startsWith("ushr-") -> "ushr"
            else -> return null
        }
        val args = line.substringAfter(" ").split(",").map { it.trim() }
        return when {
            opToken.contains("/2addr") && args.size >= 2 -> "${args[0]} = ${args[0]} $symbol ${args[1]}"
            args.size >= 3 -> "${args[0]} = ${args[1]} $symbol ${args[2]}"
            else -> null
        }
    }

    private fun parseMethodSignature(spec: String): String {
        val modsAndName = spec.substringBefore("(").trim()
        val name = modsAndName.substringAfterLast(" ")
        val mods = modsAndName.substringBeforeLast(" ", "").trim()
        val rawParams = spec.substringAfter("(", "").substringBefore(")", "")
        val rawRet = spec.substringAfter(")", "V").trim()
        val paramTypes = splitDescriptorTypes(rawParams).mapIndexed { idx, t -> "p${idx + 1}: ${formatType(t)}" }
        val retType = formatType(rawRet)
        val prefix = if (mods.isNotBlank()) "$mods fun" else "fun"
        return if (retType == "Unit") {
            "$prefix $name(${paramTypes.joinToString(", ")})"
        } else {
            "$prefix $name(${paramTypes.joinToString(", ")}): $retType"
        }
    }

    internal fun splitDescriptorTypes(descriptor: String): List<String> {
        val result = mutableListOf<String>()
        var i = 0
        while (i < descriptor.length) {
            val start = i
            while (i < descriptor.length && descriptor[i] == '[') i++
            if (i >= descriptor.length) break
            if (descriptor[i] == 'L') {
                val end = descriptor.indexOf(';', i)
                if (end < 0) break
                result.add(descriptor.substring(start, end + 1))
                i = end + 1
            } else {
                result.add(descriptor.substring(start, i + 1))
                i++
            }
        }
        return result
    }

    internal fun formatType(descriptor: String): String {
        val d = descriptor.trim()
        if (d.startsWith("[")) {
            return "Array<${formatType(d.substring(1))}>"
        }
        return when (d) {
            "V" -> "Unit"
            "Z" -> "Boolean"
            "B" -> "Byte"
            "S" -> "Short"
            "C" -> "Char"
            "I" -> "Int"
            "J" -> "Long"
            "F" -> "Float"
            "D" -> "Double"
            else -> if (d.startsWith("L") && d.endsWith(";")) {
                d.removePrefix("L").removeSuffix(";").substringAfterLast("/").replace('$', '.')
            } else {
                d
            }
        }
    }
}
