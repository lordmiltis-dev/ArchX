package archx.gui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import archx.gui.ui.theme.Palette

/**
 * Ein Feld im [FormDialog]. Mit [choices] wird es eine Auswahl statt Texteingabe,
 * die Liste darf von den anderen Feldern abhängen.
 */
class FormField(val label: String, val initial: String, val choices: ((List<String>) -> List<String>)? = null)

/** Kleines Eingabefenster mitten im Modul. Liefert [onOk] einen Text, bleibt es offen und zeigt ihn als Fehler. */
@Composable
fun FormDialog(
    title: String,
    fields: List<FormField>,
    okLabel: String,
    onClose: () -> Unit,
    preview: (List<String>) -> String? = { null },
    onOk: (List<String>) -> String?,
) {
    val values = remember { mutableStateListOf<String>().also { l -> fields.forEach { l += it.initial } } }
    var error by remember { mutableStateOf<String?>(null) }
    fun eff(): List<String> = fields.indices.map { i ->
        val c = fields[i].choices?.invoke(values.toList())
        if (c != null && values[i] !in c) c.firstOrNull().orEmpty() else values[i]
    }
    val now = eff()
    val shape = RoundedCornerShape(8.dp)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(340.dp).clip(shape).background(Palette.Panel).border(1.dp, Palette.LineStrong, shape)
                .padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, color = Palette.TextHi, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            fields.forEachIndexed { i, f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.label, color = Palette.TextMid, fontSize = 12.sp, modifier = Modifier.width(96.dp))
                    val choices = f.choices?.invoke(values.toList())
                    if (choices != null) {
                        ClickMenu(entries = { choices.map { c -> MenuEntry.Item(c, checked = c == now[i]) { values[i] = c } } }, modifier = Modifier.weight(1f)) { open ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).hoverFill(Palette.Inset, Palette.Hover)
                                    .border(1.dp, Palette.Line, RoundedCornerShape(5.dp)).clickable(onClick = open).padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(now[i], color = Palette.TextHi, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                Text("▾", color = Palette.TextLo, fontSize = 12.sp)
                            }
                        }
                    } else {
                        FieldBox(values[i], { values[i] = it; error = null }, Modifier.weight(1f), focusFirst = i == 0, onEnter = {
                            error = onOk(eff())
                        }, onEscape = onClose)
                    }
                }
            }
            val note = error ?: preview(now)
            if (note != null) Text(note, color = if (error != null) Palette.Accent else Palette.TextLo, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SmallButton("Abbrechen", onClose)
                SmallButton(okLabel, { error = onOk(eff()) }, active = true)
            }
        }
    }
}

@Composable
fun FieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusFirst: Boolean = false,
    onEnter: () -> Unit = {},
    onEscape: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    var tf by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (tf.text != value) tf = TextFieldValue(value, TextRange(value.length))
    LaunchedEffect(Unit) { if (focusFirst) focus.requestFocus() }
    BasicTextField(
        value = tf,
        onValueChange = { tf = it; onValueChange(it.text) },
        singleLine = true,
        textStyle = TextStyle(color = Palette.TextHi, fontSize = 13.sp),
        cursorBrush = SolidColor(Palette.Brand),
        modifier = modifier.focusRequester(focus).onPreviewKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (it.key) {
                Key.Enter, Key.NumPadEnter -> { onEnter(); true }
                Key.Escape -> { onEscape(); true }
                else -> false
            }
        },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(Palette.Inset)
                    .border(1.dp, Palette.Line, RoundedCornerShape(5.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
            ) { inner() }
        },
    )
}

/** Eingabe direkt in einer Tabellenzelle. Enter übernimmt, Esc und Fokusverlust brechen ab. */
@Composable
fun CellEdit(initial: String, modifier: Modifier = Modifier, mono: Boolean = false, onDone: (String?) -> Unit) {
    val focus = remember { FocusRequester() }
    var tf by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = tf,
        onValueChange = { tf = it },
        singleLine = true,
        textStyle = TextStyle(color = Palette.TextHi, fontSize = 12.sp, fontFamily = if (mono) FontFamily.Monospace else null),
        cursorBrush = SolidColor(Palette.Brand),
        modifier = modifier.focusRequester(focus)
            .onFocusChanged { if (it.isFocused) seen = true else if (seen) onDone(null) }
            .onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (it.key) {
                    Key.Enter, Key.NumPadEnter -> { onDone(tf.text.trim()); true }
                    Key.Escape -> { onDone(null); true }
                    else -> false
                }
            },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Palette.Inset)
                    .border(1.dp, Palette.Brand, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
            ) { inner() }
        },
    )
}
