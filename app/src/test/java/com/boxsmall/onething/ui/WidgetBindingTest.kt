package com.boxsmall.onething.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetBindingTest {
    @Test fun acceptedRequestWithoutNewIdDoesNotReportSuccess() {
        assertEquals(WidgetBinding.UNCHANGED, widgetBinding(intArrayOf(), intArrayOf()))
        assertEquals(WidgetBinding.UNCHANGED, widgetBinding(intArrayOf(2, 3), intArrayOf(3, 2)))
        assertEquals(WidgetBinding.UNCHANGED, widgetBinding(intArrayOf(2, 3), intArrayOf(2)))
    }

    @Test fun newIdCountsEvenWhenAnOlderWidgetWasRemoved() {
        assertEquals(WidgetBinding.ADDED, widgetBinding(intArrayOf(), intArrayOf(7)))
        assertEquals(WidgetBinding.ADDED, widgetBinding(intArrayOf(2), intArrayOf(2, 7)))
        assertEquals(WidgetBinding.ADDED, widgetBinding(intArrayOf(2), intArrayOf(7)))
    }

    @Test fun failedSystemQueryIsNotAnEmptyList() {
        assertEquals(WidgetBinding.UNKNOWN, widgetBinding(null, intArrayOf(2)))
        assertEquals(WidgetBinding.UNKNOWN, widgetBinding(intArrayOf(2), null))
    }
}
