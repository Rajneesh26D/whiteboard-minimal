package com.whiteboard.minimal.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * 1-handed vertical navigation: a thin thumb on the right edge that can be
 * tapped or dragged. It disappears when the page fits on one screen.
 */
@Composable
fun EdgeScrollBar(
    scrollFraction: Float,
    visibleFraction: Float,
    interactive: Boolean,
    onScrollToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canScroll = visibleFraction < 0.999f
    val alpha by animateFloatAsState(
        targetValue = if (canScroll) 1f else 0f,
        label = "scrollBarAlpha",
    )
    val density = LocalDensity.current
    val thumbColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    if (!canScroll) return

    BoxWithConstraints(
        modifier = modifier
            .width(26.dp)
            .alpha(alpha)
            .semantics { contentDescription = "Canvas scroll bar" },
    ) {
        val trackHeightDp = maxHeight
        val thumbHeightDp = maxOf(44.dp, trackHeightDp * visibleFraction.coerceIn(0.04f, 1f))
        val latestVisibleFraction = rememberUpdatedState(visibleFraction)
        val trackPx = with(density) { trackHeightDp.toPx() }
        val thumbPx = with(density) { thumbHeightDp.toPx() }
        val travelPx = (trackPx - thumbPx).coerceAtLeast(1f)
        val thumbTop = travelPx * scrollFraction.coerceIn(0f, 1f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (interactive) {
                        Modifier
                            .pointerInput(trackPx) {
                                detectTapGestures { position ->
                                    val thumb = maxOf(
                                        44.dp,
                                        trackHeightDp * latestVisibleFraction.value.coerceIn(0.04f, 1f),
                                    ).toPx()
                                    val travel = (trackPx - thumb).coerceAtLeast(1f)
                                    val top = (position.y - thumb / 2f).coerceIn(0f, travel)
                                    onScrollToFraction(top / travel)
                                }
                            }
                            .pointerInput(trackPx) {
                                var travel = 1f
                                var dragTop = 0f
                                detectDragGestures(
                                    onDragStart = { position ->
                                        val thumb = maxOf(
                                            44.dp,
                                            trackHeightDp * latestVisibleFraction.value.coerceIn(0.04f, 1f),
                                        ).toPx()
                                        travel = (trackPx - thumb).coerceAtLeast(1f)
                                        dragTop = (position.y - thumb / 2f).coerceIn(0f, travel)
                                        onScrollToFraction(dragTop / travel)
                                    },
                                ) { change, dragAmount ->
                                    dragTop = (dragTop + dragAmount.y).coerceIn(0f, travel)
                                    onScrollToFraction(dragTop / travel)
                                    change.consume()
                                }
                            }
                    } else {
                        Modifier
                    },
                ),
        ) {
            val centerX = size.width / 2f
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(centerX - 1.dp.toPx(), 0f),
                size = Size(2.dp.toPx(), size.height),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
            drawRoundRect(
                color = thumbColor,
                topLeft = Offset(centerX - 2.5.dp.toPx(), thumbTop),
                size = Size(5.dp.toPx(), thumbPx.coerceAtMost(size.height)),
                cornerRadius = CornerRadius(3.dp.toPx()),
            )
        }
    }
}
