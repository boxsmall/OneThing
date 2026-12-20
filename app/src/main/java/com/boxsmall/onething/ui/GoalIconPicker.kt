package com.boxsmall.onething.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.boxsmall.onething.R
import com.boxsmall.onething.domain.GoalIcon
import com.boxsmall.onething.ui.theme.*

internal fun goalIconResource(icon: GoalIcon): Int = when (icon) {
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
internal fun GoalIconImage(key: String, size: Dp = 64.dp) {
    val icon = GoalIcon.fromKey(key)
    Image(painterResource(goalIconResource(icon)), "${icon.label}图标",
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).testTag("goal-icon-${icon.key}"))
}

@Composable
internal fun GoalIconField(iconKey: String, enabled: Boolean, creating: Boolean = false, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(Color.White).heightIn(min = if (creating) 76.dp else 66.dp)
        .border(1.dp, Hairline, RoundedCornerShape(16.dp))
        .clickable(enabled = enabled, role = Role.Button) { open = true }
        .testTag("goal-icon-picker").padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GoalIconImage(iconKey, 42.dp)
        Column(Modifier.weight(1f)) {
            Text("目标图标", color = Ink, style = MaterialTheme.typography.labelLarge)
            if (creating) Text(GoalIcon.fromKey(iconKey).label, color = MutedInk, style = MaterialTheme.typography.bodySmall)
        }
        Text("更换 ›", color = MutedInk)
    }
    if (open) FormDialog(onDismiss = { open = false }) { compact ->
        ScreenHeader("选择目标图标") { open = false }
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GoalIcon.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { icon ->
                        val selected = icon.key == iconKey
                        val shape = RoundedCornerShape(16.dp)
                        Column(
                            Modifier.weight(1f).heightIn(min = if (compact) 92.dp else 112.dp)
                                .clip(shape)
                                .background(if (selected) BrandGreenSoft else Color.White)
                                .border(if (selected) 2.dp else 1.dp, if (selected) BrandGreen else Hairline, shape)
                                .selectable(selected, enabled, Role.RadioButton) {
                                    onSelect(icon.key)
                                    open = false
                                }
                                .testTag("choose-icon-${icon.key}").padding(8.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            GoalIconImage(icon.key, if (compact) 46.dp else 60.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(if (selected) "✓  ${icon.label}" else icon.label,
                                color = if (selected) Forest else Ink, textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        FormGap()
        Text(if (creating) "选择后返回创建页" else "选择后返回设置", color = MutedInk,
            style = MaterialTheme.typography.bodyMedium)
        FormLink("取消") { open = false }
    }
}
