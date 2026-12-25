package com.goreecloud.githubaccess

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class Badge { CHECK, CROSS, LOCK }

/** The approved app icon, for use inside the app. */
@Composable
internal fun AppMark(size: Dp) = Image(painterResource(R.drawable.app_icon), contentDescription = null, modifier = Modifier.size(size))

/**
 * The access pass from the app icon, hanging from the top edge. Drawn on a 390 unit wide board, [height] units high,
 * with the pass starting [drop] units down. Decoration only: the text beside it says the same thing.
 */
@Composable
internal fun PassArt(height: Int, drop: Int, ground: Color, badge: Badge, modifier: Modifier = Modifier) {
    val dark = LocalBlue.current.dark
    val faded = badge == Badge.CROSS
    val strap = when {
        faded -> if (dark) Color(0xFF5A6EA6) else Color(0xFF93A9D6)
        ground == Navy || dark -> Color(0xFF7FB0FF)
        else -> Color(0xFF2563EB)
    }
    val card = if (faded && dark) Color(0xFFDDE6F7) else Color.White
    val ink = if (faded) Color(0xFF8A9CC6) else Ink
    val line = if (faded) Color(0xFFC3CFE8) else Color(0xFFBFD5FF)
    Canvas(modifier.clearAndSetSemantics { }.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(390f / height)) {
        val k = size.width / 390f
        scale(k, k, Offset.Zero) {
            rotate(if (faded) 5f else 0f, Offset(195f, 0f)) { pass(drop.toFloat(), ground, strap, card, ink, line, badge) }
        }
    }
}

private fun poly(vararg points: Float) = Path().apply {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
}

private fun DrawScope.pass(d: Float, ground: Color, strap: Color, card: Color, ink: Color, line: Color, badge: Badge) {
    fun pen(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(poly(122f, -20f, 162f, -20f, 199f, d, 165f, d).apply { close() }, strap)
    drawPath(poly(268f, -20f, 228f, -20f, 191f, d, 225f, d).apply { close() }, strap)
    drawRoundRect(card, Offset(98f, d - 14), Size(194f, 216f), CornerRadius(34f))
    drawRoundRect(ground, Offset(163f, d + 6), Size(64f, 20f), CornerRadius(10f))
    drawPath(poly(168f, d + 66, 145f, d + 88, 168f, d + 110), ink, style = pen(18f))
    drawPath(poly(222f, d + 66, 245f, d + 88, 222f, d + 110), ink, style = pen(18f))
    drawPath(poly(204f, d + 61, 186f, d + 115), ink, style = pen(18f))
    drawRoundRect(line, Offset(130f, d + 152), Size(78f, 20f), CornerRadius(10f))
    val x = 280f
    val y = d + 168
    drawCircle(ground, 57.5f, Offset(x, y))
    when (badge) {
        Badge.CHECK -> {
            drawCircle(Sun, 42.5f, Offset(x, y))
            drawPath(poly(x - 20, y + 2, x - 5, y + 17, x + 21, y - 14), Ink, style = pen(14f))
        }
        Badge.CROSS -> {
            drawCircle(Color(0xFF53628C), 42.5f, Offset(x, y))
            drawPath(poly(x - 16, y - 16, x + 16, y + 16), Color.White, style = pen(13f))
            drawPath(poly(x + 16, y - 16, x - 16, y + 16), Color.White, style = pen(13f))
        }
        Badge.LOCK -> {
            val brown = Color(0xFF2B1200)
            drawCircle(Color(0xFFFF9A4D), 42.5f, Offset(x, y))
            drawRoundRect(brown, Offset(x - 21, y - 6), Size(42f, 31f), CornerRadius(8f))
            val shackle = Path().apply {
                moveTo(x - 12, y - 8)
                lineTo(x - 12, y - 14)
                quadraticTo(x - 12, y - 26, x, y - 26)
                quadraticTo(x + 12, y - 26, x + 12, y - 14)
                lineTo(x + 12, y - 8)
            }
            drawPath(shackle, brown, style = pen(8f))
        }
    }
}

@Composable
internal fun LockMark(size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val k = this.size.width / 28f
    scale(k, k, Offset.Zero) {
        val brown = Color(0xFF2B1200)
        drawCircle(Color(0xFFFF9A4D), 13f, Offset(14f, 14f))
        drawRoundRect(brown, Offset(8.5f, 12.5f), Size(11f, 8f), CornerRadius(2f))
        drawArc(brown, 180f, 180f, false, Offset(10.8f, 7.1f), Size(6.4f, 6.4f), style = Stroke(2f))
        drawLine(brown, Offset(10.8f, 10.3f), Offset(10.8f, 13f), 2f)
        drawLine(brown, Offset(17.2f, 10.3f), Offset(17.2f, 13f), 2f)
    }
}

/** Shape and color together say the state, so color is never the only sign. */
@Composable
internal fun MarkGlyph(mark: Mark, ground: Color, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val b = LocalBlue.current
    Canvas(modifier.size(size)) {
        val k = this.size.width / 28f
        scale(k, k, Offset.Zero) {
            fun pen(w: Float) = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val c = Offset(14f, 14f)
            when (mark) {
                Mark.FAILED -> {
                    drawCircle(b.failed, 13f, c)
                    drawPath(poly(9.5f, 9.5f, 18.5f, 18.5f), Color.White, style = pen(2.6f))
                    drawPath(poly(18.5f, 9.5f, 9.5f, 18.5f), Color.White, style = pen(2.6f))
                }
                Mark.WAITING -> {
                    drawCircle(ground, 11f, c)
                    drawCircle(b.ring, 11f, c, style = Stroke(4f))
                }
                Mark.PASSED -> {
                    drawCircle(b.passed, 13f, c)
                    drawPath(poly(8.2f, 14.4f, 12.2f, 18.4f, 19.8f, 9.8f), Color.White, style = pen(3f))
                }
                Mark.QUIET -> {
                    drawCircle(ground, 11f, c)
                    drawCircle(b.rail, 7f, c)
                }
            }
        }
    }
}
