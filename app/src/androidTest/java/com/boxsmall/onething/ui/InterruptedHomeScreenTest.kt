package com.boxsmall.onething.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.OneThingTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class InterruptedHomeScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<TestHostActivity>()

    @Test
    fun oneMissingDayUsesYesterdayCopyAndHidesZeroStreak() {
        val today = LocalDate.now()
        showGoal(
            today = today,
            startDate = today.minusDays(2),
            completions = setOf(today.minusDays(2)),
        )

        composeRule.onNodeWithText("昨天没有记录").assertIsDisplayed()
        composeRule.onNodeWithText("累计完成 1 天").assertIsDisplayed()
        composeRule.onNodeWithText("当前连续").assertDoesNotExist()
    }

    @Test
    fun multipleMissingDaysUseGentleReturnCopy() {
        val today = LocalDate.now()
        showGoal(
            today = today,
            startDate = today.minusDays(4),
            completions = setOf(today.minusDays(4)),
        )

        composeRule.onNodeWithText("今天继续").assertIsDisplayed()
        composeRule.onNodeWithText("累计完成 1 天").assertIsDisplayed()
        composeRule.onNodeWithText("当前连续").assertDoesNotExist()
    }

    @Test
    fun clockRollbackBeforeCreationDisablesCompletion() {
        val today = LocalDate.of(2026, 12, 19)
        showGoal(today, today.plusDays(1), emptySet())
        composeRule.onNodeWithText("请检查系统日期").assertIsDisplayed()
        composeRule.onNodeWithText("我完成了").assertIsNotEnabled()
    }

    private fun showGoal(
        today: LocalDate,
        startDate: LocalDate,
        completions: Set<LocalDate>,
    ) {
        composeRule.setContent {
            OneThingTheme {
                HomeScreen(
                    goal = GoalSnapshot(
                        id = 1,
                        name = "每天走路",
                        startDate = startDate,
                        endDate = null,
                        completionDates = completions,
                    ),
                    today = today,
                    busy = false,
                    onComplete = {},
                    onSettings = {},
                    onRecord = {},
                )
            }
        }
    }
}
