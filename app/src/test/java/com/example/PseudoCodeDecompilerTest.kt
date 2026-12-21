package com.example

import com.example.domain.decompiler.DecompilerInputMode
import com.example.domain.decompiler.PseudoCodeDecompiler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PseudoCodeDecompilerTest {

    @Test
    fun `decompile translates sample smali into readable high-level logic and extracts stats`() {
        val out = PseudoCodeDecompiler.decompile(PseudoCodeDecompiler.SAMPLE_SMALI, DecompilerInputMode.AUTO)

        assertEquals(DecompilerInputMode.SMALI, out.detectedMode)
        assertEquals("LicenseCheck", out.stats.className)
        assertEquals(1, out.stats.methodCount)
        assertTrue(out.stats.branchCount >= 3)
        assertTrue(out.stats.callCount >= 1)
        assertTrue(out.stats.stringLiterals.contains("BINNY-PRO"))

        assertTrue(out.pseudoCode.contains("class LicenseCheck"))
        assertTrue(out.pseudoCode.contains("fun verify(p1: String, p2: Int): Boolean"))
        assertTrue(out.pseudoCode.contains("""v0 = "BINNY-PRO""""))
        assertTrue(out.pseudoCode.contains("p1.equals(v0)"))
        assertTrue(out.pseudoCode.contains("if (p1 == 0) goto :cond_fail"))
        assertTrue(out.pseudoCode.contains("return v1"))
    }

    @Test
    fun `decompileDalvikHex disassembles and translates raw opcodes into pseudo-code`() {
        // 12 10 -> const/4 v0, 1
        // 90 02 00 01 -> add-int v2, v0, v1
        // 38 02 02 00 -> if-eqz v2, +2
        // 0F 02 -> return v2
        // 0E 00 -> return-void
        val rawHex = "12 10 90 02 00 01 38 02 02 00 0F 02 0E 00"
        val out = PseudoCodeDecompiler.decompile(rawHex, DecompilerInputMode.AUTO)

        assertEquals(DecompilerInputMode.HEX_BYTECODE, out.detectedMode)
        assertTrue(out.disassembly.contains("const/4 v0, 1"))
        assertTrue(out.disassembly.contains("add-int v2, v0, v1"))
        assertTrue(out.disassembly.contains("if-eqz v2"))
        assertTrue(out.disassembly.contains("return v2"))
        assertTrue(out.disassembly.contains("return-void"))

        assertTrue(out.pseudoCode.contains("v0 = 1"))
        assertTrue(out.pseudoCode.contains("v2 = v0 + v1"))
        assertTrue(out.pseudoCode.contains("if (v2 == 0) goto"))
        assertTrue(out.pseudoCode.contains("return v2"))
        assertTrue(out.pseudoCode.contains("return"))
    }

    @Test
    fun `decompile rejects malformed hex gracefully with warning`() {
        val out = PseudoCodeDecompiler.decompile("ZZ 11", DecompilerInputMode.HEX_BYTECODE)
        assertTrue(out.warning != null)
        assertTrue(out.pseudoCode.contains("Could not parse hex bytecode"))
    }
}
