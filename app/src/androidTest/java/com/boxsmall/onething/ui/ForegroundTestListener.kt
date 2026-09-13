package com.boxsmall.onething.ui

import androidx.test.platform.app.InstrumentationRegistry
import java.io.FileInputStream
import org.junit.runner.Description
import org.junit.runner.notification.RunListener

/** Optional physical-device fixture: foreground our own test host before UI rules
 * launch it. Some OEMs block a background instrumented app from starting activities.
 * This does not change any device permission or production application behavior. */
class ForegroundTestListener : RunListener() {
    override fun testStarted(description: Description) {
        if (!description.className.startsWith("com.boxsmall.onething.ui.")) return
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val packageName = instrumentation.targetContext.packageName
        require(packageName.endsWith(".audit") || packageName.endsWith(".debug"))
        val command = "am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
            "-n $packageName/com.boxsmall.onething.ui.TestHostActivity"
        instrumentation.uiAutomation.executeShellCommand(command).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { it.readBytes() }
        }
    }
}
