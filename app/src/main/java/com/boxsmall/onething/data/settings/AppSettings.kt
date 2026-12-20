package com.boxsmall.onething.data.settings

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val analyticsConsent: Boolean? = null,
    val snoozeDate: Long? = null,
    val snoozeCountToday: Int = 0,
    val lastBackfillEpochDay: Long? = null,
    val hideWidgetName: Boolean = false,
)
