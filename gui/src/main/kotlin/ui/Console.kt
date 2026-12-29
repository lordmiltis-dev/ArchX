package archx.gui.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import archx.gui.panel.Action
import archx.gui.panel.CommandParser
import archx.gui.panel.CommandResult
import archx.gui.panel.ControlTarget
import archx.gui.panel.Cue
import archx.gui.panel.CueClip
import archx.gui.panel.Cuelist
import archx.gui.panel.FixtureGroup
import archx.gui.panel.GrandMaster
import archx.gui.panel.Macro
import archx.gui.panel.ParamGroup
import archx.gui.panel.Place
import archx.gui.panel.Pool
import archx.gui.panel.Preset
import archx.gui.panel.Programmer
import archx.gui.panel.cueNumber
import archx.gui.panel.paste
import archx.gui.panel.parsePercent
import archx.gui.panel.slot
import archx.gui.ui.modules.ModuleContext
import archx.gui.ui.modules.nameAt
import archx.gui.ui.modules.recordCue
import archx.gui.ui.modules.transfer
import archx.gui.ui.modules.undoable
import kotlin.math.roundToInt

/** Vorgewählte Funktion: erst die Taste, dann der Platz, auf den sie wirken soll. */
enum class Verb(val label: String, val hint: String) {
    RECORD("Record", "Tippe auf einen Platz, um ihn zu belegen"),
    COPY("Kopieren", "Tippe an, was du kopieren willst"),
    MOVE("Verschieben", "Tippe an, was du verschieben willst"),
    DELETE("Löschen", "Tippe auf eine Gruppe, ein Preset, eine Cuelist oder ein Makro"),
}

/** Bedienzustand, den alle Felder teilen: vorgewählte Funktion, Parametergruppe und Befehlszeile. */
class ConsoleState {
    var verb: Verb? by mutableStateOf(null)
        private set

    /** Was kopiert oder verschoben wird, sobald es angetippt ist. */
    var source by mutableStateOf<Place?>(null)

    /** Kopierte oder ausgeschnittene Cues. */
    var clip by mutableStateOf<CueClip?>(null)

    val hint: String? get() = if (source != null) "Tippe auf den Platz, auf den es soll" + (if (verb == Verb.MOVE) ". Ist er belegt, wird getauscht" else "") else verb?.hint

    /** Belts und Presets zeigen immer dieselbe Parametergruppe. */
    var param by mutableStateOf(ParamGroup.INTENSITY)

    /** Gruppe, deren Name gerade geändert wird. Pool und Playback-Leiste teilen sich das Fenster. */
    var renameGroup by mutableStateOf<FixtureGroup?>(null)

    var renameCuelist by mutableStateOf<Cuelist?>(null)

    /** Id der gewählten Cuelist. */
    var cuelist by mutableStateOf<Int?>(null)

    /** Die Playback-Leiste zeigt Cuelists oder Gruppen-Master. */
    var groupMasters by mutableStateOf(false)

    /** Gewählte Fixtures hell zeigen. */
    var highlight by mutableStateOf(false)

    /** Regler fächern auf, statt alle gemeinsam zu verschieben. */
    var fan by mutableStateOf(false)

    /** Rechts stehen Effekte statt Werte. */
    var fxBelts by mutableStateOf(false)

    val commandFocus = FocusRequester()
    var text by mutableStateOf(TextFieldValue(""))
    var feedback by mutableStateOf<CommandResult?>(null)
    private val history = ArrayList<String>()
    private var cursor = -1

    fun arm(v: Verb) = choose(if (verb == v) null else v)

    fun choose(v: Verb?, from: Place? = null) { verb = v; source = from }

    /** Kann die vorgewählte Funktion auf diesen Platz wirken? */
    fun armed(p: Place, filled: Boolean): Boolean = when (verb) {
        null -> false
        Verb.RECORD -> true
        Verb.DELETE -> filled
        else -> source?.let { it != p && it.fits(p) } ?: filled
    }

    fun type(s: String) = put(text.text + s)

    fun backspace() = put(text.text.trimEnd().let { t -> if (t.lastOrNull()?.isLetter() == true) t.trimEnd { it.isLetter() } else t.dropLast(1) })

    private fun put(s: String) { text = TextFieldValue(s, TextRange(s.length)); feedback = null }

    fun browse(delta: Int) {
        if (history.isEmpty()) return
        cursor = (if (cursor == -1) history.size else cursor).plus(delta).coerceIn(0, history.size)
        put(history.getOrElse(cursor) { "" })
        if (cursor >= history.size) cursor = -1
    }

    fun run(ctx: ModuleContext) {
        val line = text.text
        if (line.isBlank()) return
        history.remove(line)
        history.add(line)
        cursor = -1
        put("")
        feedback = execute(line, ctx)
    }

    /** Eine Zeile ausführen, ohne die Befehlszeile anzufassen. [remote]: kommt aus dem Netz, darf nicht aufnehmen oder leeren. */
    fun execute(line: String, ctx: ModuleContext, remote: Boolean = false): CommandResult {
        val res = playbackCommand(line, ctx, remote) ?: showCommand(line, ctx, remote) ?: editCommand(line, ctx, remote) ?: ctx.fixtures.associate { ctx.number(it.patchId) to it.patchId }.let { byNumber ->
            // getippt werden Nummern, intern zählen Ids
            fun Set<Int>.numbers() = mapTo(LinkedHashSet()) { ctx.number(it) }
            when (val r = CommandParser.parse(line, byNumber.keys.sorted(), ctx.selection.selected.numbers(), ctx.groups.groups.associate { it.slot to it.ids.numbers() }, ctx.programmer.fixtures.numbers())) {
                is CommandResult.Ok -> r.copy(selection = r.selection?.mapNotNullTo(LinkedHashSet()) { byNumber[it] })
                is CommandResult.Error -> r
            }
        }
        if (res !is CommandResult.Ok) return res
        res.selection?.let { ctx.selection.replace(it) }
        val ids = ctx.selection.selected.toList()
        val (level, delta, to) = Triple(res.level, res.delta, res.spreadTo)
        when {
            delta != null -> ctx.programmer.move(ids, GrandMaster.DIMMER, delta)
            level != null && to != null -> ctx.programmer.spread(ids.filter { ctx.has(it, GrandMaster.DIMMER) }, GrandMaster.DIMMER, level, to)
            level != null -> ids.forEach { ctx.programmer.set(it, GrandMaster.DIMMER, level) }
        }
        return res
    }
}

private val playbackWords = Regex("""(go|release|rel|cue|record cue|rec cue)(?:\s+(\d+(?:[.,]\d+)?))?""")

/** `go 2`, `release`, `cue 3`, `record cue 2.5`. Null, wenn es kein Playback-Befehl ist. */
private fun playbackCommand(line: String, ctx: ModuleContext, remote: Boolean): CommandResult? {
    val m = playbackWords.matchEntire(line.trim().lowercase().replace(Regex("\\s+"), " ")) ?: return null
    val number = m.groupValues[2].replace(',', '.').toFloatOrNull()
    fun ok(text: String) = CommandResult.Ok(null, null, text)
    fun error(text: String) = CommandResult.Error(text)
    val word = m.groupValues[1]
    if (word == "release" && number == null || word == "rel" && number == null) { ctx.playback.releaseAll(); return ok("Alle Cuelists beendet") }
    if (word.endsWith(" cue")) return if (remote) onlyHere else if (recordCue(ctx, ctx.mainList?.slot ?: 1, number)) ok("Cue aufgenommen") else error("Der Programmer ist leer")
    val list = (if (word == "cue" || number == null) ctx.mainList else ctx.cues.lists.firstOrNull { it.slot.toFloat() == number }) ?: return error(if (number == null || word == "cue") "Es gibt noch keine Cuelist" else "Cuelist ${cueNumber(number)} gibt es nicht")
    return when (word) {
        "go" -> { ctx.playback.go(list.id); ok("Go ${list.name}") }
        "cue" -> {
            val cue = list.cues.firstOrNull { it.number == number } ?: return error(if (number == null) "Nach \"cue\" fehlt eine Nummer" else "Cue ${cueNumber(number)} gibt es in ${list.name} nicht")
            ctx.playback.goTo(list.id, cue.id); ok("${list.name}: ${cue.name}")
        }
        else -> { ctx.playback.release(list.id); ok("${list.name} beendet") }
    }
}

private val showWords = Regex("""(blackout|blind|tap|clear|grand|bpm|macro|makro)(?:\s+(\S+))?""")

/** `grand 50`, `blackout on`, `bpm 128`, `clear`, `macro 3`. Gedacht für Makros und OSC, geht aber auch getippt. */
private fun showCommand(line: String, ctx: ModuleContext, remote: Boolean): CommandResult? {
    val m = showWords.matchEntire(line.trim().lowercase()) ?: return null
    val (word, arg) = m.destructured
    fun ok(text: String) = CommandResult.Ok(null, null, text)
    fun switch(now: Boolean): Boolean? = when (arg) { "" -> !now; "on", "an", "1" -> true; "off", "aus", "0" -> false; else -> null }
    val wrong = CommandResult.Error("„$arg“ passt nicht zu $word")
    val gm = ctx.master.gm
    return when (word) {
        "blackout" -> { gm.changeBlackout(switch(gm.blackout) ?: return wrong); ok(if (gm.blackout) "Blackout" else "Blackout aus") }
        "blind" -> { ctx.programmer.changeBlind(switch(ctx.programmer.blind) ?: return wrong); ok(if (ctx.programmer.blind) "Blind" else "Live") }
        "tap" -> { ctx.playback.tap(System.currentTimeMillis()); ok("${ctx.playback.bpm} BPM") }
        "clear" -> if (remote) onlyHere else { ctx.programmer.clear(); ctx.selection.clear(); ok("Programmer geleert") }
        "grand" -> { gm.changeLevel(parsePercent(arg) ?: return wrong); ok("Grand ${(gm.level * 100).roundToInt()} %") }
        "bpm" -> { ctx.playback.changeBpm(arg.toIntOrNull() ?: return wrong); ok("${ctx.playback.bpm} BPM") }
        else -> { val macro = arg.toIntOrNull()?.let(ctx.macros::at) ?: return CommandResult.Error("Makro $arg gibt es nicht"); callMacro(ctx, macro) }
    }
}

private val editWords = Regex("""(copy|move) (group|list|macro|cue) (\d+(?:[.,]\d+)?) ?(?:@|at|to|thru) ?(\d+(?:[.,]\d+)?)""")

/** `undo`, `redo`, `copy cue 1 @ 5`, `move group 2 @ 7`. Aus dem Netz und aus Makros gesperrt. */
private fun editCommand(line: String, ctx: ModuleContext, remote: Boolean): CommandResult? {
    val text = line.trim().lowercase().replace(Regex("\\s+"), " ")
    fun ok(text: String) = CommandResult.Ok(null, null, text)
    fun error(text: String) = CommandResult.Error(text)
    val m = editWords.matchEntire(text)
    if (m == null && text != "undo" && text != "redo") return null
    if (remote || running.isNotEmpty()) return onlyHere
    if (m == null) return (if (text == "undo") ctx.history.undo() else ctx.history.redo())?.let { ok(if (text == "undo") "Zurückgenommen: $it" else "Wiederholt: $it") } ?: error(if (text == "undo") "Nichts zum Zurücknehmen" else "Nichts zum Wiederholen")
    val (verb, what) = m.destructured
    val (from, to) = listOf(3, 4).map { m.groupValues[it].replace(',', '.').toFloat() }
    val move = verb == "move"
    if (from == to) return error("Quelle und Ziel sind gleich")
    if (what == "cue") {
        val list = ctx.mainList ?: return error("Es gibt noch keine Cuelist")
        val cue = list.cues.firstOrNull { it.number == from } ?: return error("Cue ${cueNumber(from)} gibt es in ${list.name} nicht")
        if (to <= 0f || to > 9999f) return error("${cueNumber(to)} ist keine Cue-Nummer")
        ctx.cues.paste(CueClip(list.id, listOf(cue), move), list.id, 0f, to) ?: return error("Cue ${cueNumber(to)} gibt es schon")
        return ok("${cue.name} ist jetzt ${if (move) "" else "auch "}Cue ${cueNumber(to)}")
    }
    val pool = when (what) { "group" -> Pool.GROUP; "list" -> Pool.LIST; else -> Pool.MACRO }
    if (from % 1f != 0f || to % 1f != 0f || to !in 1f..999f) return error("Plätze sind ganze Zahlen von 1 bis 999")
    val a = Place(pool, from.toInt())
    if (nameAt(ctx, a) == null) return error("${pool.one} ${a.slot} gibt es nicht")
    return ok(transfer(ctx, a, Place(pool, to.toInt()), move))
}

/** Makros, die gerade laufen, und wie viele Zeilen dieser Start noch darf. */
private val running = ArrayList<Int>()
private var budget = 0
private const val MACRO_DEPTH = 5
private const val MACRO_LINES = 200

/** Zeile für Zeile. Der erste Fehler bricht alles ab, auch die Makros, die dieses gestartet haben. */
private fun callMacro(ctx: ModuleContext, macro: Macro): CommandResult {
    if (macro.slot in running) return CommandResult.Error("„${macro.name}“ ruft sich selbst auf")
    if (running.size >= MACRO_DEPTH) return CommandResult.Error("Zu viele Makros ineinander")
    if (running.isEmpty()) budget = MACRO_LINES
    running += macro.slot
    try {
        for (line in macro.lines) {
            if (--budget < 0) return CommandResult.Error("Mehr als $MACRO_LINES Befehle auf einmal")
            val r = ctx.console.execute(line, ctx)
            if (r is CommandResult.Error) return CommandResult.Error("„${macro.name}“, $line: ${r.message}")
        }
    } finally { running.removeLast() }
    return CommandResult.Ok(null, null, "Makro ${macro.name}")
}

fun runMacro(ctx: ModuleContext, macro: Macro) { (callMacro(ctx, macro) as? CommandResult.Error)?.let { ctx.toasts.show(it.message, error = true) } }

private val onlyHere = CommandResult.Error("geht nur am Pult")

/**
 * Befehl aus dem Netz: abspielen und Werte setzen geht, aufnehmen und leeren nur am Pult.
 * Makros sind bewusst ausgenommen: ihren Inhalt schreibt nur, wer am Pult sitzt.
 */
fun runRemote(ctx: ModuleContext, line: String) {
    val r = ctx.console.execute(line, ctx, remote = true)
    if (r is CommandResult.Error) ctx.toasts.show("OSC, ${line.take(40)}: ${r.message}", error = true)
}

/** Taste oder Regler an einem Pult, per MIDI oder OSC. */
fun runTarget(ctx: ModuleContext, t: ControlTarget, value: Float) {
    val gm = ctx.master.gm
    val down = value >= 0.5f
    val list = ctx.cues.at(t.slot)
    val group = ctx.groups.at(t.slot)
    when (t.action) {
        Action.GRAND -> gm.changeLevel(value)
        Action.LIST_LEVEL -> list?.let { ctx.playback.setLevel(it.id, value) }
        Action.GROUP_LEVEL -> group?.let { gm.setGroupLevel(it.name, value) }
        Action.GROUP_FLASH -> group?.let { gm.flash(it.name, down) }
        else -> if (down) when (t.action) {
            Action.BLACKOUT -> gm.changeBlackout(!gm.blackout)
            Action.TAP -> ctx.playback.tap(System.currentTimeMillis())
            Action.GO -> ctx.mainList?.let { ctx.playback.go(it.id) }
            Action.LIST_GO -> list?.let { ctx.playback.go(it.id) }
            Action.LIST_BACK -> list?.let { ctx.playback.back(it.id) }
            Action.LIST_STOP -> list?.let { ctx.playback.release(it.id) }
            Action.MACRO -> ctx.macros.at(t.slot)?.let { runMacro(ctx, it) }
            else -> {}
        }
    }
}

/** Clear in Stufen: erst die Vorwahl, dann die Auswahl, dann die Werte im Programmer. */
fun clearStep(ctx: ModuleContext) {
    when {
        ctx.console.verb != null -> ctx.console.choose(null)
        ctx.selection.selected.isNotEmpty() -> ctx.selection.clear()
        ctx.programmer.size > 0 -> {
            val undo = ctx.programmer.clear()
            undoable(ctx, "Programmer geleert", undo)
        }
    }
}

/** Getipptes Zeichen, sonst null. Compose meldet es getrennt vom Tastendruck. */
fun KeyEvent.typedChar(): Char? {
    val e = awtEventOrNull ?: return null
    return e.keyChar.takeIf { e.id == java.awt.event.KeyEvent.KEY_TYPED && !it.isISOControl() && it != java.awt.event.KeyEvent.CHAR_UNDEFINED }
}
