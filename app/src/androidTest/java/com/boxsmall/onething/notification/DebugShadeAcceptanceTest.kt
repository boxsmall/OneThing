package com.boxsmall.onething.notification

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.data.local.OneThingDatabase
import java.io.FileInputStream
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit opt-in. Expand only the verified test row. Never interact with other notifications. */
@RunWith(AndroidJUnit4::class)
class DebugShadeAcceptanceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val ui get() = inst.uiAutomation
    private val manager get() = ctx.getSystemService(NotificationManager::class.java)
    private val app get() = ctx.applicationContext as OneThingApplication
    private val container get() = app.container
    private val name = "验" + UUID.randomUUID().toString().take(6)
    private val title = "今天的「$name」"
    private val receipt = "已完成 · 连续第 1 天"
    private var stage = "preflight"
    private var index = 0
    private var passed = 0
    private var within = 0
    private val inspect = InstrumentationRegistry.getArguments().getString("stage") == "inspect"
    private val diagnostics = JSONObject()
    private val rowIds = setOf("status_bar_latest_event_content", "notification_main_column",
        "notification_content", "expandableNotificationRow", "notification_row", "notification_content_view")
    private val knownIds = rowIds + setOf("title", "text", "expand_button", "expand_button_container",
        "actions", "notification_header", "notification_stack_scroller", "stack_scroller", "notification_panel")
    private val knownClasses = setOf("TextView", "FrameLayout", "ViewGroup", "RelativeLayout",
        "LinearLayout", "ExpandableNotificationRow", "NotificationContentView", "Button")

    @Test fun measureVisibleNotificationActions() {
        val arg = InstrumentationRegistry.getArguments().getString("onethingShadeAudit")
        assumeTrue(arg != null)
        try {
            check(arg == "own-debug-notice-only" && ctx.packageName == "com.boxsmall.onething.debug" &&
                inst.context.packageName == "com.boxsmall.onething.debug.test" &&
                ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
            runBlocking { runChecks() }
            emit("summary", true)
        } catch (_: Throwable) {
            emit("summary", false)
            throw AssertionError("Shade audit failed: $stage round $index")
        }
    }

    private suspend fun runChecks() {
        val original = container.settingsStore.settings.first()
        check(container.goalRepository.observeActiveGoal().first() == null)
        check(manager.areNotificationsEnabled() && current() == null && ready())
        val today = container.dateProvider.today()
        val generation = container.actionGeneration
        val previousFlags = ui.serviceInfo.flags
        val db = OneThingDatabase.create(ctx)
        var created: Long? = null
        try {
            ui.serviceInfo = ui.serviceInfo.apply {
                flags = previousFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            }
            val id = container.goalRepository.createGoal(name, "study")
            created = id
            val cutoff = SystemClock.elapsedRealtime() + 85_000
            for (round in 1..10) {
                index = round
                stage = "prepare"
                check(ready() && SystemClock.elapsedRealtime() < cutoff && container.dateProvider.today() == today)
                check(container.actionGeneration == generation && db.goalDao().getActive()?.id == id)
                check(current() == null && db.completionDao().getForGoal(id).isEmpty())
                if (!original.reminderEnabled) {
                    container.settingsStore.updateReminder(true, original.reminderHour, original.reminderMinute)
                }
                container.reminderScheduler.resetAfterRestore()
                check(ReminderReceiver.executeReminder(ctx, app).notificationPosted)
                stage = "open_shade"
                // Re-open after System UI has attached the freshly posted row.
                SystemClock.sleep(700)
                shade("expand-notifications")
                SystemClock.sleep(450)
                stage = "find_own_action"
                val button = ownAction(id)
                check(ready() && ownsReminder(id) && button.refresh() && button.isVisibleToUser)
                stage = "click"
                val start = SystemClock.elapsedRealtimeNanos()
                check(button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                stage = "visible_receipt"
                var visibleUs: Long? = null
                while (SystemClock.elapsedRealtimeNanos() - start < 4_000_000_000L) {
                    val notification = current()
                    if (notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() == receipt &&
                        notification.actions.isNullOrEmpty() && findVisible(receipt) != null
                    ) {
                        visibleUs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000
                        break
                    }
                    SystemClock.sleep(25)
                }
                val us = checkNotNull(visibleUs)
                stage = "verify"
                val record = db.completionDao().getForGoal(id).single()
                check(record.source == "NOTIFICATION" && record.dateEpochDay == today.toEpochDay())
                check(ready() && container.undoToday(id, today))
                passed++
                if (us <= 3_000_000) within++
                emit("sample", true, us)
                manager.cancel(ReminderReceiver.NOTIFICATION_ID)
                shade("collapse")
                SystemClock.sleep(550)
            }
        } finally {
            runCatching { shade("collapse") }
            runCatching { ui.serviceInfo = ui.serviceInfo.apply { flags = previousFlags } }
            try {
                val id = created
                if (id != null && generation == container.actionGeneration) {
                    db.withTransaction {
                        val own = db.goalDao().getById(id)
                        check(own?.name == name && own.isActive && own.iconKey == "study")
                        check(db.completionDao().getForGoal(id).all {
                            it.source == "NOTIFICATION" && it.dateEpochDay == today.toEpochDay()
                        })
                        db.openHelper.writableDatabase.execSQL(
                            "DELETE FROM goals WHERE id = ? AND name = ?", arrayOf<Any>(id, name),
                        )
                    }
                    container.reminderScheduler.resetAfterRestore()
                    if (!original.reminderEnabled) {
                        container.settingsStore.updateReminder(false, original.reminderHour, original.reminderMinute)
                    }
                    container.refreshReminder()
                }
            } finally {
                db.close()
            }
        }
    }

    private fun current() = manager.activeNotifications.singleOrNull {
        it.packageName == ctx.packageName && it.id == ReminderReceiver.NOTIFICATION_ID
    }?.notification

    private fun ownsReminder(id: Long): Boolean {
        val n = current() ?: return false
        return n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title &&
            n.extras.reminderTarget()?.goalId == id &&
            n.actions.singleOrNull { it.title.toString() == "我完成了" }?.actionIntent?.creatorPackage == ctx.packageName
    }

    private fun ready() = ctx.getSystemService(PowerManager::class.java).isInteractive &&
        !ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun shade(command: String) {
        ui.executeShellCommand("cmd statusbar $command").use {
            FileInputStream(it.fileDescriptor).use { input -> input.readBytes() }
        }
    }

    private fun roots(): List<AccessibilityNodeInfo> {
        val windows = ui.windows
        val active = ui.rootInActiveWindow
        val system = windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM }
        val targets = mutableListOf<AccessibilityNodeInfo>()
        if (active != null && (system.any { it.id == active.windowId } ||
                active.packageName?.toString() in setOf("com.android.systemui", "miui.systemui.plugin"))
        ) targets.add(active)
        system.mapNotNullTo(targets) { it.root }
        windows.filter { it.type != AccessibilityWindowInfo.TYPE_SYSTEM }.mapNotNull { it.root }
            .filterTo(targets) { it.packageName?.toString() in setOf("com.android.systemui", "miui.systemui.plugin") }
        diagnostics.put("windows", windows.size).put("active", active != null)
            .put("system_windows", system.size).put("roots", targets.distinct().size)
        return targets.distinct()
    }

    private fun matchingNodes(root: AccessibilityNodeInfo, token: String): List<AccessibilityNodeInfo> {
        val hits = mutableListOf<AccessibilityNodeInfo>()
        val pending = ArrayDeque<AccessibilityNodeInfo>()
        pending.add(root)
        var visited = 0
        val ids = mutableSetOf<String>()
        while (pending.isNotEmpty() && visited++ < 400) {
            val node = pending.removeFirst()
            val key = node.viewIdResourceName?.substringAfterLast('/')
            if (key in knownIds && key != null) ids += key
            if (node.isVisibleToUser && (node.text?.contains(token) == true ||
                    node.contentDescription?.contains(token) == true)) hits += node
            for (i in 0 until node.childCount) node.getChild(i)?.let { pending.addLast(it) }
        }
        diagnostics.put("checked", visited).put("known_ids", ids.joinToString(","))
        return hits
    }

    private fun findVisible(expected: String): AccessibilityNodeInfo? {
        val own = expected == title
        // The shortened unique marker survives OEM title decoration and ellipsizing.
        val token = if (own) name.take(6) else "已完成"
        for (root in roots()) {
            root.refresh()
            val byMarker = root.findAccessibilityNodeInfosByText(token).ifEmpty { matchingNodes(root, token) }
            if (own) {
                diagnostics.put("own_app_label", root.findAccessibilityNodeInfosByText("一件 Debug").isNotEmpty())
                    .put("has_receipt_text", root.findAccessibilityNodeInfosByText("我完成了").isNotEmpty())
                    .put("is_collapsed", root.findAccessibilityNodeInfosByText("不重要通知").isNotEmpty())
                    .put("redacted_title", root.findAccessibilityNodeInfosByText("今天的一件事").isNotEmpty())
            }
            val byId = root.findAccessibilityNodeInfosByViewId("android:id/title")
            if (own) diagnostics.put("has_title_ids", byId.isNotEmpty())
            for (candidate in (byMarker + byId).distinct()) {
                val matches = sequenceOf(candidate.text, candidate.contentDescription).filterNotNull()
                    .any { part ->
                        if (own) part.contains(name) || part.contains("今天的「$token")
                        else part.toString().replace(" ", "").contains(receipt.replace(" ", ""))
                    }
                if (!matches) continue
                if (own) diagnostics.put("marker_seen", true)
                if (candidate.isVisibleToUser) return candidate
            }
        }
        return null
    }

    private fun ownAction(id: Long): AccessibilityNodeInfo {
        val start = SystemClock.elapsedRealtime()
        var waiting = false
        var expanded = false
        diagnostics.put("marker_seen", false).put("row_verified", false)
            .put("expand_found", false).put("button_found", false)
        while (SystemClock.elapsedRealtime() - start < (if (waiting) 25_000L else 5_000L)) {
            val own = ownsReminder(id)
            diagnostics.put("manager_match", own).put("interactive_unlocked", ready())
            if (own && ready()) {
                val anchor = findVisible(title)
                if (anchor != null) {
                    stage = "identified_own_title"
                    var row: AccessibilityNodeInfo? = anchor
                    val path = mutableListOf<String>()
                    while (row != null && path.size < 14) {
                        val key = row.viewIdResourceName?.substringAfterLast('/')
                        val kind = row.className?.toString()?.substringAfterLast('.')
                        path.add((key?.takeIf { it in knownIds } ?: "_") + "/" +
                            (kind?.takeIf { it in knownClasses } ?: "_"))
                        diagnostics.put("own_path", path.joinToString(">"))
                        if (key in setOf("notification_stack_scroller", "stack_scroller", "notification_panel")) break
                        val topRow = row.parent?.viewIdResourceName?.substringAfterLast('/') in
                            setOf("notification_stack_scroller", "stack_scroller")
                        if (topRow || key in rowIds || kind in setOf("ExpandableNotificationRow", "NotificationContentView")) {
                            val visibleTitles = row.findAccessibilityNodeInfosByViewId("android:id/title")
                                .filter { it.isVisibleToUser }
                            if (visibleTitles.size > 1 || visibleTitles.singleOrNull()?.let {
                                    it != anchor && it.text?.contains(name.take(6)) != true
                                } == true) break
                            diagnostics.put("row_verified", true)
                            val action = matchingNodes(row, "我完成了").singleOrNull {
                                it.isVisibleToUser && it.isClickable &&
                                    (it.text?.toString() == "我完成了" || it.contentDescription?.toString() == "我完成了")
                            }
                            if (action != null) {
                                diagnostics.put("button_found", true)
                                return action
                            }
                            if (topRow && !expanded && anchor.text?.contains(name) == true &&
                                matchingNodes(row, name).singleOrNull() != null) {
                                val queue = ArrayDeque<AccessibilityNodeInfo>()
                                queue.add(row)
                                val tree = mutableListOf<String>()
                                while (queue.isNotEmpty() && tree.size < 36) {
                                    val n = queue.removeFirst()
                                    val rid = n.viewIdResourceName?.substringAfterLast('/') ?: "_"
                                    val desc = n.contentDescription?.toString()
                                    tree += (rid + (if (n.isClickable) "*" else "") +
                                        (if (n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_EXPAND }) "+" else ""))
                                    for (i in 0 until n.childCount) n.getChild(i)?.let { queue.addLast(it) }
                                    if (n.isVisibleToUser && n.isClickable && (desc == "展开" ||
                                        rid in setOf("expand_button", "expand_button_container",
                                            "expand_indicator", "expand_target", "miui_expand_button", "expand_click_area")) &&
                                        ownsReminder(id) && ready() && n.refresh()) {
                                        expanded = n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                                        if (expanded) { stage = "expanded_button"; break }
                                    }
                                    if (n.isVisibleToUser && n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_EXPAND }
                                        && ownsReminder(id) && ready() && n.refresh()) {
                                        expanded = n.performAction(AccessibilityNodeInfo.ACTION_EXPAND)
                                        if (expanded) { stage = "expanded_row"; break }
                                    }
                                }
                                diagnostics.put("test_row",tree.joinToString(","))
                                if (expanded) { SystemClock.sleep(450); break }
                            }
                            if (!expanded) {
                                val currentRow = row
                                val expand = listOf("android:id/expand_button", "android:id/expand_button_container",
                                    "com.android.systemui:id/expand_button").firstNotNullOfOrNull { viewId ->
                                    currentRow.findAccessibilityNodeInfosByViewId(viewId)
                                        .singleOrNull { it.isVisibleToUser && it.isClickable }
                                }
                                if (expand != null && ownsReminder(id) && ready()) {
                                    diagnostics.put("expand_found", true)
                                    expanded = expand.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                                    if (expanded) { stage = "expanded_own_row"; break }
                                }
                                // Xiaomi's collapsed card may omit the accessible expand button.
                                // Expand only the isolated test notification, never the shade itself.
                                if (topRow && ready() && ownsReminder(id) && anchor.refresh() &&
                                    anchor.isVisibleToUser && anchor.text?.contains(name) == true &&
                                    matchingNodes(row, name).singleOrNull() != null
                                ) {
                                    val rect = android.graphics.Rect()
                                    anchor.getBoundsInScreen(rect)
                                    val x = rect.centerX()
                                    val y = rect.centerY()
                                    val end = y + (155 * ctx.resources.displayMetrics.density).toInt()
                                    check(x > 0 && y > 0 && end < ctx.resources.displayMetrics.heightPixels)
                                    stage = "expand_own_card"
                                    diagnostics.put("tried_swipe",true)
                                    ui.executeShellCommand("input swipe $x $y $x $end 350").use {
                                        FileInputStream(it.fileDescriptor).use { input -> input.readBytes() }
                                    }
                                    expanded = true
                                    SystemClock.sleep(400)
                                    break
                                }
                            }
                        }
                        row = row.parent
                    }
                }
            }
            if (inspect && !waiting && SystemClock.elapsedRealtime() - start >= 3_000 && own && ready()) {
                waiting = true
                emit("inspect_wait", false)
                val until = SystemClock.elapsedRealtime() + 20_000
                while (SystemClock.elapsedRealtime() < until && ready() && ownsReminder(id)) SystemClock.sleep(200)
            }
            SystemClock.sleep(100)
        }
        error("own_action_unavailable")
    }

    private fun emit(event: String, ok: Boolean, us: Long? = null) {
        val json = JSONObject().put("event", event).put("ok", ok).put("stage", stage)
            .put("round", index).put("passed", passed).put("within_3s", within).put("elapsed_us", us)
        if (!ok) json.put("diagnostics", diagnostics)
        inst.sendStatus(2, Bundle().apply { putString("stream", "\nONETHING_SHADE $json\n") })
    }
}
