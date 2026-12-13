package com.whiteboard.minimal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale

private data class SwatchGroup(val title: String, val colors: List<Int>)

private fun argb(value: Long): Int = value.toInt()

private val QUICK_COLORS = listOf(
    argb(0xFF000000), argb(0xFFFFFFFF), argb(0xFFFF3B30), argb(0xFF007AFF),
    argb(0xFF34C759), argb(0xFFFFCC00), argb(0xFFFF9500), argb(0xFFAF52DE),
)

private val PALETTE_GROUPS = listOf(
    SwatchGroup(
        "Monochrome & Grays",
        listOf(
            argb(0xFF000000), argb(0xFF1A1A1A), argb(0xFF333333), argb(0xFF4D4D4D),
            argb(0xFF666666), argb(0xFF808080), argb(0xFF999999), argb(0xFFB3B3B3),
            argb(0xFFD9D9D9), argb(0xFFFFFFFF),
        ),
    ),
    SwatchGroup(
        "Vivid Primaries & Brights",
        listOf(
            argb(0xFFFF3B30), argb(0xFFFF9500), argb(0xFFFFCC00), argb(0xFF34C759),
            argb(0xFF30B0C7), argb(0xFF007AFF), argb(0xFF5856D6), argb(0xFFAF52DE),
            argb(0xFFFF2D55), argb(0xFFFF00FF), argb(0xFF00E5FF), argb(0xFF7CFF00),
        ),
    ),
    SwatchGroup(
        "High-Visibility Neons",
        listOf(
            argb(0xFF39FF14), argb(0xFFFF073A), argb(0xFFFFE600), argb(0xFF00F5FF),
            argb(0xFFFF00E5), argb(0xFF7CFF00), argb(0xFFFF6A00), argb(0xFF00FF9D),
            argb(0xFF9D00FF), argb(0xFFF8FF00),
        ),
    ),
    SwatchGroup(
        "Soft Pastels",
        listOf(
            argb(0xFFFFB3BA), argb(0xFFFFDFBA), argb(0xFFFFFFBA), argb(0xFFBAFFC9),
            argb(0xFFBAE1FF), argb(0xFFE0BBE4), argb(0xFFFEC8D8), argb(0xFFD4F0F0),
            argb(0xFFC9E4DE), argb(0xFFF7D6E0),
        ),
    ),
    SwatchGroup(
        "Warm & Earth",
        listOf(
            argb(0xFF8B4513), argb(0xFFA0522D), argb(0xFFCD853F), argb(0xFFDEB887),
            argb(0xFFD2691E), argb(0xFFB22222), argb(0xFF8B0000), argb(0xFFF4A460),
            argb(0xFFDAA520), argb(0xFFE9967A),
        ),
    ),
    SwatchGroup(
        "Cool & Ocean",
        listOf(
            argb(0xFF003F5C), argb(0xFF005F73), argb(0xFF0A9396), argb(0xFF94D2BD),
            argb(0xFF2E86AB), argb(0xFF1B4965), argb(0xFF5FA8D3), argb(0xFF48CAE4),
            argb(0xFF0077B6), argb(0xFF00B4D8),
        ),
    ),
)

private fun Int.toHexString(): String =
    String.format(Locale.US, "#%06X", this and 0xFFFFFF)

private fun parseHexColor(input: String): Int? {
    val trimmed = input.trim().removePrefix("#")
    if (trimmed.length != 6) return null
    val value = trimmed.toLongOrNull(16) ?: return null
    return (0xFF000000L or value).toInt()
}

private fun colorFromHsv(hue: Float, saturation: Float, value: Float): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))

/**
 * Full colour studio: quick row, 62 curated swatches, an interactive HSV
 * square + hue bar, a validated HEX field and the last 10 used colours.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ColorPickerSheet(
    currentColor: Int,
    recentColors: List<Int>,
    onColorSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The sheet keeps its own live colour while a finger drags the HSV square,
    // and pushes a single update to the ViewModel when the gesture settles.
    // That avoids recomposing the whole screen for every touch sample.
    var picked by remember { mutableIntStateOf(currentColor) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Color",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = picked.toHexString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(picked))
                            .border(
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                CircleShape,
                            )
                            .semantics { contentDescription = "Current color" },
                    )
                }
                Spacer(Modifier.height(18.dp))
                SectionTitle("Quick picks")
                Spacer(Modifier.height(8.dp))
                SwatchRow(
                    colors = QUICK_COLORS,
                    currentColor = picked,
                    size = 30.dp,
                    onColorSelected = {
                        picked = it
                        onColorSelected(it)
                    },
                )
                Spacer(Modifier.height(20.dp))
                SectionTitle("Custom")
                Spacer(Modifier.height(10.dp))
                HsvPicker(
                    color = picked,
                    onPreview = { picked = it },
                    onCommit = {
                        picked = it
                        onColorSelected(it)
                    },
                )
                Spacer(Modifier.height(14.dp))
                HexField(
                    color = picked,
                    onColorChange = {
                        picked = it
                        onColorSelected(it)
                    },
                )
                if (recentColors.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    SectionTitle("Recent")
                    Spacer(Modifier.height(8.dp))
                    SwatchRow(
                        colors = recentColors.take(10),
                        currentColor = picked,
                        size = 32.dp,
                        onColorSelected = {
                            picked = it
                            onColorSelected(it)
                        },
                    )
                }
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(16.dp))
            }

            items(PALETTE_GROUPS) { group ->
                SectionTitle(group.title)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 8,
                ) {
                    for (color in group.colors) {
                        ColorSwatch(
                            color = color,
                            selected = color == picked,
                            size = 32.dp,
                            onClick = {
                                picked = color
                                onColorSelected(color)
                            },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }

            item {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwatchRow(
    colors: List<Int>,
    currentColor: Int,
    size: androidx.compose.ui.unit.Dp,
    onColorSelected: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        maxItemsInEachRow = 8,
    ) {
        for (color in colors) {
            ColorSwatch(
                color = color,
                selected = color == currentColor,
                size = size,
                onClick = { onColorSelected(color) },
            )
        }
    }
}

@Composable
private fun ColorSwatch(
    color: Int,
    selected: Boolean,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(color))
            .border(
                BorderStroke(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else outline.copy(alpha = 0.55f),
                ),
                CircleShape,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Color ${color.toHexString()}" },
    )
}

@Composable
private fun HsvPicker(
    color: Int,
    onPreview: (Int) -> Unit,
    onCommit: (Int) -> Unit,
) {
    val initial = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
    }
    var hue by remember { mutableFloatStateOf(initial[0]) }
    var saturation by remember { mutableFloatStateOf(initial[1]) }
    var brightness by remember { mutableFloatStateOf(initial[2]) }
    var latestColor by remember { mutableIntStateOf(color) }
    var lastEmitted by remember { mutableIntStateOf(color) }

    // Keep the picker in sync when a swatch or the HEX field changes the
    // colour, but ignore the echoes of our own preview updates.
    LaunchedEffect(color) {
        if (color == lastEmitted) return@LaunchedEffect
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        if (hsv[1] > 0f) hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
        latestColor = color
        lastEmitted = color
    }

    fun apply(h: Float, s: Float, v: Float, commit: Boolean) {
        hue = h
        saturation = s.coerceIn(0f, 1f)
        brightness = v.coerceIn(0f, 1f)
        val next = colorFromHsv(hue, saturation, brightness)
        latestColor = next
        lastEmitted = next
        onPreview(next)
        if (commit) onCommit(next)
    }

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(hue) {
                    detectTapGestures { position ->
                        apply(
                            hue,
                            position.x / size.width,
                            1f - position.y / size.height,
                            commit = true,
                        )
                    }
                }
                .pointerInput(hue) {
                    detectDragGestures(
                        onDragStart = { position ->
                            apply(
                                hue,
                                position.x / size.width,
                                1f - position.y / size.height,
                                commit = false,
                            )
                        },
                        onDragEnd = { onCommit(latestColor) },
                        onDragCancel = { onCommit(latestColor) },
                    ) { change, _ ->
                        apply(
                            hue,
                            change.position.x / size.width,
                            1f - change.position.y / size.height,
                            commit = false,
                        )
                        change.consume()
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val thumb = Offset(saturation * size.width, (1f - brightness) * size.height)
                drawCircle(Color.Black.copy(alpha = 0.35f), radius = 9.dp.toPx(), center = thumb, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, radius = 8.dp.toPx(), center = thumb, style = Stroke(2.dp.toPx()))
            }
        }

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) {
                    detectTapGestures { position ->
                        apply(
                            (position.x / size.width * 360f).coerceIn(0f, 359.9f),
                            saturation,
                            brightness,
                            commit = true,
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onCommit(latestColor) },
                        onDragCancel = { onCommit(latestColor) },
                    ) { change, _ ->
                        apply(
                            (change.position.x / size.width * 360f).coerceIn(0f, 359.9f),
                            saturation,
                            brightness,
                            commit = false,
                        )
                        change.consume()
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
                val hueColors = (0..12).map { index -> Color.hsv((index * 30f) % 360f, 1f, 1f) }
                drawRect(Brush.horizontalGradient(hueColors))
                val x = (hue / 360f) * size.width
                drawCircle(
                    color = Color.Black.copy(alpha = 0.4f),
                    radius = 11.dp.toPx(),
                    center = Offset(x, size.height / 2f),
                    style = Stroke(3.dp.toPx()),
                )
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(x, size.height / 2f),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun HexField(
    color: Int,
    onColorChange: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(color.toHexString()) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(color, focused) {
        if (!focused) text = color.toHexString()
    }

    Text(
        text = "HEX",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val filtered = raw.uppercase(Locale.US)
                .filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                .take(7)
            val normalized = if (filtered.startsWith("#")) filtered else "#$filtered"
            text = normalized.take(7)
            parseHexColor(normalized)?.let(onColorChange)
        },
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                focused = it.isFocused
            },
        singleLine = true,
        placeholder = { Text("#RRGGBB") },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
        shape = RoundedCornerShape(14.dp),
        supportingText = {
            Text(
                text = if (parseHexColor(text) != null) "Valid RGB color" else "Use #RRGGBB",
                textAlign = TextAlign.Start,
            )
        },
    )
}
