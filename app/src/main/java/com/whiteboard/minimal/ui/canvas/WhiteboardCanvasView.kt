package com.whiteboard.minimal.ui.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.OverScroller
import androidx.annotation.VisibleForTesting
import com.whiteboard.minimal.data.ARGB_BLACK
import com.whiteboard.minimal.data.ARGB_WHITE
import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.data.PointFData
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.data.boundsForPoints
import com.whiteboard.minimal.data.isAdaptiveMonochromeColor
import com.whiteboard.minimal.data.resolveStrokeColor
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Ultra low-latency drawing surface.
 *
 * Rendering is a two layer pipeline: finished actions live on a viewport-sized
 * pair of cached viewport tiles; the finger currently down only ever draws one
 * active path on top. That keeps the per-frame cost independent of how many
 * strokes the page contains.
 *
 * Vertical scrolling uses the same bitmap (redrawn for the new viewport) and a
 * two finger drag; one finger always draws immediately, with a short guard
 * window that turns an accidental second finger into a scroll instead of a dot.
 */
class WhiteboardCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class ScrollInfo(
        val scrollOffset: Float,
        val maxScroll: Float,
        val viewportHeight: Int,
        val contentHeight: Float,
    )

    private enum class Gesture { NONE, PEN, FREE_ERASE, LINE_ERASE, GLOW_TEXT }

    // ------------------------------------------------------------------ state

    private var toolMode: ToolMode = ToolMode.PEN
    private var canvasTheme: CanvasTheme = CanvasTheme.WHITE
    private var inkColorArgb: Int = ARGB_BLACK

    private var penWidthPx: Float = 3f * resources.displayMetrics.density
    private var eraserWidthPx: Float = 20f * resources.displayMetrics.density

    private var actions: List<CanvasAction> = emptyList()
    private var renderedActions: List<CanvasAction> = emptyList()
    private var lastBakedActionId: String? = null

    private var contentMaxY: Float = 0f
    private var scrollOffsetY: Float = 0f

    // The committed layer is a pair of viewport-sized tiles covering two
    // screens. Baking a stroke touches one tile (one texture upload), while
    // scrolling shifts tiles and only rasterises the newly exposed one.
    private val tileBitmaps = arrayOfNulls<Bitmap>(TILE_COUNT)
    private val tileCanvases = arrayOfNulls<Canvas>(TILE_COUNT)
    private var tileWidth = 0
    private var tileHeight = 0
    private var cacheTopWorldY = 0f
    private var lastCacheScrollY = 0f

    private var contentDeepestY = 0f

    // -------------------------------------------------------------- callbacks

    var onPenStrokeCommitted: ((CanvasAction.PenStroke) -> Unit)? = null
    var onFreeEraseCommitted: ((CanvasAction.FreeEraseStroke) -> Unit)? = null
    var onLineErased: ((Set<String>) -> Unit)? = null
    var onDrawingChanged: ((Boolean) -> Unit)? = null
    var onScrollChanged: ((ScrollInfo) -> Unit)? = null
    /** Fired when the Glow Text tool registers a tap, in world coordinates. */
    var onGlowTextTap: ((Float, Float) -> Unit)? = null

    // ----------------------------------------------------------------- paints

    private val penPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isDither = true
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        isDither = true
    }

    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        isDither = true
    }

    private val eraseDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    private val glowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.LEFT
    }

    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }

    // -------------------------------------------------------------- gesture

    private var gesture = Gesture.NONE
    private val activePoints = ArrayList<PointFData>(512)
    private val activePath = Path()

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var movedBeforeGuard = false
    private var lastScreenX = 0f
    private var lastScreenY = 0f
    private var lineEraseLastWorldX = 0f
    private var lineEraseLastWorldY = 0f
    private var lineEraseMoved = false
    private val erasedThisGesture = HashSet<String>()

    private var isScrolling = false
    private var lastFocusY = 0f
    private var scrollVelocityTracker: VelocityTracker? = null
    private val scroller = OverScroller(context)

    private val density = resources.displayMetrics.density
    private val guardSlopPx = 12f * density
    private val lineEraseTolerancePx = 3f * density

    // ------------------------------------------------------------- public API

    fun setActions(newActions: List<CanvasAction>) {
        // Reference identity is the only comparison here: the ViewModel always
        // emits a new list for a real change, so a deep equals() over every
        // point on every recomposition is wasted main-thread work.
        if (newActions === renderedActions) return
        val appended = lastBakedActionId != null &&
            newActions.size == renderedActions.size + 1 &&
            newActions.last().id == lastBakedActionId
        actions = newActions
        renderedActions = newActions
        lastBakedActionId = null
        if (appended) {
            extendContentBounds(actions.last().maxY)
        } else {
            recomputeContentBounds()
            renderAllTiles(scrollOffsetY + height / 2f)
        }
        invalidate()
        notifyScrollChanged()
    }

    fun setCanvasTheme(theme: CanvasTheme) {
        if (canvasTheme == theme) return
        canvasTheme = theme
        // Adaptive monochrome strokes change colour together with the page.
        renderAllTiles(scrollOffsetY + height / 2f)
        invalidate()
    }

    fun setToolMode(tool: ToolMode) {
        if (toolMode == tool) return
        toolMode = tool
        if (gesture != Gesture.NONE) cancelActiveGesture()
        invalidate()
    }

    fun setInkColor(argb: Int) {
        inkColorArgb = argb
    }

    fun setPenWidthDp(dp: Float) {
        // Clamp to a hairline at the low end so a "1 dp" pen never renders as
        // a blurred multi-pixel blob on low-density devices.
        val px = (dp * density).coerceAtLeast(1f)
        if (abs(px - penWidthPx) > 0.01f) penWidthPx = px
    }

    fun setEraserWidthDp(dp: Float) {
        val px = dp * density
        if (abs(px - eraserWidthPx) > 0.01f) eraserWidthPx = px
    }

    fun scrollToFraction(fraction: Float) {
        scroller.forceFinished(true)
        val maxScroll = (contentMaxY - height).coerceAtLeast(0f)
        setScrollOffset(fraction.coerceIn(0f, 1f) * maxScroll)
    }

    fun scrollByPixels(delta: Float) {
        scroller.forceFinished(true)
        setScrollOffset(scrollOffsetY + delta)
    }

    @VisibleForTesting
    fun currentScrollOffset(): Float = scrollOffsetY

    // --------------------------------------------------------------- geometry

    private fun recomputeContentBounds() {
        var deepest = 0f
        for (action in actions) {
            if (action.maxY > deepest) deepest = action.maxY
        }
        contentDeepestY = deepest
        applyContentBounds()
    }

    private fun extendContentBounds(actionMaxY: Float) {
        if (actionMaxY > contentDeepestY) {
            contentDeepestY = actionMaxY
            applyContentBounds()
        }
    }

    private fun applyContentBounds() {
        contentMaxY = max(height.toFloat(), contentDeepestY + height)
        contentMaxY = max(contentMaxY, scrollOffsetY + height)
    }

    private fun setScrollOffset(value: Float) {
        val target = value.coerceAtLeast(0f)
        if (abs(target - scrollOffsetY) < 0.01f) {
            notifyScrollChanged()
            return
        }
        scrollOffsetY = target
        // Keep a full viewport of workspace below the current position so the
        // page can always grow downward without hitting a hard bottom.
        contentMaxY = max(contentMaxY, target + height)
        // Scrolling is a pure blit while the cached window still covers the
        // viewport; only crossing its edge re-rasterises the visible strokes.
        ensureCacheCoversViewport()
        invalidate()
        notifyScrollChanged()
    }

    private fun notifyScrollChanged() {
        val viewport = height
        if (viewport <= 0) return
        val content = max(contentMaxY, viewport.toFloat())
        onScrollChanged?.invoke(
            ScrollInfo(
                scrollOffset = scrollOffsetY,
                maxScroll = (content - viewport).coerceAtLeast(0f),
                viewportHeight = viewport,
                contentHeight = content,
            ),
        )
    }

    // ---------------------------------------------------------------- bitmap

    private fun ensureBitmaps(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (width == tileWidth && height == tileHeight && tileBitmaps[0] != null) return
        for (i in 0 until TILE_COUNT) {
            tileBitmaps[i]?.recycle()
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            tileBitmaps[i] = bitmap
            tileCanvases[i] = Canvas(bitmap)
        }
        tileWidth = width
        tileHeight = height
    }

    private fun tileTop(index: Int): Float = cacheTopWorldY + index * tileHeight

    /** True when the tile window already contains the whole visible viewport. */
    private fun cacheCoversViewport(): Boolean {
        if (tileBitmaps[0] == null || tileHeight <= 0) return false
        return scrollOffsetY >= cacheTopWorldY &&
            scrollOffsetY + height <= cacheTopWorldY + tileHeight * TILE_COUNT
    }

    private fun ensureCacheCoversViewport() {
        if (height <= 0 || tileBitmaps[0] == null) return
        var guard = 0
        while (!cacheCoversViewport() && guard++ < TILE_COUNT) {
            val top = cacheTopWorldY
            val bottom = top + tileHeight * TILE_COUNT
            when {
                scrollOffsetY >= top + tileHeight -> shiftTilesDown()
                scrollOffsetY + height <= top -> shiftTilesUp()
                else -> {
                    val lead = if (scrollOffsetY >= lastCacheScrollY) 0.75f else 0.25f
                    renderAllTiles(scrollOffsetY + height * lead)
                    return
                }
            }
        }
        if (!cacheCoversViewport()) renderAllTiles(scrollOffsetY + height / 2f)
    }

    private fun shiftTilesDown() {
        val recycled = tileBitmaps[0]
        tileBitmaps[0] = tileBitmaps[1]
        tileCanvases[0] = tileCanvases[1]
        cacheTopWorldY += tileHeight
        val reused = recycled?.takeIf { it.width == tileWidth && it.height == tileHeight }
        if (reused == null) {
            val bitmap = Bitmap.createBitmap(tileWidth, tileHeight, Bitmap.Config.ARGB_8888)
            tileBitmaps[1] = bitmap
            tileCanvases[1] = Canvas(bitmap)
        } else {
            tileBitmaps[1] = reused
            tileCanvases[1] = Canvas(reused)
        }
        renderTile(1)
        lastCacheScrollY = scrollOffsetY
    }

    private fun shiftTilesUp() {
        val recycled = tileBitmaps[1]
        tileBitmaps[1] = tileBitmaps[0]
        tileCanvases[1] = tileCanvases[0]
        cacheTopWorldY = (cacheTopWorldY - tileHeight).coerceAtLeast(0f)
        val reused = recycled?.takeIf { it.width == tileWidth && it.height == tileHeight }
        if (reused == null) {
            val bitmap = Bitmap.createBitmap(tileWidth, tileHeight, Bitmap.Config.ARGB_8888)
            tileBitmaps[0] = bitmap
            tileCanvases[0] = Canvas(bitmap)
        } else {
            tileBitmaps[0] = reused
            tileCanvases[0] = Canvas(reused)
        }
        renderTile(0)
        lastCacheScrollY = scrollOffsetY
    }

    private fun renderAllTiles(centerWorldY: Float) {
        if (tileHeight <= 0) return
        cacheTopWorldY = (centerWorldY - tileHeight).coerceAtLeast(0f)
        lastCacheScrollY = scrollOffsetY
        for (i in 0 until TILE_COUNT) renderTile(i)
    }

    private fun renderTile(index: Int) {
        val canvas = tileCanvases[index] ?: return
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (actions.isEmpty()) return
        val top = tileTop(index)
        val bottom = top + tileHeight
        canvas.save()
        canvas.translate(0f, -top)
        for (action in actions) {
            if (action.maxY < top || action.minY > bottom) continue
            drawAction(canvas, action)
        }
        canvas.restore()
    }

    private fun drawAction(canvas: Canvas, action: CanvasAction) {
        when (action) {
            is CanvasAction.PenStroke -> drawPenStroke(canvas, action)
            is CanvasAction.FreeEraseStroke -> drawFreeEraseStroke(canvas, action)
            is CanvasAction.GlowText -> drawGlowText(canvas, action)
        }
    }

    private fun redrawCommittedBitmap() {
        renderAllTiles(scrollOffsetY + height / 2f)
    }

    private fun drawPenStroke(canvas: Canvas, stroke: CanvasAction.PenStroke) {
        val points = stroke.points
        if (points.isEmpty()) return
        val color = resolveStrokeColor(stroke, canvasTheme)
        if (points.size == 1) {
            dotPaint.color = color
            canvas.drawCircle(points[0].x, points[0].y, stroke.strokeWidthPx / 2f, dotPaint)
            return
        }
        penPaint.color = color
        penPaint.strokeWidth = stroke.strokeWidthPx
        canvas.drawPath(buildStrokePath(points), penPaint)
    }

    private fun buildStrokePath(points: List<PointFData>): Path {
        val path = Path()
        val first = points[0]
        path.moveTo(first.x, first.y)
        if (points.size == 1) return path
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            path.quadTo(prev.x, prev.y, (prev.x + curr.x) / 2f, (prev.y + curr.y) / 2f)
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
        return path
    }

    private fun drawFreeEraseStroke(canvas: Canvas, stroke: CanvasAction.FreeEraseStroke) {
        val points = stroke.points
        if (points.isEmpty()) return
        erasePaint.strokeWidth = stroke.strokeWidthPx
        if (points.size == 1) {
            canvas.drawCircle(points[0].x, points[0].y, stroke.strokeWidthPx / 2f, eraseDotPaint)
            return
        }
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            canvas.drawLine(a.x, a.y, b.x, b.y, erasePaint)
        }
    }

    /**
     * Glow text is drawn as a stack of blurred copies of the text itself. The
     * tile bitmaps are software canvases, so [Paint.setShadowLayer] gives a
     * real gaussian halo without an extra bitmap pass.
     */
    private fun drawGlowText(canvas: Canvas, text: CanvasAction.GlowText) {
        if (text.lines.isEmpty()) return
        val paint = glowTextPaint
        paint.textSize = text.textSizePx
        paint.color = text.colorArgb
        for (i in text.lines.indices) {
            val y = text.firstBaselineY + i * text.lineHeightPx
            paint.setShadowLayer(text.textSizePx * 0.34f, 0f, 0f, text.colorArgb)
            canvas.drawText(text.lines[i], text.x, y, paint)
            paint.setShadowLayer(text.textSizePx * 0.16f, 0f, 0f, text.colorArgb)
            canvas.drawText(text.lines[i], text.x, y, paint)
            paint.clearShadowLayer()
            canvas.drawText(text.lines[i], text.x, y, paint)
        }
        paint.clearShadowLayer()
    }

    /**
     * Creates, wraps and bakes a glow text stamp at a world-space point. Called
     * from the screen once the user confirms the text dialog; the returned
     * action goes straight into the ViewModel.
     */
    fun createGlowText(
        rawText: String,
        colorArgb: Int,
        worldX: Float,
        worldY: Float,
    ): CanvasAction.GlowText? {
        val clean = rawText.trim()
        if (clean.isEmpty() || width <= 0) return null
        val margin = GLOW_TEXT_MARGIN_DP * density
        val textSizePx = GLOW_TEXT_SIZE_DP * density
        val left = worldX.coerceIn(margin, (width - margin).coerceAtLeast(margin))
        val available = (width - margin - left).coerceAtLeast(textSizePx * 3f)
        val paint = glowTextPaint
        paint.textSize = textSizePx
        val lines = wrapText(clean, paint, available)
        if (lines.isEmpty()) return null

        val lineHeight = textSizePx * 1.25f
        val firstBaseline = worldY + textSizePx
        var widest = 0f
        for (line in lines) widest = max(widest, paint.measureText(line))
        val pad = textSizePx * 0.6f
        val metrics = paint.fontMetrics
        val action = CanvasAction.GlowText(
            id = UUID.randomUUID().toString(),
            lines = lines,
            colorArgb = colorArgb,
            x = left,
            firstBaselineY = firstBaseline,
            textSizePx = textSizePx,
            lineHeightPx = lineHeight,
            minX = left - pad,
            minY = firstBaseline + metrics.ascent - pad,
            maxX = left + widest + pad,
            maxY = firstBaseline + (lines.size - 1) * lineHeight + metrics.descent + pad,
        )
        bakeAction(action)
        lastBakedActionId = action.id
        invalidate()
        return action
    }

    /** Greedy word-wrap that also hard-breaks words longer than the width. */
    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val lines = ArrayList<String>()
        val widthArray = FloatArray(1)
        for (paragraph in text.split('\n')) {
            if (paragraph.isBlank()) {
                lines.add("")
                continue
            }
            var start = 0
            while (start < paragraph.length) {
                var count = paint.breakText(paragraph, start, paragraph.length, true, maxWidth, widthArray)
                if (count <= 0) count = 1
                var end = start + count
                if (end < paragraph.length) {
                    val space = paragraph.lastIndexOf(' ', end - 1)
                    if (space > start) end = space
                }
                val line = paragraph.substring(start, end).trimEnd()
                if (line.isNotEmpty()) lines.add(line)
                start = end
                while (start < paragraph.length && paragraph[start] == ' ') start++
            }
        }
        return lines
    }

    private fun bakePenStroke(stroke: CanvasAction.PenStroke) {
        bakeAction(stroke)
    }

    private fun bakeAction(action: CanvasAction) {
        for (i in 0 until TILE_COUNT) {
            val canvas = tileCanvases[i] ?: continue
            val top = tileTop(i)
            if (action.maxY < top || action.minY > top + tileHeight) continue
            canvas.save()
            canvas.translate(0f, -top)
            drawAction(canvas, action)
            canvas.restore()
        }
    }

    // ------------------------------------------------------------------ draw

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(if (canvasTheme == CanvasTheme.BLACK) Color.BLACK else Color.WHITE)
        ensureCacheCoversViewport()
        for (i in 0 until TILE_COUNT) {
            val bitmap = tileBitmaps[i] ?: continue
            canvas.drawBitmap(bitmap, 0f, tileTop(i) - scrollOffsetY, bitmapPaint)
        }

        when (gesture) {
            Gesture.PEN -> drawActivePen(canvas)
            Gesture.FREE_ERASE -> drawEraserCursor(canvas, eraserWidthPx / 2f, subtleContrastColor())
            Gesture.LINE_ERASE -> drawEraserCursor(canvas, 14f * density, lineEraseCursorColor())
            Gesture.GLOW_TEXT, Gesture.NONE -> Unit
        }
    }

    private fun drawActivePen(canvas: Canvas) {
        if (activePoints.isEmpty()) return
        val color = if (isAdaptiveMonochromeColor(inkColorArgb, canvasTheme)) {
            if (canvasTheme == CanvasTheme.BLACK) ARGB_WHITE else ARGB_BLACK
        } else {
            inkColorArgb
        }
        canvas.save()
        canvas.translate(0f, -scrollOffsetY)
        if (activePoints.size == 1) {
            dotPaint.color = color
            canvas.drawCircle(activePoints[0].x, activePoints[0].y, penWidthPx / 2f, dotPaint)
        } else {
            penPaint.color = color
            penPaint.strokeWidth = penWidthPx
            canvas.drawPath(activePath, penPaint)
        }
        canvas.restore()
    }

    private fun drawEraserCursor(canvas: Canvas, radius: Float, color: Int) {
        cursorPaint.color = color
        canvas.drawCircle(lastScreenX, lastScreenY, radius, cursorPaint)
    }

    private fun subtleContrastColor(): Int =
        if (canvasTheme == CanvasTheme.BLACK) 0x66FFFFFF else 0x66000000

    private fun lineEraseCursorColor(): Int =
        if (canvasTheme == CanvasTheme.BLACK) 0x77FF8A80.toInt() else 0x77D32F2F.toInt()

    // ----------------------------------------------------------------- touch

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                scroller.forceFinished(true)
                isScrolling = false
                scrollVelocityTracker?.recycle()
                scrollVelocityTracker = null
                downX = event.x
                downY = event.y
                downTimeMs = event.eventTime
                movedBeforeGuard = false
                lastScreenX = event.x
                lastScreenY = event.y
                activePointerId = event.getPointerId(0)
                beginGesture(event.x, event.y)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                val canEnterScroll = !isScrolling &&
                    gesture != Gesture.NONE &&
                    event.pointerCount == 2 &&
                    event.eventTime - downTimeMs <= MULTI_TOUCH_GUARD_MS &&
                    !movedBeforeGuard &&
                    hypot(event.getX(0) - downX, event.getY(0) - downY) <= guardSlopPx
                if (canEnterScroll) {
                    cancelActiveGesture()
                    startScroll(event)
                } else if (isScrolling && event.pointerCount > 2) {
                    lastFocusY = averageFocusY(event)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isScrolling) {
                    updateScroll(event)
                } else if (gesture != Gesture.NONE) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) {
                        if (!movedBeforeGuard) {
                            val dx = event.getX(idx) - downX
                            val dy = event.getY(idx) - downY
                            if (hypot(dx, dy) > guardSlopPx) {
                                movedBeforeGuard = true
                            }
                        }
                        moveGesture(event, idx)
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (isScrolling) {
                    lastFocusY = averageFocusYExcluding(event, event.actionIndex)
                } else if (gesture != Gesture.NONE &&
                    event.getPointerId(event.actionIndex) == activePointerId
                ) {
                    // The drawing finger left while another finger is still
                    // down: finish the stroke at that finger instead of
                    // jumping to the remaining pointer.
                    finishGestureAt(event.getX(event.actionIndex), event.getY(event.actionIndex))
                }
            }

            MotionEvent.ACTION_UP -> {
                if (isScrolling) {
                    finishScroll(event)
                } else {
                    endGesture(event)
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                scrollVelocityTracker?.recycle()
                scrollVelocityTracker = null
                isScrolling = false
                scroller.forceFinished(true)
                cancelActiveGesture()
            }
        }
        return true
    }

    private fun beginGesture(x: Float, y: Float) {
        gesture = when (toolMode) {
            ToolMode.PEN -> Gesture.PEN
            ToolMode.FREE_ERASER -> Gesture.FREE_ERASE
            ToolMode.LINE_ERASER -> Gesture.LINE_ERASE
            ToolMode.GLOW_TEXT -> Gesture.GLOW_TEXT
        }
        activePoints.clear()
        activePath.reset()
        lastScreenX = x
        lastScreenY = y
        erasedThisGesture.clear()

        val worldY = y + scrollOffsetY
        when (gesture) {
            Gesture.PEN -> {
                activePoints.add(PointFData(x, worldY))
                activePath.moveTo(x, worldY)
            }

            Gesture.FREE_ERASE -> {
                activePoints.add(PointFData(x, worldY))
                eraseDotOnBitmap(x, worldY)
            }

            Gesture.LINE_ERASE -> {
                lineEraseLastWorldX = x
                lineEraseLastWorldY = worldY
                lineEraseMoved = false
            }

            Gesture.GLOW_TEXT, Gesture.NONE -> Unit
        }
        onDrawingChanged?.invoke(true)
        invalidate()
    }

    private fun moveGesture(event: MotionEvent, pointerIndex: Int) {
        lastScreenX = event.getX(pointerIndex)
        lastScreenY = event.getY(pointerIndex)
        when (gesture) {
            Gesture.PEN -> {
                for (i in 0 until event.historySize) {
                    addPenPoint(event.getHistoricalX(pointerIndex, i), event.getHistoricalY(pointerIndex, i))
                }
                addPenPoint(event.getX(pointerIndex), event.getY(pointerIndex))
                invalidate()
            }

            Gesture.FREE_ERASE -> {
                for (i in 0 until event.historySize) {
                    eraseTo(event.getHistoricalX(pointerIndex, i), event.getHistoricalY(pointerIndex, i))
                }
                eraseTo(event.getX(pointerIndex), event.getY(pointerIndex))
                invalidate()
            }

            Gesture.LINE_ERASE -> {
                for (i in 0 until event.historySize) {
                    lineEraseTo(
                        event.getHistoricalX(pointerIndex, i),
                        event.getHistoricalY(pointerIndex, i),
                    )
                }
                lineEraseTo(event.getX(pointerIndex), event.getY(pointerIndex))
                invalidate()
            }

            Gesture.GLOW_TEXT, Gesture.NONE -> Unit
        }
    }

    private fun addPenPoint(screenX: Float, screenY: Float) {
        val worldY = screenY + scrollOffsetY
        val last = activePoints.last()
        if (abs(screenX - last.x) < 0.35f && abs(worldY - last.y) < 0.35f) return
        // Quadratic smoothing through the midpoint of the previous and new point.
        activePath.quadTo(last.x, last.y, (last.x + screenX) / 2f, (last.y + worldY) / 2f)
        activePoints.add(PointFData(screenX, worldY))
    }

    private fun eraseDotOnBitmap(worldX: Float, worldY: Float) {
        for (i in 0 until TILE_COUNT) {
            val canvas = tileCanvases[i] ?: continue
            canvas.save()
            canvas.translate(0f, -tileTop(i))
            canvas.drawCircle(worldX, worldY, eraserWidthPx / 2f, eraseDotPaint)
            canvas.restore()
        }
    }

    private fun eraseTo(screenX: Float, screenY: Float) {
        val worldY = screenY + scrollOffsetY
        val last = activePoints.last()
        for (i in 0 until TILE_COUNT) {
            val canvas = tileCanvases[i] ?: continue
            canvas.save()
            canvas.translate(0f, -tileTop(i))
            erasePaint.strokeWidth = eraserWidthPx
            canvas.drawLine(last.x, last.y, screenX, worldY, erasePaint)
            canvas.restore()
        }
        activePoints.add(PointFData(screenX, worldY))
    }

    private fun lineEraseTo(screenX: Float, screenY: Float) {
        val worldY = screenY + scrollOffsetY
        lineEraseSegment(lineEraseLastWorldX, lineEraseLastWorldY, screenX, worldY)
        lineEraseLastWorldX = screenX
        lineEraseLastWorldY = worldY
        lineEraseMoved = true
    }

    private fun lineEraseSegment(x1: Float, y1: Float, x2: Float, y2: Float) {
        if (actions.isEmpty()) return
        var hitIds: MutableSet<String>? = null
        for (action in actions) {
            if (action.id in erasedThisGesture) continue
            val hit = when (action) {
                is CanvasAction.PenStroke -> if (x1 == x2 && y1 == y2) {
                    StrokeHitTester.strokeHitByPoint(action, x1, y1, lineEraseTolerancePx)
                } else {
                    StrokeHitTester.strokeHitBySegment(action, x1, y1, x2, y2, lineEraseTolerancePx)
                }
                is CanvasAction.GlowText -> segmentTouchesRect(
                    x1, y1, x2, y2,
                    action.minX, action.minY, action.maxX, action.maxY,
                    lineEraseTolerancePx,
                )
                is CanvasAction.FreeEraseStroke -> false
            }
            if (hit) {
                val ids = hitIds ?: HashSet<String>()
                hitIds = ids
                ids.add(action.id)
            }
        }
        val ids = hitIds ?: return
        erasedThisGesture.addAll(ids)
        onLineErased?.invoke(ids)
    }

    private fun segmentTouchesRect(
        x1: Float, y1: Float, x2: Float, y2: Float,
        left: Float, top: Float, right: Float, bottom: Float,
        tolerance: Float,
    ): Boolean {
        val l = left - tolerance
        val t = top - tolerance
        val r = right + tolerance
        val b = bottom + tolerance
        if (x1 in l..r && y1 in t..b) return true
        if (x2 in l..r && y2 in t..b) return true
        return segmentsIntersect(x1, y1, x2, y2, l, t, r, t) ||
            segmentsIntersect(x1, y1, x2, y2, r, t, r, b) ||
            segmentsIntersect(x1, y1, x2, y2, r, b, l, b) ||
            segmentsIntersect(x1, y1, x2, y2, l, b, l, t)
    }

    private fun segmentsIntersect(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float,
    ): Boolean {
        val d1 = cross(cx, cy, dx, dy, ax, ay)
        val d2 = cross(cx, cy, dx, dy, bx, by)
        val d3 = cross(ax, ay, bx, by, cx, cy)
        val d4 = cross(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun cross(
        ax: Float, ay: Float, bx: Float, by: Float,
        px: Float, py: Float,
    ): Float = (bx - ax) * (py - ay) - (by - ay) * (px - ax)

    private fun endGesture(event: MotionEvent) {
        finishGestureAt(event.x, event.y)
    }

    private fun finishGestureAt(screenX: Float, screenY: Float) {
        lastScreenX = screenX
        lastScreenY = screenY
        when (gesture) {
            Gesture.PEN -> {
                addPenPoint(screenX, screenY)
                finishPenStroke()
            }
            Gesture.FREE_ERASE -> finishFreeErase(screenX, screenY)
            Gesture.LINE_ERASE -> {
                // A tap (no drag) erases the stroke under the finger on release.
                if (!lineEraseMoved) {
                    lineEraseSegment(
                        lineEraseLastWorldX,
                        lineEraseLastWorldY,
                        lineEraseLastWorldX,
                        lineEraseLastWorldY,
                    )
                }
            }
            Gesture.GLOW_TEXT -> onGlowTextTap?.invoke(screenX, screenY + scrollOffsetY)
            Gesture.NONE -> Unit
        }
        gesture = Gesture.NONE
        activePoints.clear()
        activePath.reset()
        erasedThisGesture.clear()
        onDrawingChanged?.invoke(false)
        invalidate()
    }

    private fun finishPenStroke() {
        if (activePoints.isEmpty()) return
        val points = ArrayList(activePoints)
        val width = penWidthPx
        val bounds = boundsForPoints(points, width)
        val stroke = CanvasAction.PenStroke(
            id = UUID.randomUUID().toString(),
            points = points,
            colorArgb = inkColorArgb,
            isAdaptiveMonochrome = isAdaptiveMonochromeColor(inkColorArgb, canvasTheme),
            strokeWidthPx = width,
            minX = bounds[0],
            minY = bounds[1],
            maxX = bounds[2],
            maxY = bounds[3],
        )
        bakePenStroke(stroke)
        lastBakedActionId = stroke.id
        onPenStrokeCommitted?.invoke(stroke)
    }

    private fun finishFreeErase(screenX: Float, screenY: Float) {
        val worldY = screenY + scrollOffsetY
        val last = activePoints.lastOrNull()
        if (last != null && (abs(last.x - screenX) > 0.01f || abs(last.y - worldY) > 0.01f)) {
            eraseTo(screenX, screenY)
        }
        if (activePoints.isEmpty()) return
        val points = ArrayList(activePoints)
        val bounds = boundsForPoints(points, eraserWidthPx)
        val action = CanvasAction.FreeEraseStroke(
            id = UUID.randomUUID().toString(),
            points = points,
            strokeWidthPx = eraserWidthPx,
            minX = bounds[0],
            minY = bounds[1],
            maxX = bounds[2],
            maxY = bounds[3],
        )
        lastBakedActionId = action.id
        onFreeEraseCommitted?.invoke(action)
    }

    private fun cancelActiveGesture() {
        val wasFreeErase = gesture == Gesture.FREE_ERASE
        gesture = Gesture.NONE
        activePoints.clear()
        activePath.reset()
        erasedThisGesture.clear()
        if (wasFreeErase) redrawCommittedBitmap()
        isScrolling = false
        onDrawingChanged?.invoke(false)
        invalidate()
    }

    // ---------------------------------------------------------------- scroll

    private fun startScroll(event: MotionEvent) {
        isScrolling = true
        lastFocusY = averageFocusY(event)
        scrollVelocityTracker?.recycle()
        scrollVelocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
        onDrawingChanged?.invoke(false)
    }

    private fun updateScroll(event: MotionEvent) {
        val focus = averageFocusY(event)
        val dy = focus - lastFocusY
        lastFocusY = focus
        scrollVelocityTracker?.addMovement(event)
        if (dy != 0f) setScrollOffset(scrollOffsetY - dy)
    }

    private fun finishScroll(event: MotionEvent) {
        val tracker = scrollVelocityTracker
        var velocityY = 0f
        if (tracker != null) {
            tracker.addMovement(event)
            tracker.computeCurrentVelocity(1000, 8000f)
            velocityY = tracker.yVelocity
            tracker.recycle()
        }
        scrollVelocityTracker = null
        isScrolling = false
        if (abs(velocityY) > 80f) {
            scroller.fling(
                0,
                scrollOffsetY.toInt(),
                0,
                (-velocityY).toInt(),
                0,
                0,
                0,
                Int.MAX_VALUE / 2,
            )
            postInvalidateOnAnimation()
        }
        onDrawingChanged?.invoke(false)
    }

    private fun averageFocusY(event: MotionEvent): Float {
        if (event.pointerCount == 0) return 0f
        var sum = 0f
        for (i in 0 until event.pointerCount) sum += event.getY(i)
        return sum / event.pointerCount
    }

    private fun averageFocusYExcluding(event: MotionEvent, excludedIndex: Int): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == excludedIndex) continue
            sum += event.getY(i)
            count++
        }
        return if (count == 0) 0f else sum / count
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            setScrollOffset(scroller.currY.toFloat())
            postInvalidateOnAnimation()
        }
    }

    // ------------------------------------------------------------- lifecycle

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        ensureBitmaps(w, h)
        applyContentBounds()
        redrawCommittedBitmap()
        notifyScrollChanged()
    }

    override fun onDetachedFromWindow() {
        scroller.forceFinished(true)
        scrollVelocityTracker?.recycle()
        scrollVelocityTracker = null
        for (i in 0 until TILE_COUNT) {
            tileBitmaps[i]?.recycle()
            tileBitmaps[i] = null
            tileCanvases[i] = null
        }
        super.onDetachedFromWindow()
    }

    private companion object {
        const val MULTI_TOUCH_GUARD_MS = 80L
        const val TILE_COUNT = 2
        const val GLOW_TEXT_SIZE_DP = 40f
        const val GLOW_TEXT_MARGIN_DP = 20f
    }
}
