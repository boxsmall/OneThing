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

@Composable
internal fun GoalIconImage(key: String, size: Dp = 64.dp) {
    val icon = GoalIcon.fromKey(key)
    val resource = when (icon) {
        GoalIcon.WALK -> R.drawable.ic_goal_walk
        GoalIcon.READ -> R.drawable.ic_goal_read
        GoalIcon.SLEEP -> R.drawable.ic_goal_sleep
        GoalIcon.WATER -> R.drawable.ic_goal_water
        GoalIcon.STRETCH -> R.drawable.ic_goal_stretch
        GoalIcon.STUDY -> R.drawable.ic_goal_study
        GoalIcon.MEDICINE -> R.drawable.ic_goal_medicine
        GoalIcon.OTHER -> R.drawable.ic_goal_other
    }
    Image(painterResource(resource), "${icon.label}图标",
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).testTag("goal-icon-${icon.key}"))
}

@Composable
internal fun GoalIconField(iconKey: String, enabled: Boolean, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .border(1.dp, Hairline, RoundedCornerShape(16.dp))
        .clickable(enabled = enabled, role = Role.Button) { open = true }
        .testTag("goal-icon-picker").padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        GoalIconImage(iconKey, 48.dp)
        Column(Modifier.weight(1f)) {
            Text("目标图标", color = Ink)
            Text(GoalIcon.fromKey(iconKey).label, color = MutedInk)
        }
        Text("更换 ›", color = MutedInk)
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false }, title = { Text("选择目标图标") },
        containerColor = Paper,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GoalIcon.entries.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { icon ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                                .background(if (icon.key == iconKey) BrandGreenSoft else Paper)
                                .border(if (icon.key == iconKey) 2.dp else 1.dp,
                                    if (icon.key == iconKey) BrandGreen else Hairline, RoundedCornerShape(16.dp))
                                .selectable(selected = icon.key == iconKey, enabled = enabled, role = Role.RadioButton) {
                                    onSelect(icon.key); open = false
                                }.testTag("choose-icon-${icon.key}").padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                GoalIconImage(icon.key, 64.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(icon.label, color = Ink, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("取消") } },
    )
}
