package com.hfuu.schedule.ui.theme

import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val SwitchSpring = spring<Float>(dampingRatio = 1f, stiffness = 590f, visibilityThreshold = .001f)

// Thumb width changes under pressure. Both end stops keep the same inset.
internal fun thumbLeft(progress: Float, travel: Float, rtl: Boolean): Float {
    val p = progress.coerceIn(0f, 1f)
    return (if (rtl) 1f - p else p) * travel
}

@Composable
internal fun SwitchRow(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    accent: Color = AppTheme.colors.primary,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val square = AppTheme.isMasses
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val focused by source.collectIsFocusedAsState()
    val pressure = animateFloatAsState(if (pressed || focused) 1f else 0f,
        spring(1f, 1150f), label = "switch pressure")
    val off = if (square) Color(0xFFA0ABB1) else Color(0xFFB2BBC9)

    // A single accessibility action and one callback cover both the label and the track.
    Row(
        Modifier.fillMaxWidth().toggleable(
            value = checked, interactionSource = source, indication = null,
            role = Role.Switch, onValueChange = onChange
        ).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically,
            content = content)
        Box(Modifier.size(52.dp, 48.dp).motionTrack(
            index = if (checked) 1 else 0, count = 2, travel = 22.dp,
            onSelect = { index ->
                val next = index == 1
                if (next != checked) onChange(next)
            }
        ) { progress ->
            val p = progress.coerceIn(0f, 1f)
            val press = pressure.value
            val height = 30.dp.toPx()
            val top = (size.height - height) / 2
            val inset = 3.dp.toPx()
            val radius = if (square) 4.dp.toPx() else height / 2
            val track = lerp(off, accent, p)
            val glow = 3.dp.toPx() * press
            drawRoundRect(accent.copy(alpha = .14f * press), Offset(-glow, top - glow),
                Size(size.width + 2 * glow, height + 2 * glow), CornerRadius(radius + glow))
            drawRoundRect(track, Offset(0f, top), Size(size.width, height), CornerRadius(radius))
            val diameter = height - 2 * inset
            val width = diameter + 4.dp.toPx() * press + 2.dp.toPx() * (4 * p * (1 - p))
            val left = inset + thumbLeft(p, size.width - width - 2 * inset, rtl)
            val origin = Offset(left, top + inset)
            val thumb = Size(width, diameter)
            val corner = CornerRadius(if (square) 2.dp.toPx() else diameter / 2)
            drawRoundRect(Color.Black.copy(alpha = .13f), origin + Offset(0f, 1.dp.toPx()), thumb, corner)
            drawRoundRect(Color.White, origin, thumb, corner)
        })
    }
}
