package com.boxsmall.onething.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.AppContainer
import com.boxsmall.onething.core.DateProvider
import com.boxsmall.onething.ui.theme.OneThingTheme
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DayRolloverFlowTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()

    @Test fun completionRefreshesAcrossMidnightAndMultiDayGap() {
        var date = LocalDate.of(2026, 9, 13)
        val container = AppContainer(InstrumentationRegistry.getInstrumentation().targetContext, DateProvider { date })
        val vm = MainViewModel(container)
        runBlocking {
            container.settingsStore.setAnalyticsConsent(false)
            container.settingsStore.completeOnboarding()
            container.settingsStore.updateReminder(false, 20, 0)
            container.goalRepository.endActiveGoal()
            container.goalRepository.createGoal("跨天验收", "read")
        }
        rule.setContent { OneThingTheme { OneThingApp(vm) } }
        fun waitText(text: String) = rule.waitUntil(5000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        try {
            waitText("跨天验收")
            rule.runOnUiThread { vm.completeToday() }
            waitText("今天已完成")
            rule.runOnUiThread { vm.dismissCelebration(); date = date.plusDays(1); vm.refreshSystemState() }
            rule.waitUntil(5000) { rule.onAllNodesWithText("今天已完成").fetchSemanticsNodes().isEmpty() }
            rule.onNodeWithText("我完成了").performScrollTo().assertIsDisplayed()
            rule.onNodeWithContentDescription("设置").assertHasClickAction()
            rule.runOnUiThread { vm.completeToday() }
            waitText("今天已完成")
            rule.runOnUiThread { vm.dismissCelebration(); date = date.plusDays(3); vm.refreshSystemState() }
            waitText("今天继续")
            rule.onNodeWithContentDescription("设置").assertHasClickAction()
            rule.runOnUiThread { vm.completeToday() }
            waitText("今天已完成")
            rule.runOnUiThread { vm.dismissCelebration() }
            runBlocking {
                val goal = container.goalRepository.observeActiveGoal().first()!!
                assertEquals(setOf(LocalDate.of(2026,9,13),LocalDate.of(2026,9,14),LocalDate.of(2026,9,17)),goal.completionDates)
                assertEquals("read",goal.iconKey)
            }
        } finally { runBlocking { container.goalRepository.endActiveGoal() } }
    }
}
