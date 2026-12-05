package space.altavox.domain.inventory

import java.util.Locale

data class Code39Run(val isBar: Boolean, val modules: Int)

object Code39BarcodeEngine {
    private const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. \$/+%"
    private val patterns = intArrayOf(
        0x034, 0x121, 0x061, 0x160, 0x031, 0x130, 0x070, 0x025, 0x124, 0x064,
        0x109, 0x049, 0x148, 0x019, 0x118, 0x058, 0x00D, 0x10C, 0x04C, 0x01C,
        0x103, 0x043, 0x142, 0x013, 0x112, 0x052, 0x007, 0x106, 0x046, 0x016,
        0x181, 0x0C1, 0x1C0, 0x091, 0x0D0, 0x190, 0x085, 0x184, 0x0C4, 0x0A8,
        0x0A2, 0x08A, 0x02A, 0x094
    )

    fun encode(value: String): List<Code39Run>? {
        val normalized = value.trim().uppercase(Locale.ROOT)
        if (normalized.isEmpty()) return null

        val framed = "*$normalized*"
        if (framed.any { it !in ALPHABET && it != '*' }) return null

        val runs = mutableListOf(Code39Run(isBar = false, modules = 10))
        framed.forEachIndexed { index, character ->
            val pattern = if (character == '*') patterns.last() else patterns[ALPHABET.indexOf(character)]
            for (element in 0..8) {
                val isWide = (pattern and (1 shl (8 - element))) != 0
                runs += Code39Run(isBar = element % 2 == 0, modules = if (isWide) 3 else 1)
            }
            if (index < framed.lastIndex) runs += Code39Run(isBar = false, modules = 1)
        }
        runs += Code39Run(isBar = false, modules = 10)
        return runs
    }
}
