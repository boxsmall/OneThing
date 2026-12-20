package com.boxsmall.onething.core

import org.junit.Assert.*
import org.junit.Test

class ConsentAnalyticsTest {
    private class Stub : AnalyticsBackend {
        val calls = mutableListOf<String>()
        override fun start() { calls += "start" }
        override fun stop() { calls += "stop" }
        override fun send(event: String, fields: Map<String, String>) { calls += event }
    }

    @Test fun deniedAndUndecidedNeverStartOrQueue() {
        val stub = Stub()
        val tracker = ConsentAnalytics(stub)
        tracker.track("widget_added")
        tracker.update(false)
        tracker.track("widget_removed")
        assertTrue(stub.calls.isEmpty())
        tracker.update(true)
        tracker.update(true)
        tracker.track("snooze")
        assertEquals(listOf("start", "snooze"), stub.calls)
    }

    @Test fun withdrawalStopsImmediatelyWithoutReplayingEvents() {
        val stub = Stub()
        val tracker = ConsentAnalytics(stub)
        tracker.update(true)
        tracker.track("share_card")
        tracker.update(false)
        tracker.track("backup_import")
        tracker.update(true)
        tracker.track("backup_export")
        assertEquals(listOf("start", "share_card", "stop"), stub.calls)
        val nextProcess = ConsentAnalytics(stub)
        nextProcess.update(true)
        nextProcess.track("undo", mapOf("source" to "notification"))
        assertEquals(listOf("start", "share_card", "stop", "start", "undo"), stub.calls)
    }

    @Test fun onlyWhitelistedNamesAndExactFieldsGetThrough() {
        val stub = Stub()
        val tracker = ConsentAnalytics(stub)
        tracker.update(true)
        tracker.track("personal goal")
        tracker.track("goal_create", mapOf("icon" to "personal goal"))
        tracker.track("goal_create", mapOf("icon" to "read", "name" to "anything"))
        tracker.track("goal_create", mapOf("icon" to "read"))
        tracker.track("complete", mapOf("source" to "widget"))
        tracker.track("complete", mapOf("source" to "widget", "streak" to "2026-12-19"))
        tracker.track("complete", mapOf("source" to "widget", "streak" to "7-29"))
        tracker.track("undo", mapOf("source" to "backfill"))
        tracker.track("backup_export", mapOf("file" to "backup.json"))
        assertEquals(listOf("start", "goal_create", "complete"), stub.calls)
    }

    @Test fun brokenBackendCannotBreakCompletion() {
        val tracker = ConsentAnalytics(object : AnalyticsBackend {
            override fun start() = Unit
            override fun stop() = error("offline")
            override fun send(event: String, fields: Map<String, String>) = error("offline")
        })
        tracker.update(true)
        tracker.track("widget_added")
        tracker.update(false)
    }

    @Test fun boundariesUseBucketsOnly() {
        assertEquals(listOf("1", "2-6", "2-6", "7-29", "7-29", "30+"),
            listOf(1, 2, 6, 7, 29, 30).map(EventPolicy::streak))
    }
}
