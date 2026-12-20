package com.boxsmall.onething.backup

import com.boxsmall.onething.data.local.CompletionEntity
import com.boxsmall.onething.data.local.GoalEntity
import com.boxsmall.onething.data.settings.AppSettings
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.domain.GoalNamePolicy
import java.io.Writer
import java.time.LocalDate

/** Holds exactly the validated records shown to the user. A SAF URI can change before confirmation. */
class BackupPreview internal constructor(internal val data: BackupData) {
    val goalCount: Int get() = data.goals.size
    val completionCount: Int get() = data.completions.size
}

internal data class BackupData(
    val goals: List<GoalEntity>,
    val completions: List<CompletionEntity>,
    val settings: AppSettings,
) {
    // Consent and pending reminders belong to this installation, never to the archive.
    fun portable(): BackupData = copy(
        settings = settings.copy(
            analyticsConsent = null,
            snoozeDate = null,
            snoozeCountToday = 0,
            lastBackfillEpochDay = completions.asSequence().filter { it.source == "BACKFILL" }
                .maxOfOrNull { it.dateEpochDay + 1 },
        ),
    )

    fun validate() {
        require(goals.size <= MAX_GOALS && completions.size <= MAX_RECORDS) { "备份记录过多" }
        require(settings.reminderHour in 0..23 && settings.reminderMinute in 0..59) { "提醒时间无效" }
        require(goals.count { it.isActive } <= 1) { "备份中有多个进行中的目标" }
        val byId = goals.associateBy { it.id }
        require(byId.size == goals.size) { "备份中的目标编号重复" }
        var historyDays = 0L
        for (goal in goals) {
            require(goal.id in 1L until Long.MAX_VALUE && goal.isActive == (goal.endEpochDay == null)) {
                "目标编号或状态无效"
            }
            require(goal.startEpochDay in validDays &&
                (goal.endEpochDay == null || goal.endEpochDay in goal.startEpochDay..validDays.last)
            ) { "目标起止日期无效" }
            if (goal.endEpochDay != null) historyDays += goal.endEpochDay - goal.startEpochDay + 1
            require(historyDays <= 100_000) { "历史目标的总天数过多" }
            require(goal.name.length <= GoalNamePolicy.MAX_INPUT_UNITS && goal.name.none { it == '\u0000' || it == '\n' || it == '\r' } &&
                GoalNamePolicy.normalize(goal.name) == goal.name &&
                GoalIcon.fromKey(goal.iconKey).key == goal.iconKey
            ) { "目标名称或图标无效" }
        }
        val ids = hashSetOf<Long>()
        val days = hashSetOf<Pair<Long, Long>>()
        for (record in completions) {
            val goal = requireNotNull(byId[record.goalId]) { "完成记录缺少对应目标" }
            require(record.id in 1L until Long.MAX_VALUE && ids.add(record.id)) { "完成记录编号无效或重复" }
            require(days.add(record.goalId to record.dateEpochDay)) { "同一目标同一天有多条完成记录" }
            require(record.completedAtMillis >= 0 &&
                record.dateEpochDay in goal.startEpochDay..(goal.endEpochDay ?: validDays.last)
            ) { "完成日期超出目标范围" }
            require(record.source in sources) { "完成来源无效" }
        }
        val lastBackfill = mutableMapOf<Long, Long>()
        for (record in completions.filter { it.source == "BACKFILL" }.sortedBy { it.dateEpochDay }) {
            val last = lastBackfill.put(record.goalId, record.dateEpochDay)
            require(last == null || record.dateEpochDay - last >= 7) { "同一目标在 7 天内有多次补记" }
        }
    }

    fun writeCsv(output: Writer, today: LocalDate) {
        val dates = completions.mapTo(hashSetOf()) { it.goalId to it.dateEpochDay }
        output.write("\uFEFF日期,目标,是否完成\r\n")
        for (goal in goals.sortedBy { it.startEpochDay }) {
            val end = goal.endEpochDay ?: today.toEpochDay()
            // Quoting alone does not stop spreadsheet readers from evaluating formulas.
            val name = if (goal.name.trimStart().first() in formulaPrefixes) "'" + goal.name else goal.name
            val escaped = name.replace("\"", "\"\"")
            for (day in goal.startEpochDay..end) {
                val completed = if ((goal.id to day) in dates) "是" else "否"
                output.write("${LocalDate.ofEpochDay(day)},\"$escaped\",$completed\r\n")
            }
        }
    }

    companion object {
        const val MAX_GOALS = 10_000
        const val MAX_RECORDS = 50_000
        private val validDays = LocalDate.of(1, 1, 1).toEpochDay()..LocalDate.of(9999, 12, 31).toEpochDay()
        private val sources = setOf("APP", "WIDGET", "NOTIFICATION", "BACKFILL")
        private val formulaPrefixes = setOf('=', '+', '-', '@', '＝', '＋', '－', '＠')
    }
}
