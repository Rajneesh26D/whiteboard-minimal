package com.whiteboard.minimal

import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.SavedCanvasState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlowTextActionTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun glowTextSurvivesSaveAndLoad() {
        val state = SavedCanvasState(
            actions = listOf(
                CanvasAction.GlowText(
                    id = "glow-1",
                    lines = listOf("Hello", "world"),
                    colorArgb = 0xFFFF1744.toInt(),
                    x = 24f,
                    firstBaselineY = 120f,
                    textSizePx = 40f,
                    lineHeightPx = 50f,
                    minX = 10f,
                    minY = 80f,
                    maxX = 200f,
                    maxY = 170f,
                ),
            ),
            penColors = listOf(0xFF000000.toInt(), 0xFFE53935.toInt()),
            penWidths = listOf(1.5f, 6f),
            activePen = 1,
        )

        val payload = json.encodeToString(SavedCanvasState.serializer(), state)
        val decoded = json.decodeFromString(SavedCanvasState.serializer(), payload)

        assertEquals(state, decoded)
        val text = decoded.actions.single() as CanvasAction.GlowText
        assertEquals(listOf("Hello", "world"), text.lines)
        assertEquals(1, decoded.activePen)
        assertEquals(6f, decoded.penWidths[1])
    }

    @Test
    fun translatedMovesTextAndItsBounds() {
        val text = CanvasAction.GlowText(
            id = "glow-2",
            lines = listOf("Move me"),
            colorArgb = 0xFF00E676.toInt(),
            x = 10f,
            firstBaselineY = 50f,
            textSizePx = 40f,
            lineHeightPx = 50f,
            minX = 0f,
            minY = 10f,
            maxX = 160f,
            maxY = 90f,
        )

        val moved = text.translated(12f, -8f) as CanvasAction.GlowText

        assertEquals(22f, moved.x)
        assertEquals(42f, moved.firstBaselineY)
        assertEquals(12f, moved.minX)
        assertEquals(2f, moved.minY)
        assertEquals(172f, moved.maxX)
        assertEquals(82f, moved.maxY)
    }

    @Test
    fun oldSaveWithoutPenSlotsDecodesWithEmptySlots() {
        val oldJson = """{"version":1,"theme":"WHITE","actions":[],"recentColors":[]}"""
        val decoded = json.decodeFromString(SavedCanvasState.serializer(), oldJson)

        assertTrue(decoded.penColors.isEmpty())
        assertTrue(decoded.penWidths.isEmpty())
        assertEquals(0, decoded.activePen)
    }
}
