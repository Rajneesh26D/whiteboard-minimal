package com.whiteboard.minimal.ui.canvas

import com.whiteboard.minimal.data.CanvasAction
import com.whiteboard.minimal.data.PointFData
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin hit-testing math for the whole-stroke Line Eraser.
 *
 * Every test starts with a cheap bounding-box rejection; only strokes that
 * might be touched pay for the exact point-to-segment maths. Everything here
 * is allocation free and runs directly inside the touch handler.
 */
object StrokeHitTester {

    /**
     * Squared distance from point (px, py) to segment (ax, ay) -> (bx, by).
     * Squared distances avoid a square root on every candidate segment.
     */
    fun distanceToSegmentSquared(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        if (dx == 0f && dy == 0f) {
            val ex = px - ax
            val ey = py - ay
            return ex * ex + ey * ey
        }
        var t = ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)
        t = t.coerceIn(0f, 1f)
        val cx = ax + t * dx
        val cy = ay + t * dy
        val ex = px - cx
        val ey = py - cy
        return ex * ex + ey * ey
    }

    /** Whole-stroke test against a single touch point. */
    fun strokeHitByPoint(
        stroke: CanvasAction.PenStroke,
        x: Float,
        y: Float,
        extraRadiusPx: Float = 0f,
    ): Boolean {
        val radius = stroke.strokeWidthPx / 2f + extraRadiusPx
        if (!boundingBoxMayHit(stroke, x, y, x, y, radius)) return false
        return pointsHit(stroke.points, x, y, x, y, radius * radius)
    }

    /**
     * Whole-stroke test against the touch segment (x1, y1) -> (x2, y2). This is
     * what makes fast swipes delete every stroke they cross instead of only
     * strokes under sampled touch points.
     */
    fun strokeHitBySegment(
        stroke: CanvasAction.PenStroke,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        extraRadiusPx: Float = 0f,
    ): Boolean {
        val radius = stroke.strokeWidthPx / 2f + extraRadiusPx
        if (!boundingBoxMayHit(stroke, x1, y1, x2, y2, radius)) return false
        return pointsHit(stroke.points, x1, y1, x2, y2, radius * radius)
    }

    /**
     * Touch-segment vs stroke-segment distance. A stroke is a polyline; a
     * single-point stroke is treated as a dot.
     */
    private fun pointsHit(
        points: List<PointFData>,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        radiusSquared: Float,
    ): Boolean {
        if (points.isEmpty()) return false
        if (points.size == 1) {
            val p = points[0]
            return distanceToSegmentSquared(p.x, p.y, x1, y1, x2, y2) <= radiusSquared
        }
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (segmentDistanceSquared(x1, y1, x2, y2, a.x, a.y, b.x, b.y) <= radiusSquared) {
                return true
            }
        }
        return false
    }

    private fun boundingBoxMayHit(
        stroke: CanvasAction.PenStroke,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        radius: Float,
    ): Boolean {
        val touchMinX = min(x1, x2) - radius
        val touchMaxX = max(x1, x2) + radius
        val touchMinY = min(y1, y2) - radius
        val touchMaxY = max(y1, y2) + radius
        return stroke.maxX >= touchMinX &&
            stroke.minX <= touchMaxX &&
            stroke.maxY >= touchMinY &&
            stroke.minY <= touchMaxY
    }

    /** Minimum squared distance between two segments (or 0 when they cross). */
    fun segmentDistanceSquared(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
    ): Float {
        if (segmentsIntersect(ax, ay, bx, by, cx, cy, dx, dy)) return 0f
        val d1 = distanceToSegmentSquared(ax, ay, cx, cy, dx, dy)
        val d2 = distanceToSegmentSquared(bx, by, cx, cy, dx, dy)
        val d3 = distanceToSegmentSquared(cx, cy, ax, ay, bx, by)
        val d4 = distanceToSegmentSquared(dx, dy, ax, ay, bx, by)
        return min(min(d1, d2), min(d3, d4))
    }

    /** Standard orientation test; collinear overlaps count as intersections. */
    fun segmentsIntersect(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
    ): Boolean {
        val o1 = cross(ax, ay, bx, by, cx, cy)
        val o2 = cross(ax, ay, bx, by, dx, dy)
        val o3 = cross(cx, cy, dx, dy, ax, ay)
        val o4 = cross(cx, cy, dx, dy, bx, by)
        if (((o1 > 0f && o2 < 0f) || (o1 < 0f && o2 > 0f)) &&
            ((o3 > 0f && o4 < 0f) || (o3 < 0f && o4 > 0f))
        ) {
            return true
        }
        return (o1 == 0f && onSegment(ax, ay, bx, by, cx, cy)) ||
            (o2 == 0f && onSegment(ax, ay, bx, by, dx, dy)) ||
            (o3 == 0f && onSegment(cx, cy, dx, dy, ax, ay)) ||
            (o4 == 0f && onSegment(cx, cy, dx, dy, bx, by))
    }

    private fun cross(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Float =
        (bx - ax) * (py - ay) - (by - ay) * (px - ax)

    private fun onSegment(ax: Float, ay: Float, bx: Float, by: Float, px: Float, py: Float): Boolean =
        px >= min(ax, bx) && px <= max(ax, bx) && py >= min(ay, by) && py <= max(ay, by)
}
