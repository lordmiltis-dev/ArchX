package archx.gui.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.Palette
import javax.imageio.ImageIO

@Composable
fun LoadingScreen(connected: Boolean) {
    val logo = remember { ImageIO.read(Thread.currentThread().contextClassLoader.getResource("archx_logo.png")).toComposeImageBitmap() }
    val t = rememberInfiniteTransition()
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing)))
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    val dots by t.animateFloat(0f, 4f, infiniteRepeatable(tween(1600, easing = LinearEasing)))

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                val r = size.minDimension / 2 - 6.dp.toPx()
                drawCircle(
                    Brush.radialGradient(
                        listOf(Palette.Brand.copy(alpha = 0.16f + 0.14f * pulse), Color.Transparent),
                        center = c,
                        radius = size.minDimension / 2,
                    ),
                    radius = size.minDimension / 2,
                )
                drawCircle(Palette.Line, radius = r, style = Stroke(1.dp.toPx()))
                rotate(angle, c) {
                    drawArc(
                        Brush.sweepGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Palette.Brand,
                            center = c,
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r),
                        size = Size(r * 2, r * 2),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
            Image(
                logo,
                contentDescription = "ArchX",
                modifier = Modifier.size(150.dp).graphicsLayer {
                    val s = 1f + 0.015f * pulse
                    scaleX = s
                    scaleY = s
                },
            )
        }
        Spacer(Modifier.height(28.dp))
        val status = if (connected) "Warte auf Show" else "Verbinde mit Master"
        Row(Modifier.semantics { contentDescription = status }) {
            Text(status, color = Palette.TextMid, fontSize = 14.sp, letterSpacing = 0.5.sp)
            Text(".".repeat(dots.toInt()), color = Palette.TextMid, fontSize = 14.sp, modifier = Modifier.width(18.dp))
        }
    }
}
