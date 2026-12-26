// <!-- Lucian UX/UI Prompt #039 · MIT License (c) 2026 Seokwoooo · https://lucianlabs.dev/uxui-prompt/#039 -->
package com.hfuu.schedule.ui.theme

import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.DragScope
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.MutatePriority
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.pager.PagerState
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val FluidEase = CubicBezierEasing(.32f, 0f, .22f, 1f)
internal const val TAB_MS = 260
internal const val DETAIL_MS = 310
internal val PageSpring = spring<Float>(dampingRatio = 1f, stiffness = 480f)

internal fun trackDelta(pixels: Float, width: Int, count: Int, rtl: Boolean): Float {
    require(count > 0 && width > 0)
    return pixels * count / width * (if (rtl) -1f else 1f)
}

// Units are tabs and tabs per second, independent of density or screen width.
internal data class Release(val position: Float, val velocity: Float) {
    fun destination(count: Int): Int {
        require(count > 0)
        val projection = (velocity * .065f).coerceIn(-.32f, .32f)
        return (position + projection).roundToInt().coerceIn(0, count - 1)
    }
}

@Composable
internal fun Modifier.pressFeedback(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .979f else 1f, spring(1f, 1800f), label = "press"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
}

// The tab strip is narrower than the pages. Translate a single tab's travel into
// exactly one page, using the pager's scroll mutex so a finger interrupts a tap.
private class PagerTrack(
    val pager: PagerState, val count: Int, val rtl: Boolean
) : DraggableState {
    var width = 0
    fun tabs(px: Float) = trackDelta(px, width.coerceAtLeast(1), count, rtl)
    private fun pixels(px: Float) = tabs(px) * pager.layoutInfo.pageSize

    override suspend fun drag(dragPriority: MutatePriority, block: suspend DragScope.() -> Unit) {
        pager.scroll(dragPriority) {
            val scroll = this
            block(object : DragScope {
                override fun dragBy(pixels: Float) {
                    scroll.scrollBy(this@PagerTrack.pixels(pixels))
                }
            })
        }
    }

    override fun dispatchRawDelta(delta: Float) {
        pager.dispatchRawDelta(pixels(delta))
    }
}

@Composable
private fun Modifier.pagerTrack(pager: PagerState, count: Int, rtl: Boolean): Modifier {
    val track = remember(pager, count, rtl) { PagerTrack(pager, count, rtl) }
    return onSizeChanged { track.width = it.width }.draggable(
        state = track, orientation = Orientation.Horizontal,
        onDragStopped = { velocity ->
            val x = pager.currentPage + pager.currentPageOffsetFraction
            val target = Release(x, track.tabs(velocity)).destination(count)
            pager.animateScrollToPage(target, animationSpec = PageSpring)
        }
    )
}

// Read the animation in draw, so moving the indicator never remeasures the row.
@Composable
internal fun Modifier.selectionTrack(
    index: Int, count: Int, color: Color, pager: PagerState? = null,
    showRule: Boolean = false, onSelect: (Int) -> Unit
): Modifier {
    val square = AppTheme.isMasses
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return selectableGroup().motionTrack(index, count, pager, onSelect = onSelect) { current ->
        val width = size.width / count
        val target = if (rtl) count - 1 - current else current
        val x = width * target.coerceIn(0f, count - 1f)
        val radius = if (square) 2.dp.toPx() else 14.dp.toPx()
        drawRoundRect(color, Offset(x, 0f), Size(width, size.height), CornerRadius(radius))
        if (showRule) {
            drawRect(MassesCobalt, Offset(x, 0f), Size(width, 2.5.dp.toPx()))
            val dot = 4.dp.toPx()
            val edge = if (rtl) x + 6.dp.toPx() else x + width - 10.dp.toPx()
            drawRect(MassesCrimson, Offset(edge, 6.dp.toPx()), Size(dot, dot))
        }
    }
}

@Composable
internal fun SlidingTabs(labels: List<String>, selected: Int, pager: PagerState? = null, onSelect: (Int) -> Unit) {
    val colors = AppTheme.colors
    val focus = remember(labels.size) { List(labels.size) { FocusRequester() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(if (AppTheme.isMasses) 2.dp else 17.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.segmentedBg)
            .padding(3.dp)
            .selectionTrack(selected, labels.size, colors.surface, pager, onSelect = onSelect)
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            val tint = if (active) colors.primaryDeep else colors.textSecondary
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp).clip(shape)
                    .focusRequester(focus[index])
                    .onPreviewKeyEvent {
                        val step = when (it.key) {
                            Key.DirectionLeft -> if (rtl) 1 else -1
                            Key.DirectionRight -> if (rtl) -1 else 1
                            else -> return@onPreviewKeyEvent false
                        }
                        if (it.type == KeyEventType.KeyDown) {
                            val next = (index + step + labels.size) % labels.size
                            focus[next].requestFocus()
                            onSelect(next)
                        }
                        true
                    }
                    .selectable(active, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// Drag values are consumed in the draw phase. Switching from finger control to
// spring control must keep the last position visible until snapTo has completed.
@Composable
internal fun Modifier.motionTrack(
    index: Int, count: Int, pager: PagerState? = null, travel: Dp? = null,
    onSelect: (Int) -> Unit, render: DrawScope.(Float) -> Unit
): Modifier {
    require(index in 0 until count)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val select by rememberUpdatedState(onSelect)
    val position = remember(count, rtl) {
        Animatable(index.toFloat()).apply { updateBounds(0f, count - 1f) }
    }
    var drag by remember(count, rtl) { mutableStateOf<Float?>(null) }
    var bridge by remember(count, rtl) { mutableStateOf<Float?>(null) }
    var release by remember(count, rtl) { mutableStateOf<Release?>(null) }
    val dragging by remember(count, rtl) { derivedStateOf { drag != null } }
    val animationScope = rememberCoroutineScope()
    LaunchedEffect(position, index, dragging, release) {
        if (pager != null) return@LaunchedEffect
        if (dragging) {
            position.stop()
        } else {
            val handoff = release?.takeIf { bridge != null }
            if (handoff != null) {
                position.snapTo(handoff.position)
                bridge = null
            }
            // Let Animatable interrupt its own spring. Cancelling the old job before
            // animateTo reads its velocity makes fast reversals start from rest.
            animationScope.launch {
                position.animateTo(index.toFloat(), if (travel == null) PageSpring else SwitchSpring,
                    initialVelocity = handoff?.velocity ?: position.velocity)
            }
        }
    }

    // Pager content and its indicator have one clock. A swipe can reverse at any point.
    val input = if (pager != null) pagerTrack(pager, count, rtl) else pointerInput(count, rtl, travel) {
        val tracker = VelocityTracker()
        fun toSteps(px: Float): Float = if (travel == null) {
            trackDelta(px, size.width, count, rtl)
        } else px / travel.toPx() * (if (rtl) -1f else 1f)
        fun finish(cancelled: Boolean) {
            val x = drag ?: return
            val speed = if (cancelled || size.width == 0) 0f else
                toSteps(tracker.calculateVelocity().x).coerceIn(-6f, 6f)
            val handoff = Release(x, speed)
            // Keep the last touch visible until the animation has acquired the same value.
            bridge = x
            release = handoff
            drag = null
            if (!cancelled) select(handoff.destination(count))
        }
        detectHorizontalDragGestures(
            onDragStart = {
                release = null
                tracker.resetTracking()
                drag = bridge ?: position.value
            },
            onDragCancel = { finish(true) },
            onDragEnd = { finish(false) }
        ) { change, delta ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            if (size.width > 0) {
                val step = toSteps(delta)
                drag = ((drag ?: position.value) + step).coerceIn(0f, count - 1f)
            }
        }
    }
    return input.drawBehind {
        val current = if (pager != null) pager.currentPage + pager.currentPageOffsetFraction
            else drag ?: bridge ?: position.value
        render(current)
    }
}
