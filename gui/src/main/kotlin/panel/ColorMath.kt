package archx.gui.panel

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** h in Grad (0..360), s und v in 0..1 */
data class Hsv(val h: Float, val s: Float, val v: Float)

data class Rgb(val r: Float, val g: Float, val b: Float)

fun hsvToRgb(c: Hsv): Rgb {
    val h = ((c.h % 360f) + 360f) % 360f
    val chroma = c.v * c.s
    val x = chroma * (1f - abs((h / 60f) % 2f - 1f))
    val m = c.v - chroma
    val (r, g, b) = when {
        h < 60f -> Triple(chroma, x, 0f)
        h < 120f -> Triple(x, chroma, 0f)
        h < 180f -> Triple(0f, chroma, x)
        h < 240f -> Triple(0f, x, chroma)
        h < 300f -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    return Rgb(r + m, g + m, b + m)
}

fun rgbToHsv(c: Rgb): Hsv {
    val mx = max(c.r, max(c.g, c.b))
    val mn = min(c.r, min(c.g, c.b))
    val d = mx - mn
    val h = when {
        d == 0f -> 0f
        mx == c.r -> 60f * (((c.g - c.b) / d) % 6f)
        mx == c.g -> 60f * ((c.b - c.r) / d + 2f)
        else -> 60f * ((c.r - c.g) / d + 4f)
    }
    return Hsv((h + 360f) % 360f, if (mx == 0f) 0f else d / mx, mx)
}
