package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.CommandResult
import archx.gui.panel.Programmer
import archx.gui.ui.components.Glyph
import archx.gui.ui.components.Hint
import archx.gui.ui.components.Icon
import archx.gui.ui.components.IconButton
import archx.gui.ui.components.SmallButton
import archx.gui.ui.components.card
import androidx.compose.ui.input.key.isShiftPressed
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.redoStep
import archx.gui.ui.modules.undoStep
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.Palette

/** Zeile unter jeder Ansicht: Zustand, Befehlszeile, Auswahl und die vorwählbaren Funktionen. */
@Composable
fun CommandBar(ctx: ModuleContext) {
    val c = ctx.console
    val sel = ctx.selection.selected
    val all = ctx.fixtures.map { it.patchId }
    BoxWithConstraints(Modifier.fillMaxWidth().card(ControlShape).padding(6.dp)) {
        val roomy = maxWidth > 1080.dp
        val wide = maxWidth > 1300.dp
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val (state, color) = when {
                c.verb != null -> c.verb!!.label to Palette.Warn
                ctx.master.gm.blackout -> "Blackout" to Palette.Danger
                ctx.programmer.blind -> "Blind" to Palette.Blind
                !ctx.connected -> "Offline" to Palette.TextLo
                else -> "Live" to Palette.Ok
            }
            Text(state, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.width(78.dp))
            CommandLine(ctx, Modifier.weight(1f))
            IconButton(Glyph.ChevronLeft, "Vorige Fixture", { ctx.selection.step(-1, all) }, filled = true, shortcut = "Alt+Links")
            Text(
                if (sel.size == 1) ctx.fixtures.firstOrNull { it.patchId in sel }?.name.orEmpty() else if (sel.isEmpty()) "Keine Auswahl" else "${sel.size} gewählt",
                color = if (sel.isEmpty()) Palette.TextLo else Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(94.dp),
            )
            IconButton(Glyph.ChevronRight, "Nächste Fixture", { ctx.selection.step(1, all) }, filled = true, shortcut = "Alt+Rechts")
            if (roomy) {
                SmallButton("Alle", { ctx.selection.replace(all) }, enabled = all.isNotEmpty())
                SmallButton("Umkehren", { ctx.selection.replace(all.filter { it !in sel }) }, enabled = all.isNotEmpty())
            }
            Spacer(Modifier.width(6.dp))
            // sagt vorher, was der nächste Druck leert
            Hint(if (c.verb != null) "Vorwahl aufheben" else if (sel.isNotEmpty()) "Auswahl aufheben, noch einmal leert den Programmer" else "Programmer leeren") {
                SmallButton(if (wide && ctx.programmer.size > 0) "Clear  ${ctx.programmer.size}" else "Clear", { clearStep(ctx) }, enabled = c.verb != null || sel.isNotEmpty() || ctx.programmer.size > 0)
            }
            if (roomy) Hint("Der Programmer ändert nichts am Licht, zum Vorbereiten") { SmallButton("Blind", { ctx.programmer.changeBlind(!ctx.programmer.blind) }, active = ctx.programmer.blind, activeColor = Palette.Blind) }
            for (v in Verb.entries) {
                val icon = when (v) { Verb.RECORD -> Glyph.Record; Verb.COPY -> Glyph.Copy; Verb.MOVE -> Glyph.Move; Verb.DELETE -> Glyph.Trash }
                if (roomy && (v == Verb.RECORD || v == Verb.DELETE)) SmallButton(v.label, { c.arm(v) }, active = c.verb == v, activeColor = Palette.Warn, icon = icon)
                else IconButton(icon, v.label, { c.arm(v) }, filled = true, tint = if (c.verb == v) Palette.Warn else null)
            }
        }
    }
}

/** Befehlszeile, z. B. `1 thru 5 + 8 @ 50`. Pfeil hoch/runter blättert durch die Eingaben. */
@Composable
fun CommandLine(ctx: ModuleContext, modifier: Modifier = Modifier) {
    val c = ctx.console
    val empty = c.text.text.isEmpty()
    Row(
        modifier.height(34.dp).clip(ControlShape).background(Palette.Strip).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Glyph.ChevronRight, Palette.TextMid, size = 12.dp)
        BasicTextField(
            value = c.text,
            onValueChange = { if (it.text != c.text.text) c.feedback = null; c.text = it },
            singleLine = true,
            textStyle = TextStyle(color = Palette.TextHi, fontSize = 14.sp, fontFamily = Geist),
            cursorBrush = SolidColor(Palette.Brand),
            modifier = Modifier
                .weight(1f)
                .focusRequester(c.commandFocus)
                .semantics { contentDescription = "Befehlszeile" }
                .onPreviewKeyEvent { e ->
                    // in der leeren Zeile bleibt die Leertaste Go
                    if (empty && e.typedChar() == ' ') return@onPreviewKeyEvent true
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (empty && e.key == Key.Spacebar) { ctx.mainList?.let { ctx.playback.go(it.id) }; return@onPreviewKeyEvent true }
                    // Strg+Z gehört in der leeren Zeile zur Show, nicht zum Text
                    if (empty && e.isCtrlPressed && (e.key == Key.Z || e.key == Key.Y)) { if (e.key == Key.Y || e.isShiftPressed) redoStep(ctx) else undoStep(ctx, false); return@onPreviewKeyEvent true }
                    // in der leeren Zeile gelten Strg+A und Esc der Auswahl, sonst dem Text
                    if (empty && e.key == Key.A && e.isCtrlPressed) { ctx.selection.replace(ctx.fixtures.map { it.patchId }); return@onPreviewKeyEvent true }
                    when (e.key) {
                        Key.Escape -> if (empty) false else { c.text = TextFieldValue(""); true }
                        Key.DirectionUp -> { c.browse(-1); true }
                        Key.DirectionDown -> { c.browse(1); true }
                        Key.Enter, Key.NumPadEnter -> { c.run(ctx); true }
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (empty && c.feedback == null) Text(c.hint ?: "Befehl, z. B. 1 thru 5 @ 50", color = if (c.verb != null) Palette.Warn else Palette.TextLo, fontSize = 14.sp, fontFamily = Geist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    when (val f = c.feedback) {
                        is CommandResult.Ok -> if (empty) Text(f.message, color = Palette.Ok, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        is CommandResult.Error -> if (empty) Text(f.message, color = Palette.Danger, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        null -> {}
                    }
                    inner()
                }
            },
        )
    }
}
