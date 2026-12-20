package com.boxsmall.onething.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.boxsmall.onething.data.local.CompletionEntity
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.settings.AppSettings
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream

/** Backup format versions evolve independently from Room migrations. */
internal object BackupJson {
    private const val VERSION = 1L
    private const val LIMIT = 16 * 1024 * 1024
    private const val INVALID = "备份格式错误或文件已损坏"
    private const val TOO_LARGE = "备份超过 16 MB，无法处理"
    private class FormatError(message: String) : IllegalArgumentException(message)
    private val goalKeys = setOf("id", "name", "iconKey", "startEpochDay", "endEpochDay", "activeSlot")
    private val recordKeys = setOf("id", "goalId", "dateEpochDay", "completedAtMillis", "source")
    private val settingsKeys = setOf(
        "onboardingCompleted", "reminderEnabled", "reminderHour", "reminderMinute", "hideWidgetName",
    )

    fun write(output: OutputStream, data: BackupData) {
        data.validate()
        val bounded = object : OutputStream() {
            var remaining = LIMIT
            override fun write(b: Int) {
                require(remaining-- > 0) { TOO_LARGE }
                output.write(b)
            }
            override fun write(b: ByteArray, off: Int, len: Int) {
                require(len <= remaining) { TOO_LARGE }
                remaining -= len
                output.write(b, off, len)
            }
        }
        val json = JsonWriter(bounded.writer(Charsets.UTF_8))
        json.beginObject().name("schemaVersion").value(VERSION)
        json.name("goals").beginArray()
        for (goal in data.goals) {
            json.beginObject()
            json.name("id").value(goal.id)
            json.name("name").value(goal.name)
            json.name("iconKey").value(goal.iconKey)
            json.name("startEpochDay").value(goal.startEpochDay)
            json.name("endEpochDay")
            if (goal.endEpochDay == null) json.nullValue() else json.value(goal.endEpochDay)
            json.name("activeSlot")
            if (goal.activeSlot == null) json.nullValue() else json.value(goal.activeSlot.toLong())
            json.endObject()
        }
        json.endArray().name("completions").beginArray()
        for (record in data.completions) {
            json.beginObject()
            json.name("id").value(record.id)
            json.name("goalId").value(record.goalId)
            json.name("dateEpochDay").value(record.dateEpochDay)
            json.name("completedAtMillis").value(record.completedAtMillis)
            json.name("source").value(record.source)
            json.endObject()
        }
        json.endArray().name("settings").beginObject()
        with(data.settings) {
            json.name("onboardingCompleted").value(onboardingCompleted)
            json.name("reminderEnabled").value(reminderEnabled)
            json.name("reminderHour").value(reminderHour.toLong())
            json.name("reminderMinute").value(reminderMinute.toLong())
            json.name("hideWidgetName").value(hideWidgetName)
        }
        json.endObject().endObject()
        json.flush()
        output.flush()
    }

    fun read(input: InputStream): BackupData {
        val bounded = object : FilterInputStream(input) {
            var remaining = LIMIT
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val count = super.read(b, off, minOf(remaining + 1, len))
                if (count > remaining) throw FormatError(TOO_LARGE)
                if (count > 0) remaining -= count
                return count
            }
            override fun read(): Int = super.read().also {
                if (it != -1 && remaining-- == 0) throw FormatError(TOO_LARGE)
            }
        }
        val data = try {
            JsonReader(InputStreamReader(bounded, Charsets.UTF_8.newDecoder())).use { it.readData() }
        } catch (error: FormatError) {
            throw error
        } catch (error: Exception) {
            // Android's parser can include part of the document in its exception message.
            throw IllegalArgumentException(INVALID, error)
        }
        data.validate()
        return data.portable()
    }

    private fun JsonReader.readData(): BackupData {
        var goals: List<GoalEntity>? = null
        var completions: List<CompletionEntity>? = null
        var settings: AppSettings? = null
        val seen = mutableSetOf<String>()
        beginObject()
        while (hasNext()) {
            val key = nextName()
            require(seen.add(key)) { INVALID }
            when (key) {
                "schemaVersion" -> if (integer() != VERSION) throw FormatError("备份版本不兼容，请检查应用版本")
                "goals" -> goals = rows(BackupData.MAX_GOALS) {
                    val row = fields(goalKeys)
                    GoalEntity(
                        id = row["id"] as Long,
                        name = row["name"] as String,
                        iconKey = row["iconKey"] as String,
                        startEpochDay = row["startEpochDay"] as Long,
                        endEpochDay = row["endEpochDay"] as Long?,
                        activeSlot = (row["activeSlot"] as Long?)?.let { Math.toIntExact(it) },
                    )
                }
                "completions" -> completions = rows(BackupData.MAX_RECORDS) {
                    val row = fields(recordKeys)
                    CompletionEntity(
                        id = row["id"] as Long,
                        goalId = row["goalId"] as Long,
                        dateEpochDay = row["dateEpochDay"] as Long,
                        completedAtMillis = row["completedAtMillis"] as Long,
                        source = row["source"] as String,
                    )
                }
                "settings" -> {
                    val row = fields(settingsKeys)
                    settings = AppSettings(
                        onboardingCompleted = row["onboardingCompleted"] as Boolean,
                        reminderEnabled = row["reminderEnabled"] as Boolean,
                        reminderHour = Math.toIntExact(row["reminderHour"] as Long),
                        reminderMinute = Math.toIntExact(row["reminderMinute"] as Long),
                        hideWidgetName = row["hideWidgetName"] as Boolean,
                    )
                }
                else -> throw IllegalArgumentException(INVALID)
            }
        }
        endObject()
        require(peek() == JsonToken.END_DOCUMENT && "schemaVersion" in seen) { INVALID }
        return BackupData(requireNotNull(goals), requireNotNull(completions), requireNotNull(settings))
    }

    private fun JsonReader.integer(): Long {
        require(peek() == JsonToken.NUMBER) { INVALID }
        return nextString().toLong()
    }

    private fun JsonReader.fields(keys: Set<String>): Map<String, Any?> {
        val row = mutableMapOf<String, Any?>()
        beginObject()
        while (hasNext()) {
            val key = nextName()
            require(key in keys && key !in row) { INVALID }
            row[key] = when (peek()) {
                JsonToken.STRING -> nextString()
                JsonToken.BOOLEAN -> nextBoolean()
                JsonToken.NUMBER -> integer()
                JsonToken.NULL -> { nextNull(); null }
                else -> throw IllegalArgumentException(INVALID)
            }
        }
        endObject()
        require(row.size == keys.size) { INVALID }
        return row
    }

    private inline fun <T> JsonReader.rows(limit: Int, readRow: () -> T): List<T> {
        val result = mutableListOf<T>()
        beginArray()
        while (hasNext()) {
            if (result.size >= limit) throw FormatError("备份记录过多")
            result.add(readRow())
        }
        endArray()
        return result
    }
}
