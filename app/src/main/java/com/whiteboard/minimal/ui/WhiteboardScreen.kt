package com.whiteboard.minimal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.ui.canvas.WhiteboardCanvasView
import com.whiteboard.minimal.ui.components.CollapsedToolbarHandle
import com.whiteboard.minimal.ui.components.ColorPickerSheet
import com.whiteboard.minimal.ui.components.EdgeScrollBar
import com.whiteboard.minimal.ui.components.EraserModePopover
import com.whiteboard.minimal.ui.components.FloatingToolbar
import com.whiteboard.minimal.ui.components.GlowTextDialog
import com.whiteboard.minimal.ui.components.ThicknessPopover
import com.whiteboard.minimal.ui.components.TopToolBar
import com.whiteboard.minimal.viewmodel.WhiteboardViewModel
import kotlinx.coroutines.delay

/**
 * Root screen: the native canvas fills the window, all controls float above it.
 * The UI can be collapsed to a single 36dp handle, and fades away while the
 * finger is down so the full page is drawable.
 */
@Composable
fun WhiteboardScreen(viewModel: WhiteboardViewModel) {
    val state by viewModel.uiState.collectAsState()
    val density = LocalDensity.current

    var collapsed by rememberSaveable { mutableStateOf(false) }
    var showColorSheet by rememberSaveable { mutableStateOf(false) }
    var showThickness by rememberSaveable { mutableStateOf(false) }
    var showEraserModes by rememberSaveable { mutableStateOf(false) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    var showUndoBar by remember { mutableStateOf(false) }
    var colorSheetSeed by remember { mutableIntStateOf(state.colorArgb) }
    // World-space tap position waiting for the glow-text composer.
    var pendingGlow by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    var canvasView by remember { mutableStateOf<WhiteboardCanvasView?>(null) }
    // Held as a plain State and read inside ScrollBarLayer so a scroll frame
    // recomposes only the thin scrollbar, never the toolbar or the sheet.
    val scrollInfo = remember {
        mutableStateOf(WhiteboardCanvasView.ScrollInfo(0f, 0f, 1, 1f))
    }

    LaunchedEffect(showUndoBar) {
        if (showUndoBar) {
            delay(5_000)
            showUndoBar = false
        }
    }

    val backgroundColor = if (state.theme == CanvasTheme.BLACK) Color.Black else Color.White

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        AndroidView(
            factory = { context ->
                WhiteboardCanvasView(context).also { view ->
                    canvasView = view
                    view.onPenStrokeCommitted = { stroke -> viewModel.commitPenStroke(stroke) }
                    view.onFreeEraseCommitted = { stroke -> viewModel.commitFreeErase(stroke) }
                    view.onLineErased = { ids -> viewModel.eraseStrokes(ids) }
                    view.onDrawingChanged = { active -> viewModel.setActivelyDrawing(active) }
                    view.onScrollChanged = { info -> scrollInfo.value = info }
                    view.onGlowTextTap = { x, y -> pendingGlow = x to y }
                }
            },
            update = { view ->
                view.setCanvasTheme(state.theme)
                view.setInkColor(state.colorArgb)
                view.setPenWidthDp(state.penWidthDp)
                view.setEraserWidthDp(state.eraserWidthDp)
                view.setToolMode(state.tool)
                view.setActions(state.actions)
            },
            modifier = Modifier.fillMaxSize(),
        )

        TopToolBar(
            state = state,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 8.dp),
            onPenSlotClick = { slot ->
                closePopovers(
                    onThickness = { showThickness = false },
                    onEraser = { showEraserModes = false },
                    onColor = { showColorSheet = false },
                )
                viewModel.selectPenSlot(slot)
            },
            onEraserClick = {
                showThickness = false
                showEraserModes = false
                showColorSheet = false
                // Bring back whichever eraser was used last, not always Free.
                viewModel.selectEraser()
            },
            onSelectFreeEraser = { viewModel.selectFreeEraser() },
            onSelectLineEraser = { viewModel.selectLineEraser() },
            onGlowClick = {
                closePopovers(
                    onThickness = { showThickness = false },
                    onEraser = { showEraserModes = false },
                    onColor = { showColorSheet = false },
                )
                viewModel.selectGlowText()
            },
            onUndo = {
                viewModel.undo()
                showUndoBar = false
            },
            onRedo = { viewModel.redo() },
        )

        ScrollBarLayer(
            scrollInfo = scrollInfo,
            interactive = !state.isActivelyDrawing && !showColorSheet &&
                !showThickness && !showEraserModes,
            onScrollToFraction = { fraction -> canvasView?.scrollToFraction(fraction) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 88.dp, bottom = 140.dp, end = 2.dp),
        )

        if (collapsed) {
            CollapsedToolbarHandle(
                onExpand = { collapsed = false },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp, bottom = 18.dp),
            )
        } else {
            FloatingToolbar(
                state = state,
                collapsed = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
                onPenClick = {
                    closePopovers(
                        onThickness = { showThickness = false },
                        onEraser = { showEraserModes = false },
                        onColor = { showColorSheet = false },
                    )
                    viewModel.selectPen()
                },
                onThicknessClick = {
                    showEraserModes = false
                    showColorSheet = false
                    showThickness = !showThickness
                },
                onColorClick = {
                    showThickness = false
                    showEraserModes = false
                    colorSheetSeed = state.colorArgb
                    showColorSheet = true
                },
                onEraserClick = {
                    showThickness = false
                    showColorSheet = false
                    // Restore the remembered eraser mode (free or line).
                    viewModel.selectEraser()
                    // Always surface the mode chooser so the whole-stroke Line
                    // eraser is one tap away, not hidden behind a second tap.
                    showEraserModes = !showEraserModes
                },
                onUndo = {
                    viewModel.undo()
                    showUndoBar = false
                },
                onRedo = { viewModel.redo() },
                onToggleTheme = {
                    showThickness = false
                    showEraserModes = false
                    showColorSheet = false
                    viewModel.toggleTheme()
                },
                onClear = { if (state.hasContent) showClearDialog = true },
                onCollapse = {
                    showThickness = false
                    showEraserModes = false
                    showColorSheet = false
                    collapsed = true
                },
            )
        }

        AnimatedVisibility(
            visible = showUndoBar,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp),
        ) {
            UndoSnackbar(
                message = "Canvas cleared",
                onUndo = {
                    viewModel.undo()
                    showUndoBar = false
                },
            )
        }

        if (showThickness) {
            Popup(
                alignment = Alignment.BottomCenter,
                offset = IntOffset(0, -with(density) { 74.dp.roundToPx() }),
                onDismissRequest = { showThickness = false },
                properties = PopupProperties(focusable = true),
            ) {
                ThicknessPopover(
                    tool = state.tool,
                    penWidthDp = state.penWidthDp,
                    eraserWidthDp = state.eraserWidthDp,
                    previewColorArgb = state.colorArgb,
                    onPenWidthChange = viewModel::setPenWidth,
                    onEraserWidthChange = viewModel::setEraserWidth,
                    onSelectPen = viewModel::selectPen,
                    onSelectEraser = viewModel::selectEraser,
                )
            }
        }

        if (showEraserModes) {
            Popup(
                alignment = Alignment.BottomCenter,
                offset = IntOffset(0, -with(density) { 74.dp.roundToPx() }),
                onDismissRequest = { showEraserModes = false },
                properties = PopupProperties(focusable = true),
            ) {
                EraserModePopover(
                    currentTool = state.tool,
                    onSelectFree = {
                        viewModel.selectFreeEraser()
                        showEraserModes = false
                    },
                    onSelectLine = {
                        viewModel.selectLineEraser()
                        showEraserModes = false
                    },
                )
            }
        }

        if (showColorSheet) {
            ColorPickerSheet(
                currentColor = colorSheetSeed,
                recentColors = state.recentColors,
                onColorSelected = viewModel::setColor,
                onDismiss = { showColorSheet = false },
            )
        }

        pendingGlow?.let { (worldX, worldY) ->
            GlowTextDialog(
                onDismiss = { pendingGlow = null },
                onConfirm = { text, colorArgb ->
                    val action = canvasView?.createGlowText(text, colorArgb, worldX, worldY)
                    if (action != null) viewModel.addGlowText(action)
                    pendingGlow = null
                },
            )
        }

        if (showClearDialog) {
            AlertDialog(
                onDismissRequest = { showClearDialog = false },
                title = { Text("Clear entire canvas?") },
                text = { Text("Every stroke will be removed. You can undo it right after.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showClearDialog = false
                            if (viewModel.clearCanvas()) showUndoBar = true
                        },
                    ) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearDialog = false }) {
                        Text("Cancel")
                    }
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface,
            )
        }
    }
}

private fun closePopovers(
    onThickness: () -> Unit,
    onEraser: () -> Unit,
    onColor: () -> Unit,
) {
    onThickness()
    onEraser()
    onColor()
}

/**
 * Reads the scroll [State] here, not in the parent, so a scroll frame only
 * recomposes this tiny layer instead of the toolbar, popovers and canvas host.
 */
@Composable
private fun ScrollBarLayer(
    scrollInfo: State<WhiteboardCanvasView.ScrollInfo>,
    interactive: Boolean,
    onScrollToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = scrollInfo.value
    EdgeScrollBar(
        scrollFraction = if (info.maxScroll > 0f) {
            info.scrollOffset / info.maxScroll
        } else {
            0f
        },
        visibleFraction = if (info.contentHeight > 0f) {
            info.viewportHeight / info.contentHeight
        } else {
            1f
        },
        interactive = interactive,
        onScrollToFraction = onScrollToFraction,
        modifier = modifier,
    )
}

@Composable
private fun UndoSnackbar(
    message: String,
    onUndo: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onUndo) {
                Text("Undo", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
