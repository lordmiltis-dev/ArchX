package archx.gui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.panel.CommandParser
import archx.gui.panel.CommandResult
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.theme.Palette

/** Kommandozeile, z. B. `1 thru 5 + 8 @ 50`. Pfeil hoch/runter blättert durch die Eingaben. */
@Composable
fun CommandLine(ctx: ModuleContext, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(TextFieldValue("")) }
    var feedback by remember { mutableStateOf<CommandResult?>(null) }
    val history = remember { mutableStateListOf<String>() }
    var cursor by remember { mutableStateOf(-1) }

    fun run() {
        val line = text.text
        if (line.isBlank()) return
        history.remove(line)
        history.add(line)
        cursor = -1
        val res = CommandParser.parse(line, ctx.fixtures.map { it.patchId }, ctx.selection.selected)
        feedback = res
        if (res is CommandResult.Ok) {
            res.selection?.let { ctx.selection.replace(it.sorted()) }
            res.level?.let { lvl ->
                ctx.fixtures
                    .filter { it.patchId in ctx.selection.selected && it.attributes.any { a -> a.name == "Dimmer" } }
                    .forEach { ctx.model.setValueFromUser(it.patchId, "Dimmer", lvl) }
            }
        }
        text = TextFieldValue("")
    }

    fun browse(delta: Int) {
        if (history.isEmpty()) return
        cursor = (if (cursor == -1) history.size else cursor).plus(delta).coerceIn(0, history.size)
        val t = history.getOrElse(cursor) { "" }
        if (cursor >= history.size) cursor = -1
        text = TextFieldValue(t, androidx.compose.ui.text.TextRange(t.length))
    }

    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(Palette.Panel)
            .border(1.dp, Palette.Line, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(">", color = Palette.Accent, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(color = Palette.TextHi, fontSize = 14.sp, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(Palette.Brand),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { run() }),
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "Kommandozeile" }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionUp -> { browse(-1); true }
                        Key.DirectionDown -> { browse(1); true }
                        Key.Enter, Key.NumPadEnter -> { run(); true }
                        else -> false
                    }
                },
            decorationBox = { inner ->
                Box {
                    if (text.text.isEmpty()) Text("1 thru 5 + 8 @ 50", color = Palette.TextLo, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                    inner()
                }
            },
        )
        when (val f = feedback) {
            is CommandResult.Ok -> Text(f.message, color = Palette.Ok, fontSize = 12.sp, maxLines = 1)
            is CommandResult.Error -> Text(f.message, color = Palette.Accent, fontSize = 12.sp, maxLines = 1)
            null -> {}
        }
    }
}
