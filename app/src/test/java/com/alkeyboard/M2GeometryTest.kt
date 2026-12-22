package com.alkeyboard

import com.alkeyboard.ime.uniqueLetterPositions
import org.junit.Assert.assertEquals
import org.junit.Test

class M2GeometryTest {
    @Test
    fun positionUsesCurrentMappingRatherThanOldLetter() {
        val positions = mapOf("q" to 1, "w" to 2, "e" to 3)
        assertEquals(mapOf('q' to 1, 'w' to 2, 'e' to 3), uniqueLetterPositions(positions) { it })
        assertEquals(mapOf('z' to 1, 'w' to 2, 'e' to 3), uniqueLetterPositions(positions) { if (it == "q") "z" else it })
    }

    @Test
    fun duplicateAndNonLetterMappingsDoNotProduceAmbiguousCenters() {
        val positions = mapOf("q" to 1, "w" to 2, "e" to 3, "r" to 4)
        val primary = mapOf("q" to "W", "w" to "w", "e" to "👍", "r" to "r")
        assertEquals(mapOf('r' to 4), uniqueLetterPositions(positions, primary::get))
    }
}
