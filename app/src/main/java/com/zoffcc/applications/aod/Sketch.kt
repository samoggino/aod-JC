package com.zoffcc.applications.aod

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * A small drawing of the phone beside a slider that moves something: what
 * moves is colored, and an arrow spans the distance the slider sets. One
 * head points where a higher value goes; two heads mean a gap between two
 * things, or a shift both ways. Only in the settings, never on the
 * always-on screen.
 *
 * @param anchor where the height of the icons is measured from
 * @param clock  what the clock does when the icons move: comes along, stays,
 *               or null when there is none
 */
class Sketch(
    val kind: Kind,
    val anchor: String = Prefs.ICON_Y_TOP,
    val clock: Clock? = null,
) {
    enum class Kind { ICONS_Y, ICONS_X, GAP, ROW_GAP, CLOCK_Y, CLOCK_GAP, DATE_GAP, SONG_Y, FINGERPRINT_Y, RING_X, RING_Y, RING_SIZE }

    enum class Clock { MOVES, STAYS }
}

private const val W = 50f
private const val H = 100f

@Composable
fun SketchView(sketch: Sketch, enabled: Boolean) {
    val still = MaterialTheme.colorScheme.outline
    val moving = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier
            .size(48.dp, 96.dp)
            .alpha(if (enabled) 1f else 0.38f),
    ) { SketchPen(this, still, moving).draw(sketch) }
}

/** Draws in a space of [W] by [H], scaled to the canvas. */
private class SketchPen(private val scope: DrawScope, private val still: Color, private val moving: Color) {
    private val u = scope.size.width / W

    fun draw(s: Sketch) {
        rect(1f, 1f, W - 2f, H - 2f, 7f, still, stroke = 1.2f)
        when (s.kind) {
            Sketch.Kind.ICONS_Y -> iconsY(s)
            Sketch.Kind.ICONS_X -> {
                camera()
                icons(44f, moving)
                arrow(5f, 60f, 45f, 60f, both = true)
            }
            Sketch.Kind.GAP -> {
                rect(4f, 42f, 13f, 13f, 3f, still)
                rect(33f, 42f, 13f, 13f, 3f, still)
                arrow(18f, 48.5f, 32f, 48.5f, both = true)
            }
            Sketch.Kind.ROW_GAP -> {
                icons(26f, still)
                icons(66f, still)
                arrow(25f, 35f, 25f, 65f, both = true)
            }
            Sketch.Kind.CLOCK_Y -> {
                camera()
                clock(38f, moving)
                arrow(14f, 2f, 14f, 36f)
            }
            Sketch.Kind.CLOCK_GAP -> {
                camera()
                val moves = s.clock == Sketch.Clock.MOVES
                clock(22f, if (moves) moving else still)
                icons(66f, if (moves) still else moving)
                arrow(25f, 34f, 25f, 65f, both = true)
            }
            Sketch.Kind.DATE_GAP -> {
                camera()
                if (s.clock != null) clock(18f, still)
                rect(13f, 34f, 24f, 4f, 2f, moving)
                icons(70f, still)
                arrow(25f, 40f, 25f, 69f, both = true)
            }
            Sketch.Kind.SONG_Y -> {
                camera()
                circle(12f, 83f, 2.5f, moving)
                rect(17f, 81f, 23f, 4f, 2f, moving)
                arrow(14f, 2f, 14f, 79f)
            }
            Sketch.Kind.FINGERPRINT_Y -> {
                camera()
                circle(25f, 73f, 9f, moving, stroke = 1.5f)
                circle(25f, 73f, 5.5f, moving, stroke = 1.5f)
                circle(25f, 73f, 2f, moving)
                level(73f, 5f, 15f)
                arrow(9f, 2f, 9f, 72f)
            }
            Sketch.Kind.RING_X -> {
                ring()
                arrow(6f, 64f, 44f, 64f, both = true)
            }
            Sketch.Kind.RING_Y -> {
                ring()
                arrow(42f, 28f, 42f, 66f, both = true)
            }
            Sketch.Kind.RING_SIZE -> {
                ring()
                arrow(25f, 33f, 25f, 19f)
                arrow(25f, 61f, 25f, 75f)
                arrow(38.5f, 47f, 47f, 47f)
                arrow(11.5f, 47f, 3f, 47f)
            }
        }
    }

    private fun iconsY(s: Sketch) {
        camera()
        val together = s.clock == Sketch.Clock.MOVES
        if (s.anchor == Prefs.ICON_Y_BOTTOM) {
            if (s.clock != null) clock(if (together) 46f else 20f, if (together) moving else still)
            icons(62f, moving)
            arrow(25f, 98f, 25f, 72f)
            return
        }
        val x = if (s.anchor == Prefs.ICON_Y_TOP) 6f else 25f
        val y = if (s.anchor == Prefs.ICON_Y_TOP) 2f else 10f
        if (s.clock == Sketch.Clock.STAYS) {
            clock(24f, still)
            icons(62f, moving)
            // past the clock, on its left
            level(62f, 3f, 12f)
            if (x != 6f) level(y, 3f, 22f)
            arrow(6f, y, 6f, 61f)
        } else {
            val top = 44f
            if (together) clock(top, moving) else icons(top, moving)
            if (together) icons(62f, moving)
            if (x == 6f) level(top, 3f, 12f)
            arrow(x, y, x, top - 1.5f)
        }
    }

    private fun camera() = circle(25f, 6f, 2.2f, still)

    private fun ring() {
        circle(25f, 47f, 5f, still)
        circle(25f, 47f, 11f, moving, stroke = 2.5f)
    }

    private fun icons(top: Float, c: Color) {
        for (i in 0..2) rect(12f + i * 9.5f, top, 7f, 7f, 2f, c)
    }

    /** "12:30", about 10 high. */
    private fun clock(top: Float, c: Color) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c.toArgb()
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = 13f * u
        }
        scope.drawContext.canvas.nativeCanvas.drawText("12:30", 25f * u, (top + 9.8f) * u, p)
    }

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color, stroke: Float? = null) =
        scope.drawRoundRect(
            c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u),
            style = if (stroke == null) Fill else Stroke(stroke * u),
        )

    private fun circle(x: Float, y: Float, r: Float, c: Color, stroke: Float? = null) =
        scope.drawCircle(
            c, r * u, Offset(x * u, y * u),
            style = if (stroke == null) Fill else Stroke(stroke * u),
        )

    /** A dashed line at the height an arrow beside the thing refers to. */
    private fun level(y: Float, x1: Float, x2: Float) = scope.drawLine(
        still, Offset(x1 * u, y * u), Offset(x2 * u, y * u), 1f * u,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * u, 1.5f * u)),
    )

    /** Along one axis. */
    private fun arrow(x1: Float, y1: Float, x2: Float, y2: Float, both: Boolean = false) {
        val len = kotlin.math.hypot(x2 - x1, y2 - y1)
        val dx = (x2 - x1) / len
        val dy = (y2 - y1) / len
        val head = 4.5f
        val a = if (both) head - 1f else 0f
        scope.drawLine(
            moving,
            Offset((x1 + dx * a) * u, (y1 + dy * a) * u),
            Offset((x2 - dx * (head - 1f)) * u, (y2 - dy * (head - 1f)) * u),
            1.8f * u,
        )
        tip(x2, y2, dx, dy, head)
        if (both) tip(x1, y1, -dx, -dy, head)
    }

    private fun tip(x: Float, y: Float, dx: Float, dy: Float, head: Float) {
        val half = 3.2f
        scope.drawPath(
            Path().apply {
                moveTo(x * u, y * u)
                lineTo((x - dx * head - dy * half) * u, (y - dy * head + dx * half) * u)
                lineTo((x - dx * head + dy * half) * u, (y - dy * head - dx * half) * u)
                close()
            },
            moving,
        )
    }
}
