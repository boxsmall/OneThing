package com.boxsmall.onething

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.boxsmall.onething.notification.ReminderReceiver
import com.boxsmall.onething.ui.BrandEntrance
import com.boxsmall.onething.ui.MainViewModel
import com.boxsmall.onething.ui.OneThingApp
import com.boxsmall.onething.ui.theme.OneThingTheme

class MainActivity : ComponentActivity() {
    private var reminderOpenGeneration by mutableIntStateOf(0)

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as OneThingApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && ReminderReceiver.isOpenReminderIntent(intent)) reminderOpenGeneration++
        enableEdgeToEdge()
        val showEntrance = (application as OneThingApplication).claimBrandEntrance() &&
            savedInstanceState == null && !ReminderReceiver.isOpenReminderIntent(intent)
        setContent {
            OneThingTheme {
                var entranceVisible by rememberSaveable { mutableStateOf(showEntrance) }
                // Keep permission and consent dialogs separate from the cold-start animation.
                if (entranceVisible && reminderOpenGeneration == 0) {
                    BrandEntrance { entranceVisible = false }
                } else {
                    OneThingApp(
                        viewModel = viewModel,
                        reminderOpenGeneration = reminderOpenGeneration,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ReminderReceiver.isOpenReminderIntent(intent)) reminderOpenGeneration++
    }
}
