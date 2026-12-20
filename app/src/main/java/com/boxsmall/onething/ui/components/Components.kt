package com.boxsmall.onething.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boxsmall.onething.ui.theme.BrandYellow
import com.boxsmall.onething.ui.theme.Hairline
import com.boxsmall.onething.ui.theme.Ink
import com.boxsmall.onething.ui.theme.MutedInk

@Composable
internal fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "‹",
                modifier = Modifier.clearAndSetSemantics {},
                fontSize = 36.sp,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
internal fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    titleColor: Color = Ink,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val stacked = value != null && (value.length > 12 || LocalDensity.current.fontScale > 1.25f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null || stacked) 76.dp else 58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, Hairline, RoundedCornerShape(16.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) titleColor else MutedInk,
                style = if (subtitle != null) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            )
            if (subtitle != null) {
                Text(subtitle, color = MutedInk, fontSize = 13.sp, lineHeight = 20.sp)
            }
            if (stacked) {
                Text(value, color = MutedInk, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (value != null && !stacked) {
            Text(value, modifier = Modifier.padding(start = 10.dp), color = MutedInk,
                textAlign = TextAlign.End, fontSize = 14.sp, lineHeight = 20.sp)
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Text(
                "›",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clearAndSetSemantics {},
                color = MutedInk.copy(alpha = if (enabled) 1f else .4f),
                fontSize = 25.sp,
            )
        }
    }
}

@Composable
internal fun Metric(label: String, value: String) {
    Column(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = "$label，$value"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, color = MutedInk, fontSize = 12.sp)
    }
}

@Composable
internal fun PrimaryButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    containerColor: Color = BrandYellow,
    contentColor: Color = Ink,
    animatePress: Boolean = false,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        targetValue = if (animatePress && pressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "primaryButtonScale",
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .scale(buttonScale)
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Hairline,
            disabledContentColor = MutedInk,
        ),
        interactionSource = interactionSource,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

@Composable
internal fun ToggleCard(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    SettingsCard(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        modifier = modifier
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = title },
    ) { Switch(checked = checked, enabled = enabled, onCheckedChange = null,
        colors = SwitchDefaults.colors(uncheckedThumbColor = Color.White, uncheckedTrackColor = Hairline)) }
}
