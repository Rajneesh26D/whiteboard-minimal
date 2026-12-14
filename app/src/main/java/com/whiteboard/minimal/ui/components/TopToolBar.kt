package com.whiteboard.minimal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.viewmodel.WhiteboardUiState

/**
 * Sticky quick-access pill pinned to the top edge of the board. It keeps the
 * two pens, pen/eraser switching, the glow-text tool, undo and redo one tap
 * away, even when the bottom toolbar is faded or collapsed.
 */
@Composable
fun TopToolBar(
    state: WhiteboardUiState,
    modifier: Modifier = Modifier,
    onPenSlotClick: (Int) -> Unit = {},
    onEraserClick: () -> Unit = {},
    onSelectFreeEraser: () -> Unit = {},
    onSelectLineEraser: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
) {
    var showEraserMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.semantics { contentDescription = "Quick tools" },
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PenSlotChip(
                index = 0,
                colorArgb = state.penColors.getOrElse(0) { state.colorArgb },
                selected = state.tool == ToolMode.PEN && state.activePen == 0,
                onClick = { onPenSlotClick(0) },
            )
            PenSlotChip(
                index = 1,
                colorArgb = state.penColors.getOrElse(1) { state.colorArgb },
                selected = state.tool == ToolMode.PEN && state.activePen == 1,
                onClick = { onPenSlotClick(1) },
            )
            PenSlotChip(
                index = 2,
                colorArgb = state.penColors.getOrElse(2) { state.colorArgb },
                selected = state.isGlowPen,
                glow = true,
                onClick = { onPenSlotClick(2) },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolChip(
                    icon = Icons.Rounded.AutoFixNormal,
                    label = "Eraser",
                    selected = state.isEraser,
                    onClick = onEraserClick,
                )
                Box {
                    QuickIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose eraser mode",
                        enabled = true,
                        onClick = { showEraserMenu = true },
                    )
                    DropdownMenu(
                        expanded = showEraserMenu,
                        onDismissRequest = { showEraserMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Free eraser") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixNormal,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = {
                                if (state.tool == ToolMode.FREE_ERASER) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = {
                                showEraserMenu = false
                                onSelectFreeEraser()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Line eraser") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Gesture,
                                    contentDescription = null,
                                )
                            },
                            trailingIcon = {
                                if (state.tool == ToolMode.LINE_ERASER) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = {
                                showEraserMenu = false
                                onSelectLineEraser()
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .width(1.dp)
                    .height(20.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            )

            QuickIconButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                contentDescription = "Undo",
                enabled = state.canUndo,
                onClick = onUndo,
            )
            QuickIconButton(
                icon = Icons.AutoMirrored.Rounded.Redo,
                contentDescription = "Redo",
                enabled = state.canRedo,
                onClick = onRedo,
            )
        }
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.8f),
        )
    }
}

@Composable
private fun PenSlotChip(
    index: Int,
    colorArgb: Int,
    selected: Boolean,
    glow: Boolean = false,
    onClick: () -> Unit,
) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Pen ${index + 1}" }
            .padding(horizontal = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glow) {
            // A soft outer ring hints that this pen draws with a halo.
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb).copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(colorArgb))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)
                            },
                            shape = CircleShape,
                        ),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(colorArgb))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.75f),
        )
    }
}

@Composable
private fun QuickIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
            )
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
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
