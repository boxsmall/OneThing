package com.boxsmall.onething.widget

import com.boxsmall.onething.domain.GoalProgressCalculator
import com.boxsmall.onething.domain.GoalProgressKind
import com.boxsmall.onething.domain.GoalSnapshot
import com.boxsmall.onething.domain.GoalStatsCalculator
import java.time.LocalDate

internal sealed interface WidgetState {
    data object Create : WidgetState
    data class Done(val streak: Int, val iconKey: String = "other") : WidgetState
    data class Ready(
        val goalId: Long,
        val today: LocalDate,
        val generation: Long,
        val name: String?,
        val iconKey: String,
        val interrupted: Boolean,
    ) : WidgetState
}

internal fun widgetState(
    goal: GoalSnapshot?,
    today: LocalDate,
    generation: Long,
    hideName: Boolean,
): WidgetState {
    if (goal == null || !goal.isActive) return WidgetState.Create
    val progress = GoalProgressCalculator.calculate(goal, today)
    return when (progress.kind) {
        GoalProgressKind.ACTIVE_DONE ->
            WidgetState.Done(GoalStatsCalculator.calculate(goal.completionDates, today).currentStreak, goal.iconKey)
        GoalProgressKind.ACTIVE_UNDONE, GoalProgressKind.ACTIVE_INTERRUPTED ->
            WidgetState.Ready(
                goal.id, today, generation, goal.name.takeUnless { hideName }, goal.iconKey,
                interrupted = progress.kind == GoalProgressKind.ACTIVE_INTERRUPTED,
            )
    }
}

/** Reserve room for the entire action or day count before spending space on a name. */
internal enum class WidgetLayout { PILL, STRIP, SMALL, CARD }

internal fun widgetLayout(width: Float, height: Float): WidgetLayout = when {
    height < 96 || width > height * 1.7f ->
        if (width < 210) WidgetLayout.PILL else WidgetLayout.STRIP
    width < 140 || height < 132 -> WidgetLayout.SMALL
    else -> WidgetLayout.CARD
}
