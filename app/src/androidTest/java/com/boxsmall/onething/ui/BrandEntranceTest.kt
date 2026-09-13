package com.boxsmall.onething.ui

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.boxsmall.onething.ui.theme.OneThingTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BrandEntranceTest {
    @get:Rule val rule = createAndroidComposeRule<TestHostActivity>()

    @Test fun remainsVisibleBeforeTwelveHundredMillisThenFinishes() {
        rule.mainClock.autoAdvance = false
        var dismissed = 0
        rule.setContent {
            var visible by remember { mutableStateOf(true) }
            OneThingTheme {
                if (visible) BrandEntrance { dismissed++; visible = false }
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("brand-entrance").assertIsDisplayed()
        rule.runOnIdle { assertEquals(0, dismissed) }
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag("brand-entrance").assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, dismissed) }
    }

    @Test fun tapSkipsTheEntrance() {
        rule.mainClock.autoAdvance = false
        var dismissed = 0
        rule.setContent {
            var visible by remember { mutableStateOf(true) }
            OneThingTheme {
                if (visible) BrandEntrance { dismissed++; visible = false }
            }
        }
        rule.onNodeWithTag("brand-entrance").performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("brand-entrance").assertDoesNotExist()
        rule.runOnIdle { assertEquals(1, dismissed) }
    }
}
