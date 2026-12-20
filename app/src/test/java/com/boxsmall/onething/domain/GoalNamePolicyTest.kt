package com.boxsmall.onething.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GoalNamePolicyTest {
    @Test
    fun trimsNameAndKeepsInternalSpaces() {
        assertEquals("每天 运动", GoalNamePolicy.normalize("  每天 运动  "))
    }

    @Test
    fun rejectsBlankAndMultilineNames() {
        assertThrows(IllegalArgumentException::class.java) { GoalNamePolicy.normalize("   ") }
        assertThrows(IllegalArgumentException::class.java) { GoalNamePolicy.normalize("目标\n备注") }
    }

    @Test
    fun draftValidationMatchesThePersistedName() {
        listOf("   ", "  " + "一".repeat(20), "二".repeat(21), "多\n行", "📚 15 分钟", "坏\u0000字符", "e" + "\u0301".repeat(2048)).forEach { draft ->
            assertEquals(runCatching { GoalNamePolicy.normalize(draft) }.isSuccess, GoalNamePolicy.isValidInput(draft))
        }
    }

    @Test
    fun composedEmojiCountsAsOneVisibleCharacter() {
        assertEquals(1, GoalNamePolicy.visibleLength("👨‍👩‍👧‍👦"))
    }

    @Test
    fun rejectsMoreThanTwentyVisibleCharacters() {
        assertThrows(IllegalArgumentException::class.java) {
            GoalNamePolicy.normalize("一".repeat(21))
        }
    }
}
