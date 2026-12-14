package com.whiteboard.minimal

import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.SavedCanvasState
import com.whiteboard.minimal.data.ToolMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PenSlotsTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun glowStrokeAndThreePenSlotsSurviveSaveAndLoad() {
        val state = SavedCanvasState(
            actions = listOf(
                CanvasAction.PenStroke(
                    id = "glow-1",
                    points = listOf(
                        com.whiteboard.minimal.data.PointFData(10f, 20f),
                        com.whiteboard.minimal.data.PointFData(40f, 60f),
                    ),
                    colorArgb = 0xFF00E676.toInt(),
                    isAdaptiveMonochrome = false,
                    strokeWidthPx = 9f,
                    minX = 5f,
                    minY = 15f,
                    maxX = 45f,
                    maxY = 65f,
                    glow = true,
                ),
            ),
            penColors = listOf(
                0xFF000000.toInt(),
                0xFFE53935.toInt(),
                0xFF00E676.toInt(),
            ),
            penWidths = listOf(1.5f, 6f, 12f),
            activePen = 2,
        )

        val payload = json.encodeToString(SavedCanvasState.serializer(), state)
        val decoded = json.decodeFromString(SavedCanvasState.serializer(), payload)

        assertEquals(state, decoded)
        val stroke = decoded.actions.single() as CanvasAction.PenStroke
        assertTrue(stroke.glow)
        assertEquals(3, decoded.penColors.size)
        assertEquals(3, decoded.penWidths.size)
        assertEquals(2, decoded.activePen)
        assertEquals(12f, decoded.penWidths[2], 0.001f)
    }

    @Test
    fun oldPenStrokeWithoutGlowFlagDecodesAsNormalPen() {
        val legacyJson = """
            {"version":1,"theme":"WHITE","recentColors":[],"penColors":[],
             "penWidths":[],"activePen":0,
             "actions":[{"type":"pen","id":"p1",
               "points":[{"x":1.0,"y":2.0}],
               "colorArgb":-16777216,"isAdaptiveMonochrome":true,
               "strokeWidthPx":3.0,"minX":0.0,"minY":0.0,"maxX":2.0,"maxY":3.0}]}
        """.trimIndent()

        val decoded = json.decodeFromString(SavedCanvasState.serializer(), legacyJson)
        val stroke = decoded.actions.single() as CanvasAction.PenStroke

        assertFalse(stroke.glow)
        assertEquals(3f, stroke.strokeWidthPx, 0.001f)
    }

    @Test
    fun translatedKeepsGlowFlagAndMovesPoints() {
        val stroke = CanvasAction.PenStroke(
            id = "glow-2",
            points = listOf(com.whiteboard.minimal.data.PointFData(10f, 20f)),
            colorArgb = 0xFFFF1744.toInt(),
            isAdaptiveMonochrome = false,
            strokeWidthPx = 6f,
            minX = 5f,
            minY = 15f,
            maxX = 15f,
            maxY = 25f,
            glow = true,
        )

        val moved = stroke.translated(12f, -8f) as CanvasAction.PenStroke

        assertTrue(moved.glow)
        assertEquals(22f, moved.points.single().x, 0.001f)
        assertEquals(12f, moved.points.single().y, 0.001f)
        assertEquals(17f, moved.minX, 0.001f)
        assertEquals(7f, moved.minY, 0.001f)
        assertEquals(27f, moved.maxX, 0.001f)
        assertEquals(17f, moved.maxY, 0.001f)
    }

    @Test
    fun glowPenIsItsOwnToolMode() {
        assertEquals(ToolMode.GLOW_PEN, ToolMode.valueOf("GLOW_PEN"))
    }
}
