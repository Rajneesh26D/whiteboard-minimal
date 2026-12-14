package com.whiteboard.minimal.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The drawing tools: two normal pens, a glow marker pen and two erasers. */
enum class ToolMode { PEN, FREE_ERASER, LINE_ERASER, GLOW_PEN }

/** Pure white or pure black canvas. */
enum class CanvasTheme { WHITE, BLACK }

@Serializable
data class PointFData(val x: Float, val y: Float)

/**
 * One immutable drawing operation. Every action carries its world-space bounding
 * box so the renderer can skip anything that is off screen.
 */
@Serializable
sealed class CanvasAction {
    abstract val id: String
    abstract val minX: Float
    abstract val minY: Float
    abstract val maxX: Float
    abstract val maxY: Float

    /** Moves the action in world space (used when translating older data). */
    abstract fun translated(dx: Float, dy: Float): CanvasAction

    @Serializable
    @SerialName("pen")
    data class PenStroke(
        override val id: String,
        val points: List<PointFData>,
        val colorArgb: Int,
        val isAdaptiveMonochrome: Boolean,
        val strokeWidthPx: Float,
        override val minX: Float,
        override val minY: Float,
        override val maxX: Float,
        override val maxY: Float,
        /** True for the glowing marker pen; false for the two normal pens. */
        val glow: Boolean = false,
    ) : CanvasAction() {
        override fun translated(dx: Float, dy: Float): CanvasAction = copy(
            points = points.map { PointFData(it.x + dx, it.y + dy) },
            minX = minX + dx,
            minY = minY + dy,
            maxX = maxX + dx,
            maxY = maxY + dy,
        )
    }

    @Serializable
    @SerialName("free_erase")
    data class FreeEraseStroke(
        override val id: String,
        val points: List<PointFData>,
        val strokeWidthPx: Float,
        override val minX: Float,
        override val minY: Float,
        override val maxX: Float,
        override val maxY: Float,
    ) : CanvasAction() {
        override fun translated(dx: Float, dy: Float): CanvasAction = copy(
            points = points.map { PointFData(it.x + dx, it.y + dy) },
            minX = minX + dx,
            minY = minY + dy,
            maxX = maxX + dx,
            maxY = maxY + dy,
        )
    }

    /**
     * Legacy glow-text stamp kept so boards saved by v1.5 still load and draw.
     * New boards use the glowing marker pen ([PenStroke.glow]) instead.
     */
    @Serializable
    @SerialName("glow_text")
    data class GlowText(
        override val id: String,
        val lines: List<String>,
        val colorArgb: Int,
        val x: Float,
        val firstBaselineY: Float,
        val textSizePx: Float,
        val lineHeightPx: Float,
        override val minX: Float,
        override val minY: Float,
        override val maxX: Float,
        override val maxY: Float,
    ) : CanvasAction() {
        override fun translated(dx: Float, dy: Float): CanvasAction = copy(
            x = x + dx,
            firstBaselineY = firstBaselineY + dy,
            minX = minX + dx,
            minY = minY + dy,
            maxX = maxX + dx,
            maxY = maxY + dy,
        )
    }
}

/** Persisted snapshot of the whole board. */
@Serializable
data class SavedCanvasState(
    val version: Int = 1,
    val actions: List<CanvasAction> = emptyList(),
    val theme: CanvasTheme = CanvasTheme.WHITE,
    val recentColors: List<Int> = emptyList(),
    /** Colours of the three pens: normal pen 1, normal pen 2, glow marker. */
    val penColors: List<Int> = emptyList(),
    val penWidths: List<Float> = emptyList(),
    val activePen: Int = 0,
)

const val ARGB_BLACK: Int = 0xFF000000.toInt()
const val ARGB_WHITE: Int = 0xFFFFFFFF.toInt()
const val ARGB_RED: Int = 0xFFE53935.toInt()
const val ARGB_GLOW_GREEN: Int = 0xFF00E676.toInt()

/**
 * Smart monochrome ink: pure black on white (and pure white on black) follows
 * the canvas theme, every chromatic colour keeps its exact ARGB value.
 */
fun resolveStrokeColor(stroke: CanvasAction.PenStroke, theme: CanvasTheme): Int {
    if (!stroke.isAdaptiveMonochrome) return stroke.colorArgb
    return if (theme == CanvasTheme.BLACK) ARGB_WHITE else ARGB_BLACK
}

/** True when the colour is the "opposite" monochrome of the current theme. */
fun isAdaptiveMonochromeColor(colorArgb: Int, theme: CanvasTheme): Boolean =
    (theme == CanvasTheme.WHITE && colorArgb == ARGB_BLACK) ||
        (theme == CanvasTheme.BLACK && colorArgb == ARGB_WHITE)

/** Picks a visible ink after a theme switch without touching chromatic colours. */
fun adaptColorToTheme(colorArgb: Int, from: CanvasTheme, to: CanvasTheme): Int {
    if (from == to) return colorArgb
    return when (colorArgb) {
        ARGB_BLACK -> ARGB_WHITE
        ARGB_WHITE -> ARGB_BLACK
        else -> colorArgb
    }
}

/** World-space bounds of a point list expanded by half the stroke width. */
fun boundsForPoints(points: List<PointFData>, strokeWidthPx: Float): FloatArray {
    if (points.isEmpty()) return floatArrayOf(0f, 0f, 0f, 0f)
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (p in points) {
        if (p.x < minX) minX = p.x
        if (p.x > maxX) maxX = p.x
        if (p.y < minY) minY = p.y
        if (p.y > maxY) maxY = p.y
    }
    val pad = strokeWidthPx / 2f + 1f
    return floatArrayOf(minX - pad, minY - pad, maxX + pad, maxY + pad)
}
