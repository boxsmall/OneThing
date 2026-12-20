package com.boxsmall.onething.core

import com.boxsmall.onething.domain.GoalIcon

interface AnalyticsTracker {
    fun track(event: String, fields: Map<String, String> = emptyMap())
}

internal interface AnalyticsBackend {
    fun start()
    fun send(event: String, fields: Map<String, String>)
    fun stop()
}

/** Validate both the keys and values. No arbitrary strings, user content, dates or identifiers. */
internal object EventPolicy {
    private val sources = setOf("app", "widget", "notification", "backfill")
    private val bands = setOf("1", "2-6", "7-29", "30+")
    private val counts = bands + "0"
    private val events = mapOf(
        "goal_create" to mapOf("icon" to GoalIcon.entries.map { it.key }.toSet()),
        "complete" to mapOf("source" to sources, "streak" to bands),
        "undo" to mapOf("source" to (sources - "backfill")),
        "snooze" to emptyMap(),
        "interrupted_view" to mapOf("gap" to setOf("1", "2-6", "7+")),
        "widget_added" to emptyMap(),
        "widget_removed" to emptyMap(),
        "reminder_toggle" to mapOf("enabled" to setOf("true", "false")),
        "backup_export" to emptyMap(),
        "backup_import" to emptyMap(),
        "share_card" to emptyMap(),
        "goal_end" to mapOf("days" to counts, "total" to counts),
    )

    fun accepts(name: String, fields: Map<String, String>): Boolean {
        val spec = events[name] ?: return false
        return spec.keys == fields.keys && spec.all { (key, options) -> fields[key] in options }
    }

    fun streak(value: Int) = when {
        value >= 30 -> "30+"
        value >= 7 -> "7-29"
        value >= 2 -> "2-6"
        else -> "1"
    }
}

/** Never queue events or replay pre-consent activity. An SDK failure cannot fail a local write. */
internal class ConsentAnalytics(private val backend: AnalyticsBackend?) : AnalyticsTracker {
    val available: Boolean get() = backend != null

    private var active = false
    private var stopped = false

    @Synchronized
    fun update(allowed: Boolean) {
        if (backend == null || allowed == active || stopped) return
        if (!allowed) {
            active = false
            // After disable(), only re-initialize in a fresh process with persisted consent.
            stopped = true
            safely { backend.stop() }
        } else {
            active = safely { backend.start() }
            if (!active) {
                stopped = true
                safely { backend.stop() }
            }
        }
    }

    @Synchronized
    override fun track(event: String, fields: Map<String, String>) {
        if (!active || backend == null) return
        val snapshot = fields.toMap()
        if (EventPolicy.accepts(event, snapshot)) safely { backend.send(event, snapshot) }
    }

    private inline fun safely(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (_: Exception) {
        false
    } catch (_: LinkageError) {
        false
    }
}
