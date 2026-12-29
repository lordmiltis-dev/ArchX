package archx.gui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import archx.gui.panel.Macro
import archx.gui.panel.Wave
import archx.gui.ui.Layout
import archx.gui.ui.theme.Palette

/** Gezeichnete Symbole statt Schriftzeichen, damit sie auf jedem System gleich aussehen. */
enum class Glyph { ChevronDown, ChevronRight, ArrowUp, ArrowDown, More, Close, Check, Plus, Search, Undo, Sliders, Bulb, Table, Plug, Layout, Sidebar, Gear, Trash, Power, SplitRight, SplitDown, Group, ChevronLeft, Minus, Bolt, Record, Fader, Keypad, Help, Palette, Cues, Play, Wave, Folder, Stage, Spark, Macro, Redo, Copy, Move }

/** Rein dekorativ: die Beschriftung für Screenreader gehört an die Taste drumherum. */
@Composable
fun Icon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Punkte als Anteile der Kantenlänge
        fun line(vararg p: Float) {
            val path = Path().apply {
                moveTo(p[0] * s, p[1] * s)
                for (i in 2 until p.size step 2) lineTo(p[i] * s, p[i + 1] * s)
            }
            drawPath(path, color, style = stroke)
        }
        fun box(l: Float, t: Float, r: Float, b: Float) =
            drawRoundRect(color, Offset(l * s, t * s), Size((r - l) * s, (b - t) * s), CornerRadius(s * .13f), style = stroke)
        when (glyph) {
            Glyph.ChevronDown -> line(.2f, .36f, .5f, .66f, .8f, .36f)
            Glyph.ChevronRight -> line(.36f, .2f, .66f, .5f, .36f, .8f)
            Glyph.ArrowUp -> { line(.5f, .88f, .5f, .14f); line(.2f, .44f, .5f, .14f, .8f, .44f) }
            Glyph.ArrowDown -> { line(.5f, .12f, .5f, .86f); line(.2f, .56f, .5f, .86f, .8f, .56f) }
            Glyph.More -> for (x in listOf(.15f, .5f, .85f)) drawCircle(color, s * .09f, Offset(x * s, s / 2))
            Glyph.Close -> { line(.2f, .2f, .8f, .8f); line(.8f, .2f, .2f, .8f) }
            Glyph.Check -> line(.12f, .54f, .4f, .8f, .88f, .24f)
            Glyph.Plus -> { line(.5f, .12f, .5f, .88f); line(.12f, .5f, .88f, .5f) }
            Glyph.Search -> { drawCircle(color, s * .3f, Offset(s * .42f, s * .42f), style = stroke); line(.64f, .64f, .9f, .9f) }
            Glyph.Sliders -> for ((x, y) in listOf(.18f to .62f, .5f to .3f, .82f to .55f)) {
                line(x, .06f, x, y - .11f); line(x, y + .11f, x, .94f)
                drawCircle(color, s * .11f, Offset(x * s, y * s), style = stroke)
            }
            Glyph.Bulb -> {
                val path = Path().apply {
                    moveTo(.36f * s, .7f * s)
                    cubicTo(.36f * s, .58f * s, .18f * s, .54f * s, .18f * s, .36f * s)
                    cubicTo(.18f * s, -.06f * s, .82f * s, -.06f * s, .82f * s, .36f * s)
                    cubicTo(.82f * s, .54f * s, .64f * s, .58f * s, .64f * s, .7f * s)
                    close()
                }
                drawPath(path, color, style = stroke)
                line(.4f, .92f, .6f, .92f)
            }
            Glyph.Table -> { box(.06f, .12f, .94f, .88f); line(.06f, .38f, .94f, .38f); line(.4f, .38f, .4f, .88f) }
            Glyph.Plug -> { line(.32f, .06f, .32f, .3f); line(.68f, .06f, .68f, .3f); box(.18f, .3f, .82f, .68f); line(.5f, .68f, .5f, .94f) }
            Glyph.Layout -> { box(.08f, .08f, .92f, .92f); line(.42f, .08f, .42f, .92f); line(.42f, .5f, .92f, .5f) }
            Glyph.Sidebar -> { box(.06f, .1f, .94f, .9f); line(.36f, .1f, .36f, .9f) }
            Glyph.Gear -> {
                line(.06f, .28f, .5f, .28f); line(.8f, .28f, .94f, .28f); drawCircle(color, s * .13f, Offset(s * .65f, s * .28f), style = stroke)
                line(.06f, .72f, .2f, .72f); line(.5f, .72f, .94f, .72f); drawCircle(color, s * .13f, Offset(s * .35f, s * .72f), style = stroke)
            }
            Glyph.Trash -> { line(.08f, .24f, .92f, .24f); line(.36f, .24f, .36f, .08f, .64f, .08f, .64f, .24f); line(.18f, .24f, .24f, .94f, .76f, .94f, .82f, .24f) }
            Glyph.Power -> { line(.5f, .06f, .5f, .48f); drawArc(color, -50f, 280f, false, Offset(s * .12f, s * .18f), Size(s * .76f, s * .76f), style = stroke) }
            Glyph.SplitRight -> { box(.08f, .08f, .92f, .92f); line(.5f, .08f, .5f, .92f) }
            Glyph.SplitDown -> { box(.08f, .08f, .92f, .92f); line(.08f, .5f, .92f, .5f) }
            Glyph.Group -> { for ((x, y) in listOf(.26f to .26f, .74f to .26f, .26f to .74f, .74f to .74f)) box(x - .18f, y - .18f, x + .18f, y + .18f) }
            Glyph.ChevronLeft -> line(.64f, .2f, .34f, .5f, .64f, .8f)
            Glyph.Minus -> line(.12f, .5f, .88f, .5f)
            Glyph.Bolt -> line(.6f, .06f, .2f, .56f, .52f, .56f, .4f, .94f, .8f, .42f, .48f, .42f, .6f, .06f)
            Glyph.Fader -> for ((x, y) in listOf(.2f to .5f, .5f to .2f, .8f to .65f)) { line(x, .94f, x, y); line(x - .1f, y, x + .1f, y) }
            Glyph.Keypad -> for (y in listOf(.16f, .5f, .84f)) for (x in listOf(.16f, .5f, .84f)) drawCircle(color, s * .09f, Offset(x * s, y * s))
            Glyph.Help -> {
                val path = Path().apply { moveTo(.28f * s, .32f * s); cubicTo(.28f * s, -.02f * s, .78f * s, .02f * s, .74f * s, .34f * s); cubicTo(.72f * s, .5f * s, .5f * s, .5f * s, .5f * s, .68f * s) }
                drawPath(path, color, style = stroke)
                drawCircle(color, s * .075f, Offset(s * .5f, s * .9f))
            }
            Glyph.Palette -> { drawCircle(color, s * .28f, Offset(s * .5f, s * .32f), style = stroke); drawCircle(color, s * .28f, Offset(s * .32f, s * .64f), style = stroke); drawCircle(color, s * .28f, Offset(s * .68f, s * .64f), style = stroke) }
            Glyph.Cues -> { line(.08f, .2f, .92f, .2f); line(.44f, .5f, .92f, .5f); line(.44f, .8f, .92f, .8f); line(.08f, .42f, .28f, .65f, .08f, .88f, .08f, .42f) }
            Glyph.Play -> line(.24f, .1f, .84f, .5f, .24f, .9f, .24f, .1f)
            Glyph.Wave -> {
                val path = Path().apply { moveTo(.04f * s, .5f * s); cubicTo(.2f * s, -.1f * s, .34f * s, -.1f * s, .5f * s, .5f * s); cubicTo(.66f * s, 1.1f * s, .8f * s, 1.1f * s, .96f * s, .5f * s) }
                drawPath(path, color, style = stroke)
            }
            Glyph.Stage -> { line(.06f, .14f, .94f, .14f); line(.24f, .14f, .08f, .86f, .5f, .86f, .24f, .14f); line(.76f, .14f, .5f, .86f, .92f, .86f, .76f, .14f) }
            Glyph.Spark -> { line(.4f, .06f, .5f, .4f, .84f, .5f, .5f, .6f, .4f, .94f, .3f, .6f, .02f, .5f, .3f, .4f, .4f, .06f); line(.82f, .06f, .82f, .3f); line(.7f, .18f, .94f, .18f) }
            Glyph.Macro -> { line(.08f, .1f, .92f, .1f, .92f, .9f, .08f, .9f, .08f, .1f); line(.26f, .36f, .44f, .52f, .26f, .68f); line(.54f, .7f, .74f, .7f) }
            Glyph.Folder -> line(.06f, .84f, .06f, .18f, .38f, .18f, .48f, .32f, .94f, .32f, .94f, .84f, .06f, .84f)
            Glyph.Record -> { drawCircle(color, s * .44f, style = stroke); drawCircle(color, s * .2f) }
            Glyph.Copy -> { line(.34f, .34f, .92f, .34f, .92f, .92f, .34f, .92f, .34f, .34f); line(.2f, .66f, .08f, .66f, .08f, .08f, .66f, .08f, .66f, .2f) }
            Glyph.Move -> { line(.06f, .5f, .94f, .5f); line(.5f, .06f, .5f, .94f); line(.36f, .2f, .5f, .06f, .64f, .2f); line(.36f, .8f, .5f, .94f, .64f, .8f); line(.2f, .36f, .06f, .5f, .2f, .64f); line(.8f, .36f, .94f, .5f, .8f, .64f) }
            Glyph.Redo -> {
                line(.66f, .12f, .9f, .36f, .66f, .6f)
                val path = Path().apply { moveTo(.9f * s, .36f * s); lineTo(.38f * s, .36f * s); cubicTo(0f, .36f * s, 0f, .88f * s, .38f * s, .88f * s); lineTo(.6f * s, .88f * s) }
                drawPath(path, color, style = stroke)
            }
            Glyph.Undo -> {
                line(.34f, .12f, .1f, .36f, .34f, .6f)
                val path = Path().apply { moveTo(.1f * s, .36f * s); lineTo(.62f * s, .36f * s); cubicTo(1f * s, .36f * s, 1f * s, .88f * s, .62f * s, .88f * s); lineTo(.4f * s, .88f * s) }
                drawPath(path, color, style = stroke)
            }
        }
    }
}
