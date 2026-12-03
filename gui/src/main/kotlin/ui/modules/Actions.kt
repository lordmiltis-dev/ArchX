package archx.gui.ui.modules

import archx.gui.ui.components.MenuEntry

/** Das Rechtsklick-Menü für eine Fixture-Auswahl, überall gleich. [order] ist die sichtbare Reihenfolge. */
fun selectionEntries(ctx: ModuleContext, order: List<Int>): List<MenuEntry> {
    val sel = ctx.selection.selected
    val onBank = sel.filter { it in ctx.bank.ids }
    return buildList {
        add(MenuEntry.Title(if (sel.isEmpty()) "Keine Auswahl" else "${sel.size} gewählt"))
        add(MenuEntry.Item("Auf Fader-Fläche legen", enabled = sel.isNotEmpty()) {
            ctx.bank.add(sel)
            ctx.toasts.show("${sel.size} auf der Fader-Fläche")
        })
        if (onBank.isNotEmpty()) add(MenuEntry.Item("Von Fader-Fläche nehmen") { ctx.bank.remove(onBank) })
        add(MenuEntry.Item("Als Gruppe speichern", enabled = sel.isNotEmpty()) {
            val g = ctx.groups.save(sel)
            ctx.toasts.show("${g.name} gespeichert (${sel.size})")
        })
        add(MenuEntry.Divider)
        add(MenuEntry.Item("Alle auswählen", enabled = order.isNotEmpty()) { ctx.selection.replace(order) })
        add(MenuEntry.Item("Auswahl umkehren", enabled = order.isNotEmpty()) { ctx.selection.replace(order.filter { it !in sel }) })
        add(MenuEntry.Item("Auswahl aufheben", enabled = sel.isNotEmpty()) { ctx.selection.clear() })
    }
}
