package com.whiteboard.minimal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.viewmodel.WhiteboardUiState

private val PEN_PRESETS = listOf(
    "Fine" to 1.5f,
    "Medium" to 3f,
    "Bold" to 6f,
    "Marker" to 12f,
)

private val ERASER_PRESETS = listOf(
    "Small" to 10f,
    "Medium" to 20f,
    "Large" to 32f,
    "XL" to 44f,
)

/**
 * Pen thickness studio. Active tool decides whether this edits the pen width
 * (2-36dp) or the Free Eraser size (8-64dp). The preview circle is drawn at
 * exactly the rendered diameter.
 */
@Composable
fun ThicknessPopover(
    tool: ToolMode,
    penWidthDp: Float,
    eraserWidthDp: Float,
    previewColorArgb: Int,
    onPenWidthChange: (Float) -> Unit,
    onEraserWidthChange: (Float) -> Unit,
    onSelectPen: () -> Unit = {},
    onSelectEraser: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isEraser = tool == ToolMode.FREE_ERASER || tool == ToolMode.LINE_ERASER
    val value = if (isEraser) eraserWidthDp else penWidthDp
    val min = if (isEraser) WhiteboardUiState.MIN_ERASER_WIDTH_DP else WhiteboardUiState.MIN_PEN_WIDTH_DP
    val max = if (isEraser) WhiteboardUiState.MAX_ERASER_WIDTH_DP else WhiteboardUiState.MAX_PEN_WIDTH_DP
    val presets = if (isEraser) ERASER_PRESETS else PEN_PRESETS
    val color = Color(previewColorArgb)
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val widthLabel = if (value == value.toInt().toFloat()) {
        "${value.toInt()} dp"
    } else {
        String.format(java.util.Locale.US, "%.1f dp", value)
    }

    Surface(
        modifier = modifier
            .width(310.dp)
            .semantics { contentDescription = "Thickness popover" },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, outline.copy(alpha = 0.5f)),
        shadowElevation = 14.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeChip(
                        label = "Pen",
                        selected = tool == ToolMode.PEN,
                        onClick = onSelectPen,
                    )
                    ModeChip(
                        label = "Eraser",
                        selected = isEraser,
                        onClick = onSelectEraser,
                    )
                }
                Text(
                    text = widthLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .semantics { contentDescription = "Thickness preview" },
                ) {
                    val diameter = value.dp.toPx()
                    val radius = diameter / 2f
                    if (isEraser) {
                        drawCircle(
                            color = outline,
                            radius = radius,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                        drawCircle(
                            color = onSurface.copy(alpha = 0.12f),
                            radius = radius,
                        )
                    } else {
                        drawCircle(color = color, radius = radius, center = center)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Slider(
                value = value.coerceIn(min, max),
                onValueChange = {
                    if (isEraser) onEraserWidthChange(it) else onPenWidthChange(it)
                },
                valueRange = min..max,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for ((label, preset) in presets) {
                    PresetChip(
                        label = label,
                        selected = kotlin.math.abs(value - preset) < 0.5f,
                        onClick = {
                            if (isEraser) onEraserWidthChange(preset) else onPenWidthChange(preset)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            },
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.7f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            Color.Transparent
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else 0.75f),
            )
        }
    }
}
