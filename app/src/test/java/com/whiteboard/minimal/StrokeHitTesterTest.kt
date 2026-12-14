package com.whiteboard.minimal

import com.whiteboard.minimal.data.ARGB_BLACK
import com.whiteboard.minimal.data.ARGB_WHITE
import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.CanvasTheme
import com.whiteboard.minimal.data.PointFData
import com.whiteboard.minimal.data.SavedCanvasState
import com.whiteboard.minimal.data.ToolMode
import com.whiteboard.minimal.data.adaptColorToTheme
import com.whiteboard.minimal.data.boundsForPoints
import com.whiteboard.minimal.data.resolveStrokeColor
import com.whiteboard.minimal.ui.canvas.StrokeHitTester
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeHitTesterTest {

    private fun penStroke(
        points: List<PointFData>,
        width: Float = 10f,
        color: Int = ARGB_BLACK,
        adaptive: Boolean = true,
    ): CanvasAction.PenStroke {
        val bounds = boundsForPoints(points, width)
        return CanvasAction.PenStroke(
            id = "stroke",
            points = points,
            colorArgb = color,
            isAdaptiveMonochrome = adaptive,
            strokeWidthPx = width,
            minX = bounds[0],
            minY = bounds[1],
            maxX = bounds[2],
            maxY = bounds[3],
        )
    }

    @Test
    fun pointToSegmentDistance_isPerpendicularDistance() {
        assertEquals(
            25f,
            StrokeHitTester.distanceToSegmentSquared(5f, 5f, 0f, 0f, 10f, 0f),
            0.001f,
        )
    }

    @Test
    fun pointToSegmentDistance_clampsToEndpoint() {
        assertEquals(
            25f,
            StrokeHitTester.distanceToSegmentSquared(-5f, 0f, 0f, 0f, 10f, 0f),
            0.001f,
        )
    }

    @Test
    fun pointToSegmentDistance_handlesDegenerateSegment() {
        assertEquals(
            25f,
            StrokeHitTester.distanceToSegmentSquared(3f, 4f, 0f, 0f, 0f, 0f),
            0.001f,
        )
    }

    @Test
    fun segmentDistance_detectsCrossing() {
        assertEquals(
            0f,
            StrokeHitTester.segmentDistanceSquared(0f, 0f, 10f, 10f, 10f, 0f, 0f, 10f),
            0.001f,
        )
    }

    @Test
    fun segmentsIntersect_parallelSegmentsDoNotCross() {
        assertFalse(StrokeHitTester.segmentsIntersect(0f, 0f, 10f, 0f, 0f, 5f, 10f, 5f))
        assertTrue(StrokeHitTester.segmentsIntersect(0f, 0f, 10f, 0f, 0f, 0f, 10f, 0f))
        assertTrue(StrokeHitTester.segmentsIntersect(0f, 0f, 10f, 0f, 5f, -5f, 5f, 5f))
    }

    @Test
    fun strokeHitBySegment_detectsFastSwipeAcrossStroke() {
        val horizontal = penStroke(listOf(PointFData(0f, 100f), PointFData(200f, 100f)), width = 8f)
        assertTrue(StrokeHitTester.strokeHitBySegment(horizontal, 100f, 0f, 100f, 250f))
    }

    @Test
    fun strokeHitBySegment_missesFarAwayStroke() {
        val horizontal = penStroke(listOf(PointFData(0f, 100f), PointFData(200f, 100f)), width = 8f)
        assertFalse(StrokeHitTester.strokeHitBySegment(horizontal, 100f, 0f, 100f, 50f))
    }

    @Test
    fun strokeHitBySegment_usesStrokeWidthAndTolerance() {
        val horizontal = penStroke(listOf(PointFData(0f, 100f), PointFData(200f, 100f)), width = 10f)
        // 7px away: stroke half-width 5 + tolerance 3 = 8 reachable.
        assertTrue(StrokeHitTester.strokeHitBySegment(horizontal, 60f, 0f, 60f, 93f, extraRadiusPx = 3f))
        // 10px away: outside 8px reach.
        assertFalse(StrokeHitTester.strokeHitBySegment(horizontal, 60f, 0f, 60f, 90f, extraRadiusPx = 3f))
    }

    @Test
    fun strokeHitByPoint_handlesSinglePointStroke() {
        val dot = penStroke(listOf(PointFData(50f, 50f)), width = 12f)
        assertTrue(StrokeHitTester.strokeHitByPoint(dot, 54f, 52f))
        assertFalse(StrokeHitTester.strokeHitByPoint(dot, 80f, 80f))
    }

    @Test
    fun strokeHitByPoint_hitsPolylineCorner() {
        val polyline = penStroke(
            listOf(PointFData(0f, 0f), PointFData(100f, 0f), PointFData(100f, 100f)),
            width = 6f,
        )
        assertTrue(StrokeHitTester.strokeHitByPoint(polyline, 100f, 50f))
    }

    @Test
    fun adaptiveMonochrome_rendersOppositeOnTheme() {
        val blackStroke = penStroke(
            listOf(PointFData(0f, 0f), PointFData(10f, 0f)),
            color = ARGB_BLACK,
            adaptive = true,
        )
        assertEquals(ARGB_BLACK, resolveStrokeColor(blackStroke, CanvasTheme.WHITE))
        assertEquals(ARGB_WHITE, resolveStrokeColor(blackStroke, CanvasTheme.BLACK))

        val whiteStroke = penStroke(
            listOf(PointFData(0f, 0f), PointFData(10f, 0f)),
            color = ARGB_WHITE,
            adaptive = true,
        )
        assertEquals(ARGB_WHITE, resolveStrokeColor(whiteStroke, CanvasTheme.BLACK))
        assertEquals(ARGB_BLACK, resolveStrokeColor(whiteStroke, CanvasTheme.WHITE))
    }

    @Test
    fun chromaticStroke_isNeverInverted() {
        val red = 0xFFFF0000.toInt()
        val redStroke = penStroke(
            listOf(PointFData(0f, 0f), PointFData(10f, 0f)),
            color = red,
            adaptive = false,
        )
        assertEquals(red, resolveStrokeColor(redStroke, CanvasTheme.WHITE))
        assertEquals(red, resolveStrokeColor(redStroke, CanvasTheme.BLACK))
    }

    @Test
    fun themeSwitch_adaptsMonochromeSelectionOnly() {
        assertEquals(ARGB_WHITE, adaptColorToTheme(ARGB_BLACK, CanvasTheme.WHITE, CanvasTheme.BLACK))
        assertEquals(ARGB_BLACK, adaptColorToTheme(ARGB_WHITE, CanvasTheme.BLACK, CanvasTheme.WHITE))
        val blue = 0xFF007AFF.toInt()
        assertEquals(blue, adaptColorToTheme(blue, CanvasTheme.WHITE, CanvasTheme.BLACK))
    }

    @Test
    fun savedState_roundTripsThroughJson() {
        val json = Json { encodeDefaults = true }
        val pen = penStroke(listOf(PointFData(10f, 20f), PointFData(30f, 40f)), width = 6f)
        val erasePoints = listOf(PointFData(1f, 2f), PointFData(5f, 6f))
        val eraseBounds = boundsForPoints(erasePoints, 20f)
        val erase = CanvasAction.FreeEraseStroke(
            id = "erase",
            points = erasePoints,
            strokeWidthPx = 20f,
            minX = eraseBounds[0],
            minY = eraseBounds[1],
            maxX = eraseBounds[2],
            maxY = eraseBounds[3],
        )
        val saved = SavedCanvasState(
            actions = listOf(pen, erase),
            theme = CanvasTheme.BLACK,
            recentColors = listOf(ARGB_WHITE, 0xFFFF0000.toInt()),
        )
        val encoded = json.encodeToString(SavedCanvasState.serializer(), saved)
        val decoded = json.decodeFromString(SavedCanvasState.serializer(), encoded)
        assertEquals(saved, decoded)
    }

    @Test
    fun toolModes_areStable() {
        assertEquals(4, ToolMode.entries.size)
        assertEquals(ToolMode.PEN, ToolMode.valueOf("PEN"))
        assertEquals(ToolMode.GLOW_TEXT, ToolMode.valueOf("GLOW_TEXT"))
    }
}
