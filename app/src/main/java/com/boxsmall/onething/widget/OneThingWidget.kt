package com.boxsmall.onething.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.boxsmall.onething.OneThingApplication
import com.boxsmall.onething.R
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.notification.ReminderReceiver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class OneThingWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as OneThingApplication).container
        // Glance can keep a composition alive. Re-read the date and generation even if
        // only the system clock changed or the user restored an identical backup.
        val states = widgetRefresh.map {
            val generation = container.actionGeneration
            val goal = container.goalRepository.observeActiveGoal().first()
            val settings = container.settingsStore.settings.first()
            widgetState(goal, container.dateProvider.today(), generation, settings.hideWidgetName)
        }
        val initial = states.first()
        provideContent {
            val state by states.collectAsState(initial)
            WidgetContent(state)
        }
    }
}

private fun iconResource(key: String): Int = when (GoalIcon.fromKey(key)) {
    GoalIcon.WALK -> R.drawable.ic_goal_walk
    GoalIcon.READ -> R.drawable.ic_goal_read
    GoalIcon.SLEEP -> R.drawable.ic_goal_sleep
    GoalIcon.WATER -> R.drawable.ic_goal_water
    GoalIcon.STRETCH -> R.drawable.ic_goal_stretch
    GoalIcon.STUDY -> R.drawable.ic_goal_study
    GoalIcon.MEDICINE -> R.drawable.ic_goal_medicine
    GoalIcon.OTHER -> R.drawable.ic_goal_other
}

@Composable
private fun WidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val layout = widgetLayout(size.width.value, size.height.value)
    val action = if (state is WidgetState.Ready) {
        actionSendBroadcast(widgetCompletionIntent(context, state))
    } else {
        actionStartActivity(ReminderReceiver.openAppIntent(context))
    }
    val pill = layout == WidgetLayout.PILL
    val small = layout == WidgetLayout.SMALL
    val strip = layout == WidgetLayout.STRIP
    val ready = state is WidgetState.Ready
    val done = state is WidgetState.Done
    val surface = if (pill && ready) R.drawable.widget_button else R.drawable.widget_paper
    val card = GlanceModifier.fillMaxSize().appWidgetBackground()
        .background(ImageProvider(surface)).clickable(action)
    val label = when (state) {
        WidgetState.Create -> context.getString(R.string.widget_create)
        is WidgetState.Done -> context.getString(
            if (pill || small) R.string.widget_days else R.string.widget_done, state.streak,
        )
        is WidgetState.Ready -> context.getString(R.string.widget_action_complete)
    }
    val icon = when (state) {
        WidgetState.Create -> R.drawable.ic_launcher_foreground
        is WidgetState.Done -> if (small) iconResource(state.iconKey) else R.drawable.widget_check
        is WidgetState.Ready -> iconResource(state.iconKey)
    }
    // RemoteViews takes sp. Cap the scaled size only where the fixed launcher cell would clip it.
    val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
    val maxFont = when {
        small -> 15f
        pill && state == WidgetState.Create -> 17f
        else -> 18f
    }
    val font = minOf(16f, maxFont / scale).sp
    val normal = TextStyle(
        color = ColorProvider(Color(0xFF141414)), fontSize = font, textAlign = TextAlign.Center,
    )
    val forest = ColorProvider(Color(0xFF28633C))
    val emphasis = TextStyle(
        color = if (done) forest else ColorProvider(Color(0xFF141414)),
        fontWeight = FontWeight.Bold, fontSize = font, textAlign = TextAlign.Center,
    )
    val check = context.getString(R.string.widget_check)
    val name = (state as? WidgetState.Ready)?.name
    if (pill || strip) {
        Row(
            modifier = card.padding(horizontal = if (pill) 4.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (done || strip) {
                val iconSize = if (done) 22.dp else minOf(36.dp, size.height - 8.dp)
                Image(ImageProvider(icon), if (done) check else null, GlanceModifier.size(iconSize))
            }
            if (strip && name != null) {
                Text(name, GlanceModifier.defaultWeight().padding(horizontal = 6.dp), normal, maxLines = 1)
            }
            // Keep the day count in its own view, even in the wide completion row.
            if (strip && done && size.width >= 254.dp) {
                Text("$check · ", style = emphasis, maxLines = 1)
            }
            val modifier = if (strip && ready) {
                GlanceModifier.background(ImageProvider(R.drawable.widget_button))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            } else GlanceModifier
            Text(label, modifier, emphasis, maxLines = 1)
        }
        return
    }
    Column(
        modifier = card.padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lines = if (size.height >= 158.dp) 2 else 1
        val iconSize = when {
            small -> 36.dp
            done -> 42.dp
            name != null && lines == 2 -> 42.dp
            else -> 48.dp
        }
        Image(ImageProvider(icon), null, GlanceModifier.size(iconSize))
        if (name != null && !small) {
            Text(name, GlanceModifier.padding(vertical = 4.dp), normal, maxLines = lines)
        }
        if (done && !small) {
            Text(context.getString(R.string.widget_today_done),
                GlanceModifier.padding(vertical = 4.dp), emphasis, maxLines = 1)
        }
        if (small || ready && name == null || state is WidgetState.Create) {
            Spacer(GlanceModifier.height(8.dp))
        }
        if (done && small) {
            Row(
                modifier = GlanceModifier.background(ImageProvider(R.drawable.widget_completed))
                    .padding(horizontal = 3.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(ImageProvider(R.drawable.widget_check), check, GlanceModifier.size(18.dp))
                Text(label, style = emphasis, maxLines = 1)
            }
        } else {
            val modifier = if (ready) {
                GlanceModifier.background(ImageProvider(R.drawable.widget_button))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            } else GlanceModifier
            Text(label, modifier, if (done) normal.copy(color = forest) else emphasis, maxLines = 1)
        }
    }
}
