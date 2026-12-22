package com.alkeyboard

import com.alkeyboard.ime.practiceScore
import org.junit.Assert.assertEquals
import org.junit.Test

class PracticeScoreTest {
    @Test
    fun scoresWholeWordsAndIgnoresTrailingPunctuation() {
        assertEquals(0, practiceScore("Good morning!", "good morning ").errors)
        assertEquals(1, practiceScore("see you tomorrow", "see tomorrow").errors)
        assertEquals(1, practiceScore("I want to go", "I went to go").errors)
        assertEquals(1, practiceScore("hello world", "hello there world").errors)
        assertEquals(0, practiceScore("Hasta mañana", "hasta mañana").errors)
        assertEquals(1, practiceScore("Hasta mañana", "hasta manana").errors)
    }
}
