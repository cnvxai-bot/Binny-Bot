package com.example

import com.example.data.computer.BotFileWorkspace
import com.example.domain.hex.HexByteCodec
import com.example.domain.model.FileScope
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HexByteCodecTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parseHexInput supports spaced prefixed and rejects invalid input`() {
        assertArrayEquals(
            byteArrayOf(0x64, 0x65, 0x78, 0x0A),
            HexByteCodec.parseHexInput("64 65 78 0a")
        )
        assertArrayEquals(
            byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()),
            HexByteCodec.parseHexInput("0xCAFEBABE")
        )
        assertEquals(0x7F.toByte(), HexByteCodec.parseSingleByte("7f"))

        var threwOdd = false
        try {
            HexByteCodec.parseHexInput("ABC")
        } catch (_: IllegalArgumentException) {
            threwOdd = true
        }
        assertTrue(threwOdd)

        var threwInvalid = false
        try {
            HexByteCodec.parseSingleByte("ZZ")
        } catch (_: IllegalArgumentException) {
            threwInvalid = true
        }
        assertTrue(threwInvalid)
    }

    @Test
    fun `detectMagicFormat identifies common reverse engineering binaries`() {
        assertEquals("DEX", HexByteCodec.detectMagicFormat(byteArrayOf(0x64, 0x65, 0x78, 0x0A, 0x30, 0x33, 0x35, 0x00)))
        assertEquals("ELF", HexByteCodec.detectMagicFormat(byteArrayOf(0x7F, 0x45, 0x4C, 0x46)))
        assertEquals("ZIP/APK", HexByteCodec.detectMagicFormat(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertEquals("CLASS", HexByteCodec.detectMagicFormat(byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte())))
        assertEquals("PNG", HexByteCodec.detectMagicFormat(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
        assertEquals("SQLITE", HexByteCodec.detectMagicFormat("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)))
        assertNull(HexByteCodec.detectMagicFormat(byteArrayOf(0x01, 0x02, 0x03, 0x04)))
    }

    @Test
    fun `inspectAt decodes little and big endian values accurately`() {
        val sample = byteArrayOf(0x34, 0x12, 0x00, 0x00)
        val info = HexByteCodec.inspectAt(sample, 0)
        assertNotNull(info)
        assertEquals("34", info?.hexByte)
        assertEquals(0x34, info?.uint8)
        assertEquals(0x1234, info?.uint16Le)
        assertEquals(0x3412, info?.uint16Be)
        assertEquals(0x00001234, info?.int32Le)
        assertEquals("00110100", info?.binary)
        assertEquals("'4'", info?.ascii)
    }

    @Test
    fun `findPattern locates and wraps around byte sequences`() {
        val haystack = byteArrayOf(0x00, 0x64, 0x65, 0x78, 0x01, 0x64, 0x65, 0x78)
        val needle = byteArrayOf(0x64, 0x65, 0x78)
        assertEquals(1, HexByteCodec.findPattern(haystack, needle, 0))
        assertEquals(5, HexByteCodec.findPattern(haystack, needle, 2))
        assertEquals(1, HexByteCodec.findPattern(haystack, needle, 6))
        assertEquals(-1, HexByteCodec.findPattern(haystack, byteArrayOf(0xFF.toByte()), 0))
    }

    @Test
    fun `file workspace writeFileBytes round trips raw binary safely`() {
        val workspace = BotFileWorkspace(tempFolder.newFolder("hex_ws"))
        val raw = byteArrayOf(0x00, 0x64, 0x65, 0x78, 0x0A, 0xFF.toByte(), 0x80.toByte(), 0x7F)
        workspace.writeFileBytes("bot-hex", "samples/head.dex", raw, FileScope.BOT)
        val readBack = workspace.readFileBytes("bot-hex", "samples/head.dex", FileScope.BOT)
        assertArrayEquals(raw, readBack)

        var threwEscape = false
        try {
            workspace.writeFileBytes("bot-hex", "../escape.bin", raw, FileScope.BOT)
        } catch (_: SecurityException) {
            threwEscape = true
        }
        assertTrue(threwEscape)
    }
}
