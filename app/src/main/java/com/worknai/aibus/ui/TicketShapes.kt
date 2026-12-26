package com.worknai.aibus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.cos
import kotlin.math.sin

class NotchedTicketShape(
    private val cornerRadius: Dp = 20.dp,
    private val notchRadius: Dp = 10.dp,
    private val notchFractionsY: List<Float> = listOf(0.5f),
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { cornerRadius.toPx() }.coerceAtMost(minOf(size.width, size.height) / 3f)
        val n = with(density) { notchRadius.toPx() }.coerceAtMost(size.height / 8f)
        val base = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
        }
        val cutouts = Path().apply {
            notchFractionsY.forEach { f ->
                val y = (size.height * f).coerceIn(r + n + 4f, size.height - r - n - 4f)
                addOval(Rect(Offset(-n, y - n), Size(n * 2f, n * 2f)))
                addOval(Rect(Offset(size.width - n, y - n), Size(n * 2f, n * 2f)))
            }
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, base, cutouts))
    }
}

@Composable
fun DashedTicketDivider(
    color: Color = colors.outlineVariant,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f),
        )
    }
}

@Composable
fun EmptySuitcaseCatIllustration(modifier: Modifier = Modifier) {
    Canvas(modifier.size(190.dp, 146.dp)) {
        val w = size.width
        val h = size.height
        // Soft ground shadow
        drawOval(Color(0x16000000), Offset(w * 0.12f, h * 0.87f), Size(w * 0.76f, h * 0.1f))
        // Open suitcase back lid
        drawRoundRect(
            Color(0xFFB33845),
            Offset(w * 0.22f, h * 0.11f),
            Size(w * 0.56f, h * 0.42f),
            CornerRadius(12f),
        )
        drawRoundRect(
            Color(0xFFCB4A57),
            Offset(w * 0.25f, h * 0.14f),
            Size(w * 0.24f, h * 0.36f),
            CornerRadius(8f),
        )
        drawRoundRect(
            Color(0xFF9C2C38),
            Offset(w * 0.51f, h * 0.14f),
            Size(w * 0.24f, h * 0.36f),
            CornerRadius(8f),
        )
        // Cross mesh lines on right pocket
        repeat(3) { i ->
            val offset = i * w * 0.06f
            drawLine(
                Color(0xFF701D26),
                Offset(w * 0.53f + offset, h * 0.16f),
                Offset(w * 0.73f, h * 0.36f - offset),
                1.5f,
            )
            drawLine(
                Color(0xFF701D26),
                Offset(w * 0.73f - offset, h * 0.16f),
                Offset(w * 0.53f, h * 0.36f - offset),
                1.5f,
            )
        }
        // Bottom open suitcase tray
        drawRoundRect(
            Color(0xFF8C2531),
            Offset(w * 0.22f, h * 0.51f),
            Size(w * 0.56f, h * 0.24f),
            CornerRadius(8f),
        )
        // Sleeping orange cat inside open suitcase
        drawOval(Color(0xFFE7952B), Offset(w * 0.28f, h * 0.45f), Size(w * 0.3f, h * 0.25f))
        // Cat ears
        val earLeft = Path().apply {
            moveTo(w * 0.52f, h * 0.49f)
            lineTo(w * 0.55f, h * 0.38f)
            lineTo(w * 0.60f, h * 0.48f)
            close()
        }
        val earRight = Path().apply {
            moveTo(w * 0.63f, h * 0.48f)
            lineTo(w * 0.68f, h * 0.38f)
            lineTo(w * 0.70f, h * 0.50f)
            close()
        }
        drawPath(earLeft, Color(0xFFE7952B))
        drawPath(earRight, Color(0xFFE7952B))
        drawCircle(Color(0xFFF3B155), w * 0.095f, Offset(w * 0.61f, h * 0.55f))
        // Closed sleeping eyes
        drawArc(
            Color(0xFF3A2416),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.55f, h * 0.53f),
            size = Size(w * 0.045f, h * 0.03f),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
        drawArc(
            Color(0xFF3A2416),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.63f, h * 0.53f),
            size = Size(w * 0.045f, h * 0.03f),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
        // Suitcase front lip + handle
        drawRoundRect(
            Color(0xFFC93B4B),
            Offset(w * 0.20f, h * 0.61f),
            Size(w * 0.60f, h * 0.28f),
            CornerRadius(12f),
        )
        drawRoundRect(
            Color(0xFF8C2531),
            Offset(w * 0.42f, h * 0.72f),
            Size(w * 0.16f, h * 0.06f),
            CornerRadius(8f),
        )
        // Floating Zzz lines
        listOf(Triple(0.56f, 0.25f, 10f), Triple(0.63f, 0.19f, 12f), Triple(0.71f, 0.14f, 14f))
            .forEach { (fx, fy, sz) ->
                val x = w * fx
                val y = h * fy
                drawPath(
                    Path().apply {
                        moveTo(x, y)
                        lineTo(x + sz, y)
                        lineTo(x, y + sz)
                        lineTo(x + sz, y + sz)
                    },
                    Color.White.copy(alpha = 0.92f),
                    style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
    }
}

@Composable
fun SupportAgentAvatar(modifier: Modifier = Modifier) {
    Canvas(modifier.size(64.dp)) {
        val w = size.width
        val h = size.height
        // Soft blush halo
        drawCircle(Color(0xFFFCECEE), w * 0.48f, Offset(w * 0.5f, h * 0.5f))
        // Shoulders
        drawArc(
            Color(0xFFD84E55),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(w * 0.20f, h * 0.64f),
            size = Size(w * 0.60f, h * 0.50f),
        )
        // Hair back
        drawOval(Color(0xFF23252C), Offset(w * 0.27f, h * 0.16f), Size(w * 0.46f, h * 0.48f))
        // Face
        drawCircle(Color(0xFFF7C9A6), w * 0.17f, Offset(w * 0.5f, h * 0.42f))
        // Hair bangs
        drawArc(
            Color(0xFF23252C),
            startAngle = 185f,
            sweepAngle = 170f,
            useCenter = true,
            topLeft = Offset(w * 0.31f, h * 0.18f),
            size = Size(w * 0.38f, h * 0.24f),
        )
        // Eyes & smile
        drawCircle(Color(0xFF1A1D24), 1.7.dp.toPx(), Offset(w * 0.43f, h * 0.42f))
        drawCircle(Color(0xFF1A1D24), 1.7.dp.toPx(), Offset(w * 0.57f, h * 0.42f))
        drawArc(
            Color(0xFFB8323B),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.44f, h * 0.47f),
            size = Size(w * 0.12f, h * 0.06f),
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
        )
        // Headset band & mic
        drawArc(
            Color(0xFF18356C),
            startAngle = 185f,
            sweepAngle = 170f,
            useCenter = false,
            topLeft = Offset(w * 0.25f, h * 0.16f),
            size = Size(w * 0.50f, h * 0.42f),
            style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round),
        )
        drawRoundRect(
            Color(0xFF18356C),
            Offset(w * 0.23f, h * 0.38f),
            Size(w * 0.08f, h * 0.15f),
            CornerRadius(6f),
        )
        drawRoundRect(
            Color(0xFF18356C),
            Offset(w * 0.69f, h * 0.38f),
            Size(w * 0.08f, h * 0.15f),
            CornerRadius(6f),
        )
        drawLine(
            Color(0xFF18356C),
            Offset(w * 0.27f, h * 0.50f),
            Offset(w * 0.45f, h * 0.55f),
            2.dp.toPx(),
        )
    }
}

@Composable
fun OctagonalGuaranteeSeal(
    topText: String,
    centerText: String,
    bottomText: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(92.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension / 2f
            val innerR = outerR * 0.86f
            fun octPath(radius: Float): Path {
                return Path().apply {
                    for (i in 0 until 8) {
                        val angle = Math.toRadians((i * 45 + 22.5))
                        val x = cx + (radius * cos(angle)).toFloat()
                        val y = cy + (radius * sin(angle)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
            }
            drawPath(octPath(outerR), Color(0xFFD8232A))
            drawPath(
                octPath(innerR),
                Color.White.copy(alpha = 0.28f),
                style = Stroke(width = 1.3.dp.toPx()),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                topText,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
            Text(
                "★ $centerText ★",
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                bottomText,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
