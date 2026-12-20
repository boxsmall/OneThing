package com.boxsmall.onething.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.AppContainer
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.OneThingTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DesignFlowTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()

    @Test fun nameCounterAndSubmitUseSameLimit() {
        rule.setContent {
            OneThingTheme {
                CreateGoalScreen(false, false, false, 20, 0, { _, _, _, _, _ -> }, {})
            }
        }
        val name = rule.onNodeWithTag("create-name")
        name.performTextReplacement("  " + "步".repeat(20))
        rule.onNodeWithText("20 / 20").assertExists()
        rule.onNodeWithTag("create-submit").assertIsEnabled()
        name.performTextReplacement("步".repeat(21))
        rule.onNodeWithText("21 / 20").assertExists()
        rule.onNodeWithTag("create-submit").assertIsNotEnabled()
        name.performTextReplacement("   ")
        rule.onNodeWithText("目标名称不能只包含空格。").assertExists()
        rule.onNodeWithTag("create-submit").assertIsNotEnabled()
    }

    @Test fun settingsReturnToTheSameDraft() {
        val container = AppContainer(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking {
            container.settingsStore.setAnalyticsConsent(false)
            container.settingsStore.completeOnboarding()
            container.settingsStore.updateReminder(true, 20, 0)
            container.goalRepository.endActiveGoal()
        }
        val vm = MainViewModel(container)
        rule.setContent { OneThingTheme { OneThingApp(vm) } }
        rule.waitUntil(8000) { rule.onAllNodesWithTag("create-name").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("create-name").performTextInput("傍晚散步")
        rule.onNodeWithTag("goal-icon-picker").performScrollTo().performClick()
        rule.onNodeWithTag("choose-icon-walk").performScrollTo().performClick()
        rule.onNodeWithTag("create-reminder-toggle").performScrollTo().performClick()
        rule.onNodeWithText("设置与备份 ›").performScrollTo().performClick()
        rule.onNodeWithContentDescription("提醒通知").assertIsOff()
        rule.onNodeWithContentDescription("返回").performClick()
        rule.onNodeWithText("傍晚散步").assertExists()
        rule.onNodeWithTag("goal-icon-walk", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("create-reminder-toggle").assertIsOff()
        rule.onNodeWithText("设置与备份 ›").performScrollTo().performClick()
        rule.onNodeWithContentDescription("提醒通知").performClick()
        rule.onNodeWithContentDescription("返回").performClick()
        rule.onNodeWithTag("create-reminder-toggle").assertIsOn()
        rule.onNodeWithText("傍晚散步").assertExists()
    }

    @Test fun timePickerCommitsOnlyOnConfirmation() {
        var submitted: Pair<Int, Int>? = null
        rule.setContent { OneThingTheme { ReminderTimeDialog(23, 59, false, { h, m -> submitted = h to m }, {}) } }
        rule.onNodeWithTag("time-60").performTouchInput { click(percentOffset(.5f, .83f)) }
        rule.waitForIdle()
        rule.onNodeWithText("每天 23:00 左右").assertExists()
        rule.runOnIdle { assertNull(submitted) }
        rule.onNodeWithText("确定").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(23 to 0, submitted) }
    }

    @Test fun undoAvoidsPreviousActionAndDateRollbackDisablesCompletion() {
        val today = LocalDate.of(2026, 12, 19)
        val goal = GoalSnapshot(42, "散步", today, null, emptySet(), "walk")
        val data = mutableStateOf(goal)
        rule.setContent { OneThingTheme { HomeScreen(data.value, today, false, {}, {}, {}) } }
        val checkIn = rule.onNodeWithText("我完成了").getUnclippedBoundsInRoot()
        rule.runOnUiThread { data.value = goal.copy(completionDates = setOf(today)) }
        val undo = rule.onNodeWithTag("home-undo").getUnclippedBoundsInRoot()
        assertTrue(undo.bottom < checkIn.top)
        rule.runOnUiThread { data.value = goal.copy(startDate = today.plusDays(1)) }
        rule.onNodeWithText("请检查系统日期").assertExists()
        rule.onNodeWithText("我完成了").assertIsNotEnabled()
    }
}
