package com.nuvio.tv.islamic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrMatrixTest {
    private val inputs = listOf(
        "http://192.168.1.50:8088/?pin=1234",
        "http://10.0.0.5:8088/?pin=9999",
        "http://192.168.0.100:8088/?pin=0421&token=abcdef0123456789"
    )

    @Test
    fun finderPatternsAndDarkModuleAreValid() {
        for (text in inputs) {
            val qr = QrMatrix.encode(text)
            assertFinder(qr.modules, 0, 0)
            assertFinder(qr.modules, 0, qr.size - 7)
            assertFinder(qr.modules, qr.size - 7, 0)
            assertTrue("Dark module must be set for $text", qr.modules[qr.size - 8][8])
        }
    }

    @Test
    fun formatBitsCopy1MatchesCopy2AndPassBch15_5() {
        for (text in inputs) {
            val qr = QrMatrix.encode(text)
            val m = qr.modules
            val n = qr.size

            // Copy 1 (around top-left finder)
            val c1 = IntArray(15)
            for (i in 0..5) c1[i] = if (m[8][i]) 1 else 0
            c1[6] = if (m[8][7]) 1 else 0
            c1[7] = if (m[8][8]) 1 else 0
            c1[8] = if (m[7][8]) 1 else 0
            for (i in 9..14) c1[i] = if (m[14 - i][8]) 1 else 0

            // Copy 2 (bottom-left column + top-right row)
            val c2 = IntArray(15)
            for (i in 0..6) c2[i] = if (m[n - 1 - i][8]) 1 else 0
            for (i in 7..14) c2[i] = if (m[8][n - 15 + i]) 1 else 0

            var f1 = 0
            var f2 = 0
            for (i in 0..14) {
                f1 = (f1 shl 1) or c1[i]
                f2 = (f2 shl 1) or c2[i]
            }
            assertEquals("Format copy mismatch for $text", f1, f2)

            // Unmask with ISO-18004 mask 0x5412 and verify BCH(15,5) remainder == 0
            val unmasked = f1 xor 0x5412
            var rem = unmasked
            val gen = 0x537
            for (bit in 14 downTo 10) {
                if (((rem shr bit) and 1) != 0) {
                    rem = rem xor (gen shl (bit - 10))
                }
            }
            assertEquals("BCH(15,5) failed for $text", 0, rem)
        }
    }

    private fun assertFinder(m: Array<BooleanArray>, r0: Int, c0: Int) {
        for (dr in 0..6) {
            for (dc in 0..6) {
                val outer = dr == 0 || dr == 6 || dc == 0 || dc == 6
                val center = dr in 2..4 && dc in 2..4
                val expected = outer || center
                assertEquals("Finder mismatch at ($r0+$dr,$c0+$dc)", expected, m[r0 + dr][c0 + dc])
            }
        }
    }
}
