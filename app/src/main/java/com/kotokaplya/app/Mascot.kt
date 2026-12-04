package com.kotokaplya.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.min

enum class Mood { HAPPY, NORMAL, SAD }

/** Котик-капелька: все фигуры в системе координат 200×200. */
private object CatShapes {
    private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

    val body = p("M100,40 C140,40 170,80 170,128 C170,168 140,188 100,188 C60,188 30,168 30,128 C30,80 60,40 100,40 Z")
    val tuft = p("M100,8 C106,22 116,32 116,44 C116,54 108,60 100,60 C92,60 84,54 84,44 C84,32 94,22 100,8 Z")
    val earL = p("M44,92 L40,38 L84,52 Z")
    val earR = p("M156,92 L160,38 L116,52 Z")
    val innerL = p("M52,78 L48,48 L74,58 Z")
    val innerR = p("M148,78 L152,48 L126,58 Z")
    val tail = p("M160,160 C192,164 202,128 182,116")

    val happyEyeL = p("M64,122 Q74,108 84,122")
    val happyEyeR = p("M116,122 Q126,108 136,122")
    val smileOpen = p("M89,136 Q100,154 111,136 Z")
    val mouthW = p("M88,137 Q94,146 100,138 Q106,146 112,137")
    val frown = p("M91,147 Q100,138 109,147")
    val browL = p("M62,104 L84,97")
    val browR = p("M138,104 L116,97")
    val tear = p("M64,128 C66,134 70,138 70,142 C70,146 67,148 64,148 C61,148 58,146 58,142 C58,138 62,134 64,128 Z")
    val whiskers = p("M28,124 L50,129 M28,140 L50,137 M172,124 L150,129 M172,140 L150,137")
}

private val BodyTop = Color(0xFFD3EEFF)
private val BodyBottom = Color(0xFF66BBF6)
private val Outline = Color(0xFF3A8FD8)
private val InnerEar = Color(0xFFFFB9CB)
private val EyeColor = Color(0xFF1E3550)
private val BlushColor = Color(0x73FF94B0)
private val MouthPink = Color(0xFFFF8FA8)

@Composable
fun CatDrop(mood: Mood, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "cat")
    val bob by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val tailAngle by t.animateFloat(
        initialValue = -7f, targetValue = 7f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tail",
    )
    val blink by t.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4200
                1f at 3900
                0.08f at 4000
                1f at 4120
            }
        ),
        label = "blink",
    )

    Canvas(modifier) {
        val s = min(size.width, size.height) / 200f
        val dx = (size.width - 200f * s) / 2f
        val dy = (size.height - 200f * s) / 2f
        translate(dx, dy) {
            scale(s, s, pivot = Offset.Zero) {
                drawCat(mood, bob, tailAngle, blink)
            }
        }
    }
}

private fun DrawScope.drawCat(mood: Mood, bob: Float, tailAngle: Float, blink: Float) {
    // тень-лужица
    val shadowW = 112f * (1f - bob * 0.12f)
    drawOval(Color(0x263A8FD8), topLeft = Offset(100f - shadowW / 2f, 184f), size = Size(shadowW, 12f))

    translate(top = -bob * 6f) {
        val bodyBrush = Brush.verticalGradient(listOf(BodyTop, BodyBottom), startY = 10f, endY = 190f)

        // хвостик
        rotate(tailAngle, pivot = Offset(160f, 158f)) {
            drawPath(CatShapes.tail, Outline, style = Stroke(width = 19f, cap = StrokeCap.Round))
            drawPath(CatShapes.tail, BodyBottom, style = Stroke(width = 12f, cap = StrokeCap.Round))
        }

        // общий контур
        val earOutline = Stroke(width = 16f, join = StrokeJoin.Round)
        drawPath(CatShapes.earL, Outline, style = earOutline)
        drawPath(CatShapes.earR, Outline, style = earOutline)
        drawPath(CatShapes.tuft, Outline, style = Stroke(width = 7f, join = StrokeJoin.Round))
        drawPath(CatShapes.body, Outline, style = Stroke(width = 7f))

        // заливка
        val earFill = Stroke(width = 9f, join = StrokeJoin.Round)
        drawPath(CatShapes.earL, bodyBrush)
        drawPath(CatShapes.earL, bodyBrush, style = earFill)
        drawPath(CatShapes.earR, bodyBrush)
        drawPath(CatShapes.earR, bodyBrush, style = earFill)
        val innerStroke = Stroke(width = 4f, join = StrokeJoin.Round)
        drawPath(CatShapes.innerL, InnerEar)
        drawPath(CatShapes.innerL, InnerEar, style = innerStroke)
        drawPath(CatShapes.innerR, InnerEar)
        drawPath(CatShapes.innerR, InnerEar, style = innerStroke)
        drawPath(CatShapes.body, bodyBrush)
        drawPath(CatShapes.tuft, bodyBrush)

        // блики
        rotate(-32f, pivot = Offset(62f, 86f)) {
            drawOval(Color.White.copy(alpha = 0.6f), topLeft = Offset(54f, 70f), size = Size(16f, 32f))
        }
        drawCircle(Color.White.copy(alpha = 0.7f), radius = 4.5f, center = Offset(68f, 108f))
        drawCircle(Color.White.copy(alpha = 0.75f), radius = 4f, center = Offset(95f, 36f))

        // усы и щёчки
        drawPath(CatShapes.whiskers, Outline.copy(alpha = 0.45f), style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        drawOval(BlushColor, topLeft = Offset(46f, 132f), size = Size(22f, 12f))
        drawOval(BlushColor, topLeft = Offset(132f, 132f), size = Size(22f, 12f))

        // глаза
        val line = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (mood) {
            Mood.HAPPY -> {
                drawPath(CatShapes.happyEyeL, EyeColor, style = line)
                drawPath(CatShapes.happyEyeR, EyeColor, style = line)
            }
            Mood.NORMAL, Mood.SAD -> {
                val eh = 24f * blink
                drawOval(EyeColor, topLeft = Offset(64f, 118f - eh / 2f), size = Size(19f, eh))
                drawOval(EyeColor, topLeft = Offset(117f, 118f - eh / 2f), size = Size(19f, eh))
                if (blink > 0.5f) {
                    drawCircle(Color.White, radius = 4f, center = Offset(77f, 112f))
                    drawCircle(Color.White, radius = 4f, center = Offset(130f, 112f))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = 2f, center = Offset(70f, 123f))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = 2f, center = Offset(123f, 123f))
                }
            }
        }

        // рот
        when (mood) {
            Mood.HAPPY -> {
                drawPath(CatShapes.smileOpen, MouthPink)
                drawPath(CatShapes.smileOpen, EyeColor, style = Stroke(width = 3.5f, join = StrokeJoin.Round))
            }
            Mood.NORMAL -> drawPath(CatShapes.mouthW, EyeColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
            Mood.SAD -> {
                drawPath(CatShapes.frown, EyeColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                drawPath(CatShapes.browL, EyeColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
                drawPath(CatShapes.browR, EyeColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
                drawPath(CatShapes.tear, Color(0xFF8FD3FF))
                drawPath(CatShapes.tear, Outline, style = Stroke(width = 2f))
            }
        }
    }
}
