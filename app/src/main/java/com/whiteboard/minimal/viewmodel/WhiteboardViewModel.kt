package com.whiteboard.minimal.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.whiteboard.minimal.data.ARGB_BLACK
import com.whiteboard.minimal.data.ARGB_GLOW_GREEN
import com.whiteboard.minimal.data.ARGB_RED
import com.whiteboard.minimal.data.ARGB_WHITE
import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.CanvasRepository
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.data.SavedCanvasState
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.data.adaptColorToTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WhiteboardUiState(
    val actions: List<CanvasAction> = emptyList(),
    val theme: CanvasTheme = CanvasTheme.WHITE,
    val tool: ToolMode = ToolMode.PEN,
    val lastEraser: ToolMode = ToolMode.FREE_ERASER,
    val colorArgb: Int = ARGB_BLACK,
    val penWidthDp: Float = DEFAULT_PEN_WIDTH_DP,
    val eraserWidthDp: Float = DEFAULT_ERASER_WIDTH_DP,
    /** Three independently coloured pens: normal 1, normal 2 and the glow marker. */
    val penColors: List<Int> = listOf(ARGB_BLACK, ARGB_RED, ARGB_GLOW_GREEN),
    val penWidths: List<Float> = listOf(
        DEFAULT_PEN_WIDTH_DP,
        DEFAULT_PEN_WIDTH_DP,
        DEFAULT_PEN_WIDTH_DP,
    ),
    val activePen: Int = 0,
    /** Last normal pen, used when leaving the glow marker. */
    val lastNormalPen: Int = 0,
    val recentColors: List<Int> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isActivelyDrawing: Boolean = false,
    val isLoading: Boolean = true,
) {
    val hasContent: Boolean get() = actions.isNotEmpty()
    val isEraser: Boolean
        get() = tool == ToolMode.FREE_ERASER || tool == ToolMode.LINE_ERASER
    val isGlowPen: Boolean get() = tool == ToolMode.GLOW_PEN

    companion object {
        const val DEFAULT_PEN_WIDTH_DP = 3f
        const val DEFAULT_ERASER_WIDTH_DP = 20f
        const val MIN_PEN_WIDTH_DP = 1f
        const val MAX_PEN_WIDTH_DP = 24f
        const val MIN_ERASER_WIDTH_DP = 8f
        const val MAX_ERASER_WIDTH_DP = 48f
        const val MAX_RECENT_COLORS = 10
    }
}

/**
 * Single source of truth for the board. All mutations go through here; the
 * canvas view renders the emitted [actions] list and reports gestures back.
 *
 * Undo/redo stores immutable list snapshots. Because actions themselves are
 * immutable, a snapshot costs one list reference, not a deep copy.
 */
class WhiteboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CanvasRepository(application)

    private val _uiState = MutableStateFlow(WhiteboardUiState())
    val uiState: StateFlow<WhiteboardUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<List<CanvasAction>>()
    private val redoStack = ArrayDeque<List<CanvasAction>>()

    private var saveJob: Job? = null
    private var loaded = false

    init {
        viewModelScope.launch {
            val saved = repository.load()
            undoStack.clear()
            redoStack.clear()
            _uiState.update { current ->
                // Older saves have two pens (or none): pad the glow marker slot.
                val themeBlack = adaptColorToTheme(ARGB_BLACK, CanvasTheme.WHITE, saved.theme)
                val colors = listOf(
                    saved.penColors.getOrElse(0) { themeBlack },
                    saved.penColors.getOrElse(1) { ARGB_RED },
                    saved.penColors.getOrElse(2) { ARGB_GLOW_GREEN },
                )
                val widths = List(3) { index ->
                    saved.penWidths.getOrElse(index) { WhiteboardUiState.DEFAULT_PEN_WIDTH_DP }
                }
                val active = saved.activePen.coerceIn(0, 2)
                current.copy(
                    // If the user already drew something while loading finished,
                    // keep it after the restored actions instead of dropping it.
                    actions = saved.actions + current.actions,
                    theme = saved.theme,
                    penColors = colors,
                    penWidths = widths,
                    activePen = active,
                    lastNormalPen = if (active == GLOW_PEN_INDEX) 0 else active,
                    tool = if (active == GLOW_PEN_INDEX) ToolMode.GLOW_PEN else ToolMode.PEN,
                    colorArgb = colors[active],
                    penWidthDp = widths[active],
                    recentColors = saved.recentColors.take(WhiteboardUiState.MAX_RECENT_COLORS),
                    canUndo = false,
                    canRedo = false,
                    isLoading = false,
                )
            }
            loaded = true
        }
    }

    // ---------------------------------------------------------------- tools

    fun selectTool(tool: ToolMode) {
        if (_uiState.value.tool == tool) {
            if (_uiState.value.isActivelyDrawing) {
                _uiState.update { it.copy(isActivelyDrawing = false) }
            }
            return
        }
        _uiState.update {
            val selectsEraser = tool == ToolMode.FREE_ERASER || tool == ToolMode.LINE_ERASER
            it.copy(
                tool = tool,
                // Remember which eraser was used last so the eraser button
                // always brings back that same mode.
                lastEraser = if (selectsEraser) tool else it.lastEraser,
                isActivelyDrawing = false,
            )
        }
    }

    /** Returns to the last normal pen (or the current one if already active). */
    fun selectPen() {
        val state = _uiState.value
        if (state.tool == ToolMode.PEN && state.activePen != GLOW_PEN_INDEX) return
        selectPenSlot(state.lastNormalPen.coerceIn(0, 1))
    }

    fun selectFreeEraser() = selectTool(ToolMode.FREE_ERASER)

    fun selectLineEraser() = selectTool(ToolMode.LINE_ERASER)

    /**
     * Switches between the three pens. Slots 0 and 1 are normal pens, slot 2 is
     * the glowing marker, and each slot keeps its own colour and thickness.
     */
    fun selectPenSlot(index: Int) {
        val target = index.coerceIn(0, 2)
        _uiState.update { state ->
            if (state.penColors.size < 3 || state.penWidths.size < 3) return@update state
            val current = state.activePen.coerceIn(0, 2)
            val colors = state.penColors.toMutableList().also { it[current] = state.colorArgb }
            val widths = state.penWidths.toMutableList().also { it[current] = state.penWidthDp }
            state.copy(
                tool = if (target == GLOW_PEN_INDEX) ToolMode.GLOW_PEN else ToolMode.PEN,
                activePen = target,
                lastNormalPen = if (target == GLOW_PEN_INDEX) state.lastNormalPen else target,
                penColors = colors,
                penWidths = widths,
                colorArgb = colors[target],
                penWidthDp = widths[target],
                isActivelyDrawing = false,
            )
        }
        scheduleSave()
    }

    /** Opens whichever eraser mode the user picked last (free or line). */
    fun selectEraser() = selectTool(_uiState.value.lastEraser)

    fun setColor(colorArgb: Int) {
        _uiState.update {
            if (it.penColors.size < 3) {
                it.copy(colorArgb = colorArgb)
            } else {
                val colors = it.penColors.toMutableList().also { list ->
                    list[it.activePen.coerceIn(0, 2)] = colorArgb
                }
                it.copy(colorArgb = colorArgb, penColors = colors)
            }
        }
        scheduleSave()
    }

    fun setPenWidth(dp: Float) {
        val width = dp.coerceIn(WhiteboardUiState.MIN_PEN_WIDTH_DP, WhiteboardUiState.MAX_PEN_WIDTH_DP)
        _uiState.update {
            if (it.penWidths.size < 3) {
                it.copy(penWidthDp = width)
            } else {
                val widths = it.penWidths.toMutableList().also { list ->
                    list[it.activePen.coerceIn(0, 2)] = width
                }
                it.copy(penWidthDp = width, penWidths = widths)
            }
        }
        scheduleSave()
    }

    fun setEraserWidth(dp: Float) {
        _uiState.update {
            it.copy(
                eraserWidthDp = dp.coerceIn(
                    WhiteboardUiState.MIN_ERASER_WIDTH_DP,
                    WhiteboardUiState.MAX_ERASER_WIDTH_DP,
                ),
            )
        }
    }

    fun toggleTheme() {
        _uiState.update { current ->
            val newTheme = if (current.theme == CanvasTheme.WHITE) CanvasTheme.BLACK else CanvasTheme.WHITE
            current.copy(
                theme = newTheme,
                // Adaptive monochrome ink in both pen slots follows the page.
                penColors = current.penColors.map {
                    adaptColorToTheme(it, current.theme, newTheme)
                },
                colorArgb = adaptColorToTheme(current.colorArgb, current.theme, newTheme),
            )
        }
        scheduleSave()
    }

    /** Compose toolbar needs to know when a finger is down to fade itself out. */
    fun setActivelyDrawing(active: Boolean) {
        if (_uiState.value.isActivelyDrawing != active) {
            _uiState.update { it.copy(isActivelyDrawing = active) }
        }
    }

    // ---------------------------------------------------------- drawing ops

    fun commitPenStroke(stroke: CanvasAction.PenStroke) {
        if (stroke.points.isEmpty()) return
        pushUndo(_uiState.value.actions)
        val color = stroke.colorArgb
        _uiState.update { current ->
            current.copy(
                actions = current.actions + stroke,
                recentColors = latestRecentColors(current.recentColors, color),
            )
        }
        scheduleSave()
    }

    fun commitFreeErase(stroke: CanvasAction.FreeEraseStroke) {
        if (stroke.points.isEmpty()) return
        pushUndo(_uiState.value.actions)
        _uiState.update { current -> current.copy(actions = current.actions + stroke) }
        scheduleSave()
    }

    /** Whole-stroke Line Eraser: removes every crossed stroke or text stamp. */
    fun eraseStrokes(ids: Set<String>) {
        if (ids.isEmpty()) return
        val current = _uiState.value.actions
        val remaining = current.filterNot { it.id in ids }
        if (remaining.size == current.size) return
        pushUndo(current)
        _uiState.update { state ->
            state.copy(actions = remaining, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty())
        }
        scheduleSave()
    }

    fun setActionsSnapshot(actions: List<CanvasAction>) {
        pushUndo(_uiState.value.actions)
        _uiState.update { it.copy(actions = actions) }
        scheduleSave()
    }

    // ---------------------------------------------------------- undo / redo

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.actions
        val previous = undoStack.removeLast()
        pushRedo(current)
        _uiState.update {
            it.copy(
                actions = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        scheduleSave(immediate = true)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.actions
        val next = redoStack.removeLast()
        pushUndoSnapshot(current)
        _uiState.update {
            it.copy(
                actions = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        scheduleSave(immediate = true)
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()

    fun canRedo(): Boolean = redoStack.isNotEmpty()

    /** Returns true when there was something to clear (so the UI can offer Undo). */
    fun clearCanvas(): Boolean {
        val current = _uiState.value.actions
        if (current.isEmpty()) return false
        pushUndo(current)
        _uiState.update {
            it.copy(
                actions = emptyList(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        scheduleSave(immediate = true)
        return true
    }

    // -------------------------------------------------------------- saving

    fun saveNow() {
        if (!loaded) return
        saveJob?.cancel()
        val snapshot = snapshot()
        viewModelScope.launch(Dispatchers.IO) { repository.save(snapshot) }
    }

    private fun scheduleSave(immediate: Boolean = false) {
        if (!loaded) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            if (!immediate) delay(AUTO_SAVE_DELAY_MS)
            repository.save(snapshot())
        }
    }

    private fun snapshot(): SavedCanvasState {
        val state = _uiState.value
        return SavedCanvasState(
            actions = state.actions,
            theme = state.theme,
            recentColors = state.recentColors,
            penColors = state.penColors,
            penWidths = state.penWidths,
            activePen = state.activePen,
        )
    }

    private fun pushUndo(actions: List<CanvasAction>) {
        pushUndoSnapshot(actions)
        redoStack.clear()
        _uiState.update { it.copy(canUndo = true, canRedo = false) }
    }

    private fun pushUndoSnapshot(actions: List<CanvasAction>) {
        undoStack.addLast(actions)
        while (undoStack.size > MAX_HISTORY_STEPS) undoStack.removeFirst()
    }

    private fun pushRedo(actions: List<CanvasAction>) {
        redoStack.addLast(actions)
        while (redoStack.size > MAX_HISTORY_STEPS) redoStack.removeFirst()
    }

    private fun latestRecentColors(current: List<Int>, color: Int): List<Int> {
        val next = ArrayList<Int>(WhiteboardUiState.MAX_RECENT_COLORS)
        next.add(color)
        for (existing in current) {
            if (next.size >= WhiteboardUiState.MAX_RECENT_COLORS) break
            if (existing != color) next.add(existing)
        }
        return next
    }

    override fun onCleared() {
        saveJob?.cancel()
        super.onCleared()
    }

    companion object {
        const val MAX_HISTORY_STEPS = 50
        const val AUTO_SAVE_DELAY_MS = 1500L
        const val GLOW_PEN_INDEX = 2
    }
}
