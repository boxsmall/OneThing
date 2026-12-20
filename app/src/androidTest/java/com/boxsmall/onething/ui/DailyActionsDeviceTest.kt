package com.boxsmall.onething.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.ui.theme.OneThingTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DailyActionsDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()
    private val today = LocalDate.of(2026, 12, 19)
    private val goal = GoalSnapshot(
        id = 17, name = "看书", startDate = today.minusDays(2), endDate = null,
        completionDates = setOf(today.minusDays(2)), iconKey = "read",
    )

    @Test fun backfillAfterCompletingTodayRequiresConfirmationAndClosesAtNoon() {
        val beforeNoon = mutableStateOf(true)
        var writes = 0
        var undos = 0
        rule.setContent {
            OneThingTheme {
                HomeScreen(
                    goal = goal.copy(completionDates = goal.completionDates + today),
                    today = today, busy = false, onComplete = {}, onSettings = {}, onRecord = {},
                    onBackfill = { writes++ }, onUndo = { undos++ }, beforeNoon = beforeNoon.value,
                )
            }
        }
        rule.onNodeWithTag("home-backfill").performScrollTo().performClick()
        rule.onNodeWithText("取消").performClick()
        rule.runOnIdle { assertEquals(0, writes) }
        rule.onNodeWithTag("home-backfill").performClick()
        rule.onNodeWithText("确认补记").performClick()
        rule.runOnIdle { assertEquals(1, writes) }
        rule.onNodeWithTag("home-backfill").performClick()
        rule.runOnIdle { beforeNoon.value = false }
        rule.onNodeWithText("确认补记").assertDoesNotExist()
        rule.onNodeWithTag("home-backfill").assertDoesNotExist()
        rule.onNodeWithTag("home-undo").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, undos) }
    }

    @Test fun interruptedPageAllowsBackfillAndCalendarDistinguishesIt() {
        val completed = mutableStateOf(false)
        rule.setContent {
            OneThingTheme {
                if (!completed.value) {
                    HomeScreen(goal, today, false, {}, {}, {},
                        beforeNoon = true, onBackfill = { completed.value = true })
                } else {
                    val yesterday = today.minusDays(1)
                    RecordScreen(
                        goal.copy(completionDates = goal.completionDates + yesterday,
                            backfillDates = setOf(yesterday)),
                        today,
                    ) {}
                }
            }
        }
        rule.onNodeWithTag("home-backfill").performScrollTo().performClick()
        rule.onNodeWithText("确认补记").performClick()
        rule.onNodeWithContentDescription("12月18日，已补记").assertIsDisplayed()
        rule.onNodeWithContentDescription("12月19日，今天，未完成").assertIsDisplayed()
        rule.onNodeWithContentDescription("累计完成，2 天").assertIsDisplayed()
    }

    @Test fun skipWidgetGuideDoesNotRequestPinning() {
        var pinned = false
        var skipped = false
        rule.setContent {
            OneThingTheme {
                WidgetOfferDialog(onAdd = { pinned = true }, onSkip = { skipped = true })
            }
        }
        rule.onNodeWithText("暂时跳过").performClick()
        rule.runOnIdle {
            assertFalse(pinned)
            assertTrue(skipped)
        }
    }

    @Test fun viewingPolicyNeverGrantsConsentAndDeclineIsAvailable() {
        var choice: Boolean? = null
        rule.setContent {
            OneThingTheme {
                AnalyticsChoiceDialog(busy = false, onChoice = { choice = it })
            }
        }
        rule.onNodeWithText("阅读隐私政策").performScrollTo().performClick()
        rule.onNodeWithText("隐私政策").assertIsDisplayed()
        rule.onNodeWithText("返回").performClick()
        rule.runOnIdle { assertEquals(null, choice) }
        rule.onNodeWithText("不同意统计，继续使用").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(false, choice) }
    }

    @Test fun noGoalStillAllowsRestorePrivacyAndWidgetControls() {
        var hideName = false
        var backup = false
        var privacy = false
        var pin = false
        rule.setContent {
            OneThingTheme {
                SettingsScreen(
                    currentGoalName = "", reminderEnabled = false, reminderHour = 20, reminderMinute = 0,
                    busy = false, onRenameGoal = {}, onReminderChange = { _, _, _ -> }, onHistory = {},
                    onAbout = {}, onEndGoal = {}, onBack = {}, onHideWidgetName = { hideName = it },
                    onAddWidget = { pin = true }, onBackup = { backup = true }, onPrivacy = { privacy = true },
                )
            }
        }
        fun scroll(label: String) = rule.onNodeWithTag("settings-list").performScrollToNode(hasText(label))
        scroll("添加桌面小组件")
        rule.onNodeWithText("添加桌面小组件").performClick()
        scroll("隐藏桌面目标名称")
        rule.onNodeWithContentDescription("隐藏桌面目标名称").performClick()
        scroll("备份与恢复")
        rule.onNodeWithText("备份与恢复").performClick()
        scroll("隐私")
        rule.onNodeWithText("隐私").performClick()
        rule.runOnIdle { assertTrue(pin && hideName && backup && privacy) }
    }

    @Test fun settingsAllowsWithdrawal() {
        var value = true
        rule.setContent {
            OneThingTheme {
                PrivacyScreen(consent = true, busy = false, onConsent = { value = it }, onBack = {})
            }
        }
        rule.onNodeWithContentDescription("可选使用统计").performScrollTo().performClick()
        rule.runOnIdle { assertFalse(value) }
    }

    @Test fun analyticsBuildRequiresExplicitExitConfirmationAndAllowsCancel() {
        var choice: Boolean? = null
        rule.setContent {
            OneThingTheme {
                PrivacyScreen(consent = true, busy = false, onConsent = { choice = it },
                    onBack = {}, requiresExit = true)
            }
        }
        rule.onNodeWithContentDescription("可选使用统计").performScrollTo().performClick()
        rule.onNodeWithText("取消").performClick()
        rule.runOnIdle { assertEquals(null, choice) }
        rule.onNodeWithContentDescription("可选使用统计").performScrollTo().performClick()
        rule.onNodeWithText("关闭并退出").performClick()
        rule.runOnIdle { assertEquals(false, choice) }
    }

    @Test fun previewCardIsPortraitAndIncludesEachCompletion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val image = renderSummaryCard(context, goal.copy(endDate = today))
        try {
            assertEquals(1080, image.width)
            assertEquals(1536, image.height)
            // For three days the central row contains one completed and two empty cells.
            assertTrue(image.getPixel(466, 1206) != image.getPixel(540, 1206))
            assertEquals(image.getPixel(540, 1206), image.getPixel(614, 1206))
        } finally {
            image.recycle()
        }
    }
}
