package com.boxsmall.onething.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.ui.theme.OneThingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GoalIconPickerTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()

    @Test fun allEightIconsCanBeSelectedAndCancelKeepsSelection() {
        var selected = "other"
        rule.setContent {
            var key by remember { mutableStateOf("other") }
            OneThingTheme { GoalIconField(key, true) { key = it; selected = it } }
        }
        for (icon in GoalIcon.entries) {
            rule.onNodeWithTag("goal-icon-picker").performClick()
            rule.onNodeWithTag("choose-icon-${icon.key}").performScrollTo().performClick()
            rule.runOnIdle { assertEquals(icon.key, selected) }
            rule.onNodeWithContentDescription("${icon.label}图标").assertIsDisplayed()
        }
        rule.onNodeWithTag("goal-icon-picker").performClick()
        rule.onNodeWithText("取消").performClick()
        rule.runOnIdle { assertEquals("other", selected) }
    }

    @Test fun selectedIconIsIncludedWhenCreatingGoal() {
        var submitted = ""
        rule.setContent {
            OneThingTheme {
                CreateGoalScreen(false, false, false, 20, 0,
                    onCreate = { _, _, _, _, icon -> submitted = icon }, onHistory = {})
            }
        }
        rule.onNodeWithTag("goal-icon-picker").performScrollTo().performClick()
        rule.onNodeWithTag("choose-icon-read").performClick()
        rule.onNodeWithTag("create-name").performScrollTo().performTextInput("每天阅读")
        rule.onNodeWithTag("create-submit").performScrollTo().performClick()
        rule.runOnIdle { assertEquals("read", submitted) }
    }
}
