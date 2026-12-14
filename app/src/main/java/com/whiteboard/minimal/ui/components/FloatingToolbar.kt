package com.whiteboard.minimal.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.viewmodel.WhiteboardUiState

/**
 * Compact floating pill anchored above the bottom edge. It fades to 15% and
 * stops intercepting touches while a finger is down, so the bottom strip of
 * the canvas is fully drawable.
 */
@Composable
fun FloatingToolbar(
    state: WhiteboardUiState,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
    onPenClick: () -> Unit = {},
    onThicknessClick: () -> Unit = {},
    onColorClick: () -> Unit = {},
    onEraserClick: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onClear: () -> Unit = {},
    onCollapse: () -> Unit = {},
) {
    if (collapsed) return

    val faded = state.isActivelyDrawing
    // The fade-in is delayed: handwriting is a stream of short strokes, and
    // restoring the toolbar between each one made it visibly pulse.
    val toolbarAlpha by animateFloatAsState(
        targetValue = if (faded) 0.15f else 1f,
        animationSpec = if (faded) {
            tween(durationMillis = 80)
        } else {
            tween(durationMillis = 180, delayMillis = 650)
        },
        label = "toolbarAlpha",
    )
    val interactive = !faded

    Surface(
        modifier = modifier
            .alpha(toolbarAlpha)
            .semantics { contentDescription = "Drawing toolbar" },
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolbarIconButton(
                icon = Icons.Rounded.Edit,
                contentDescription = "Pen",
                selected = state.tool == ToolMode.PEN || state.isGlowPen,
                enabled = interactive,
                onClick = onPenClick,
            )
            ToolbarIconButton(
                icon = Icons.Rounded.LineWeight,
                contentDescription = "Thickness",
                enabled = interactive,
                onClick = onThicknessClick,
            )
            ColorDotButton(
                color = Color(state.colorArgb),
                enabled = interactive,
                onClick = onColorClick,
            )
            ToolbarIconButton(
                icon = Icons.Rounded.AutoFixNormal,
                contentDescription = "Eraser",
                selected = state.isEraser,
                enabled = interactive,
                onClick = onEraserClick,
            )
            ToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Undo",
                enabled = interactive && state.canUndo,
                onClick = onUndo,
            )
            ToolbarIconButton(
                icon = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = "Redo",
                enabled = interactive && state.canRedo,
                onClick = onRedo,
            )
            ToolbarIconButton(
                icon = if (state.theme == CanvasTheme.WHITE) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = "Switch theme",
                enabled = interactive,
                onClick = onToggleTheme,
            )
            ToolbarIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Clear canvas",
                enabled = interactive && state.hasContent,
                onClick = onClear,
            )
            ToolbarIconButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Hide toolbar",
                enabled = interactive,
                onClick = onCollapse,
            )
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(background)
            .then(
                if (enabled) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ColorDotButton(
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(19.dp)) {
            drawCircle(color = color, radius = size.minDimension / 2f - 1.dp.toPx())
            drawCircle(
                color = outline.copy(alpha = 0.9f),
                radius = size.minDimension / 2f - 1.dp.toPx(),
                style = Stroke(width = 1.dp.toPx()),
            )
            // A tiny inner ring keeps pure white ink visible on a white pill.
            drawCircle(
                color = Color.Black.copy(alpha = 0.18f),
                radius = size.minDimension / 2f - 1.dp.toPx(),
                style = Stroke(width = 0.5.dp.toPx()),
            )
        }
    }
}

/** The 36dp semi-transparent handle shown after collapsing the toolbar. */
@Composable
fun CollapsedToolbarHandle(
    modifier: Modifier = Modifier,
    onExpand: () -> Unit,
) {
    Surface(
        modifier = modifier
            .size(36.dp)
            .semantics { contentDescription = "Show toolbar" },
        onClick = onExpand,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shadowElevation = 4.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
