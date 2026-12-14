package com.whiteboard.minimal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val GLOW_RED = 0xFFFF1744.toInt()
private const val GLOW_YELLOW = 0xFFFFD600.toInt()
private const val GLOW_GREEN = 0xFF00E676.toInt()

private enum class GlowChoice(val label: String, val argb: Int) {
    RED("Red", GLOW_RED),
    YELLOW("Yellow", GLOW_YELLOW),
    GREEN("Green", GLOW_GREEN),
}

/**
 * Small composer for a Glow Text stamp: type the text, pick red / yellow /
 * green, preview it, and place it where the canvas was tapped.
 */
@Composable
fun GlowTextDialog(
    onDismiss: () -> Unit,
    onConfirm: (text: String, colorArgb: Int) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var colorArgb by remember { mutableIntStateOf(GLOW_RED) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Glow text") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 160) text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    label = { Text("Text") },
                    placeholder = { Text("Type something…") },
                    maxLines = 3,
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Glow colour",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (choice in GlowChoice.entries) {
                        val selected = colorArgb == choice.argb
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { colorArgb = choice.argb }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(choice.argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                        },
                                        shape = CircleShape,
                                    ),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = choice.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(
                                    alpha = if (selected) 1f else 0.65f,
                                ),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    val preview = text.ifBlank { "Glow" }
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.titleLarge.copy(
                            shadow = Shadow(
                                color = Color(colorArgb),
                                offset = Offset.Zero,
                                blurRadius = 18f,
                            ),
                        ),
                        color = if (text.isBlank()) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        } else {
                            Color(colorArgb)
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text, colorArgb) },
                enabled = text.isNotBlank(),
            ) {
                Text("Place")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    )
}
