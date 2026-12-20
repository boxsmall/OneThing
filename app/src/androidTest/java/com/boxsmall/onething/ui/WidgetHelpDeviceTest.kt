package com.boxsmall.onething.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.boxsmall.onething.ui.theme.OneThingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WidgetHelpDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()

    // Plain fields are deliberate. The UI must re-read launcher state rather than
    // getting a recomposition for free when a user binds a widget outside the app.
    private var ids = intArrayOf()
    private var pinRequests = 0
    private var infoOpens = 0
    private var homeOpens = 0
    private var dismissals = 0

    private fun showSetup(
        xiaomi: Boolean = true,
        supported: Boolean = true,
        bindOnHome: Boolean = false,
        acceptsRequest: Boolean = true,
    ) {
        rule.setContent {
            OneThingTheme {
                WidgetSetupDialog(
                    xiaomi = xiaomi,
                    fromSettings = true,
                    onOpenAppInfo = { infoOpens++; true },
                    onDismiss = { dismissals++ },
                    readIds = { ids.copyOf() },
                    canPin = { supported },
                    onPin = { pinRequests++; acceptsRequest },
                    openHome = {
                        homeOpens++
                        if (bindOnHome) ids = ids + 42
                        true
                    },
                )
            }
        }
    }

    private fun openHelp() {
        rule.onNodeWithText("没看到提示？", substring = true).performClick()
        rule.runOnIdle { assertEquals(1, pinRequests) }
    }

    private fun openAppInfo() {
        rule.onNodeWithText("打开应用信息", substring = true).performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(1, infoOpens)
            assertEquals(1, pinRequests)
        }
    }

    private fun checkSuccessAndReturn() {
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithText("已添加到桌面").fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithText("已添加到桌面").assertIsDisplayed()
        rule.onNodeWithText("返回设置").performClick()
        rule.runOnIdle { assertEquals(1, dismissals) }
    }

    @Test fun xiaomiOnlyRetriesWhenAskedAndNoNewIdExists() {
        showSetup()
        rule.onNodeWithText("添加到桌面").performClick()
        openHelp()
        openAppInfo()
        rule.onNodeWithText("重新添加").performClick()
        rule.runOnIdle {
            assertEquals(2, pinRequests)
            assertEquals(0, homeOpens)
        }
    }

    @Test fun lateBindingIsRecognizedBeforeRetryEvenWithAnExistingWidget() {
        ids = intArrayOf(7)
        showSetup()
        rule.onNodeWithText("再添加一个").performClick()
        openHelp()
        openAppInfo()
        rule.runOnIdle { ids = intArrayOf(7, 42) }
        rule.onNodeWithText("重新添加").performClick()
        checkSuccessAndReturn()
        rule.runOnIdle { assertEquals(1, pinRequests) }
    }

    @Test fun unsupportedLauncherOffersManualSetupAndChecksBindingAfterOpeningHome() {
        showSetup(xiaomi = false, supported = false, bindOnHome = true)
        rule.onNodeWithText("查看手动添加步骤").performClick()
        rule.onNodeWithText("前往桌面").performClick()
        checkSuccessAndReturn()
        rule.runOnIdle {
            assertEquals(1, homeOpens)
            assertEquals(0, pinRequests)
            assertEquals(0, infoOpens)
        }
    }

    @Test fun manualChoiceAndBackNeverSendAPinRequest() {
        showSetup()
        rule.onNodeWithText("手动添加小组件").performClick()
        rule.onNodeWithText("安卓小部件", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("前往桌面").assertIsDisplayed()
        rule.onNodeWithContentDescription("返回").performClick()
        rule.onNodeWithText("添加到桌面").assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(0, pinRequests)
            assertEquals(0, infoOpens)
            assertEquals(0, homeOpens)
            assertEquals(0, dismissals)
        }
    }

    @Test fun declinedRequestExplainsManualPlacementWithoutClaimingSuccess() {
        showSetup(acceptsRequest = false)
        rule.onNodeWithText("添加到桌面").performClick()
        rule.onNodeWithText("桌面没有打开添加窗口", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("前往桌面").performScrollTo().performClick()
        rule.onNodeWithText("已添加到桌面").assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(1, pinRequests)
            assertEquals(1, homeOpens)
            assertEquals(0, infoOpens)
        }
    }

    @Test fun xiaomiHelpAlsoAllowsManualSetupWithoutASecondRequest() {
        showSetup(bindOnHome = true)
        rule.onNodeWithText("添加到桌面").performClick()
        openHelp()
        rule.onNodeWithText("手动添加小组件").performScrollTo().performClick()
        rule.onNodeWithText("安卓小部件", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("前往桌面").performClick()
        checkSuccessAndReturn()
        rule.runOnIdle {
            assertEquals(1, homeOpens)
            assertEquals(1, pinRequests)
            assertEquals(0, infoOpens)
        }
    }
}
