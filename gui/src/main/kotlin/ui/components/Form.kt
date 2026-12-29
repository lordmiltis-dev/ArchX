package archx.gui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import archx.gui.ui.theme.ControlShape
import archx.gui.ui.theme.Geist
import archx.gui.ui.theme.Palette

/**
 * Ein Feld im [FormDialog]. Mit [choices] wird es eine Auswahl statt Texteingabe,
 * die Liste darf von den anderen Feldern abhängen.
 */
class FormField(val label: String, val initial: String, val choices: ((List<String>) -> List<String>)? = null)

/** Kleines Eingabefenster. Liefert [onOk] einen Text, bleibt es offen und zeigt ihn als Fehler. */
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

    Modal(onClose, 400.dp) {
        Text(title, color = Palette.TextHi, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        // kurze Felder stehen paarweise, ein übriges bekommt die ganze Zeile
        for (pair in fields.indices.chunked(2)) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (i in pair) Column(Modifier.weight(1f)) {
                    Text(fields[i].label, color = Palette.TextHi, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    val choices = fields[i].choices?.invoke(values.toList())
                    if (choices != null) {
                        ClickMenu(entries = { choices.map { c -> MenuEntry.Item(c, checked = c == now[i]) { values[i] = c } } }, modifier = Modifier.fillMaxWidth()) { open ->
                            Row(
                                Modifier.fillMaxWidth().height(34.dp).focusRing(ControlShape).clip(ControlShape).hoverFill(Palette.Strip, Palette.Hover).clickable(onClick = open).padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(now[i], color = Palette.TextHi, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Icon(Glyph.ChevronDown, Palette.TextLo)
                            }
                        }
                    } else {
                        FieldBox(values[i], { values[i] = it; error = null }, Modifier.fillMaxWidth(), focusFirst = i == fields.indexOfFirst { it.choices == null }, label = fields[i].label, onEnter = {
                            error = onOk(eff())
                        }, onEscape = onClose)
                    }
                }
            }
        }
        val note = error ?: preview(now)
        if (note != null) Text(note, color = if (error != null) Palette.Danger else Palette.TextLo, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
        Spacer(Modifier.height(20.dp))
        WideButton(okLabel, { error = onOk(eff()) }, primary = true)
        Spacer(Modifier.height(8.dp))
        WideButton("Abbrechen", onClose)
    }
}

@Composable
fun FieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusFirst: Boolean = false,
    placeholder: String = "",
    label: String = placeholder,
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
        textStyle = TextStyle(color = Palette.TextHi, fontSize = 14.sp, fontFamily = Geist),
        cursorBrush = SolidColor(Palette.Brand),
        modifier = modifier.semantics { contentDescription = label }.focusRequester(focus).onPreviewKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (it.key) {
                Key.Enter, Key.NumPadEnter -> { onEnter(); true }
                Key.Escape -> { onEscape(); true }
                else -> false
            }
        },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(34.dp).clip(ControlShape).background(Palette.Strip).padding(horizontal = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, color = Palette.TextLo, fontSize = 14.sp, maxLines = 1)
                inner()
            }
        },
    )
}

/** Eingabe direkt in einer Tabellenzelle. Enter übernimmt, Esc und Fokusverlust brechen ab. */
@Composable
fun CellEdit(initial: String, modifier: Modifier = Modifier, mono: Boolean = false, append: Boolean = false, onDone: (String?) -> Unit) {
    val focus = remember { FocusRequester() }
    var tf by remember { mutableStateOf(TextFieldValue(initial, TextRange(if (append) initial.length else 0, initial.length))) }
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = tf,
        onValueChange = { tf = it },
        singleLine = true,
        textStyle = TextStyle(color = Palette.TextHi, fontSize = 12.sp, fontFamily = Geist),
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
                Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Palette.Popup)
                    .border(1.dp, Palette.Brand, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
            ) { inner() }
        },
    )
}
