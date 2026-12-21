package com.example.domain.hex

import java.util.Locale

data class HexInspection(
    val offset: Int,
    val hexByte: String,
    val uint8: Int,
    val int8: Int,
    val uint16Le: Int?,
    val uint16Be: Int?,
    val int32Le: Int?,
    val int32Be: Int?,
    val binary: String,
    val ascii: String
)

object HexByteCodec {

    fun formatOffset(offset: Int): String =
        String.format(Locale.US, "%08X", offset.coerceAtLeast(0))

    fun formatByte(value: Byte): String =
        String.format(Locale.US, "%02X", value.toInt() and 0xFF)

    fun formatByteDump(bytes: ByteArray, startOffset: Int, length: Int = 32): String {
        val safeStart = startOffset.coerceIn(0, bytes.size)
        val safeEnd = (safeStart + length).coerceAtMost(bytes.size)
        val sb = StringBuilder()
        var offset = safeStart
        while (offset < safeEnd) {
            val rowEnd = (offset + 8).coerceAtMost(safeEnd)
            sb.append(formatOffset(offset)).append("  ")
            for (i in offset until offset + 8) {
                if (i < rowEnd) {
                    sb.append(formatByte(bytes[i])).append(' ')
                } else {
                    sb.append("   ")
                }
            }
            sb.append(" |")
            for (i in offset until rowEnd) {
                val c = bytes[i].toInt() and 0xFF
                sb.append(if (c in 32..126) c.toChar() else '.')
            }
            sb.append('|')
            if (rowEnd < safeEnd) sb.append('\n')
            offset += 8
        }
        return sb.toString()
    }

    fun toPrintableChar(value: Byte): Char {
        val c = value.toInt() and 0xFF
        return if (c in 32..126) c.toChar() else '.'
    }

    fun parseHexInput(raw: String): ByteArray {
        val cleaned = raw
            .replace("0x", "", ignoreCase = true)
            .replace(",", " ")
            .replace(Regex("\\s+"), "")
            .trim()
        if (cleaned.isEmpty()) {
            throw IllegalArgumentException("Hex input is empty.")
        }
        if (cleaned.length % 2 != 0) {
            throw IllegalArgumentException("Hex input must have an even number of digits.")
        }
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            val hi = cleaned[i * 2].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex character: '${cleaned[i * 2]}'")
            val lo = cleaned[i * 2 + 1].digitToIntOrNull(16)
                ?: throw IllegalArgumentException("Invalid hex character: '${cleaned[i * 2 + 1]}'")
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun parseSingleByte(raw: String): Byte {
        val parsed = parseHexInput(raw)
        if (parsed.size != 1) {
            throw IllegalArgumentException("Enter exactly 2 hex digits (00–FF).")
        }
        return parsed[0]
    }

    fun findPattern(haystack: ByteArray, pattern: ByteArray, startOffset: Int = 0): Int {
        if (pattern.isEmpty() || pattern.size > haystack.size) return -1
        val maxStart = haystack.size - pattern.size
        val from = if (startOffset < 0 || startOffset > maxStart) 0 else startOffset
        for (i in from..maxStart) {
            var matched = true
            for (j in pattern.indices) {
                if (haystack[i + j] != pattern[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
        }
        // Wrap around once from the start if searching mid-buffer
        if (from > 0) {
            for (i in 0 until minOf(from, maxStart + 1)) {
                var matched = true
                for (j in pattern.indices) {
                    if (haystack[i + j] != pattern[j]) {
                        matched = false
                        break
                    }
                }
                if (matched) return i
            }
        }
        return -1
    }

    fun inspectAt(bytes: ByteArray, offset: Int): HexInspection? {
        if (offset !in bytes.indices) return null
        val b0 = bytes[offset].toInt() and 0xFF
        val uint16Le = if (offset + 1 < bytes.size) {
            b0 or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
        } else null
        val uint16Be = if (offset + 1 < bytes.size) {
            (b0 shl 8) or (bytes[offset + 1].toInt() and 0xFF)
        } else null
        val int32Le = if (offset + 3 < bytes.size) {
            b0 or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        } else null
        val int32Be = if (offset + 3 < bytes.size) {
            (b0 shl 24) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)
        } else null
        return HexInspection(
            offset = offset,
            hexByte = formatByte(bytes[offset]),
            uint8 = b0,
            int8 = bytes[offset].toInt(),
            uint16Le = uint16Le,
            uint16Be = uint16Be,
            int32Le = int32Le,
            int32Be = int32Be,
            binary = b0.toString(2).padStart(8, '0'),
            ascii = if (b0 in 32..126) "'${b0.toChar()}'" else "non-print"
        )
    }

    fun detectMagicFormat(bytes: ByteArray): String? {
        if (bytes.size >= 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            when {
                b0 == 0x64 && b1 == 0x65 && b2 == 0x78 && b3 == 0x0A -> return "DEX"
                b0 == 0x7F && b1 == 0x45 && b2 == 0x4C && b3 == 0x46 -> return "ELF"
                b0 == 0x50 && b1 == 0x4B && (b2 == 0x03 || b2 == 0x05) -> return "ZIP/APK"
                b0 == 0xCA && b1 == 0xFE && b2 == 0xBA && b3 == 0xBE -> return "CLASS"
                b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> return "PNG"
                b0 == 0x25 && b1 == 0x50 && b2 == 0x44 && b3 == 0x46 -> return "PDF"
                b0 == 0x03 && b1 == 0x00 && b2 == 0x08 && b3 == 0x00 -> return "AXML"
            }
        }
        if (bytes.size >= 15) {
            val prefix = String(bytes.copyOfRange(0, 15), Charsets.US_ASCII)
            if (prefix == "SQLite format 3") return "SQLITE"
        }
        return null
    }
}
