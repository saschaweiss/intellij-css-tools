package de.hostpress.csstools.shadow

import de.hostpress.csstools.color.ColorFormat
import de.hostpress.csstools.color.CssColor
import de.hostpress.csstools.color.ParsedColor

/**
 * Zustand des Shadow-Editors, unabhängig von Swing und der IDE (testbar).
 * Die UI ruft nur die set-Methoden auf und schreibt danach [text] in das Dokument.
 */
class ShadowEditorModel(initial: ShadowValue, val kind: ShadowKind) {

    private val shadows: MutableList<Shadow>
    private val important: Boolean

    init {
        when (initial) {
            is ShadowValue.Shadows -> {
                shadows = initial.shadows.toMutableList()
                important = initial.important
            }
            ShadowValue.None -> {
                shadows = mutableListOf(defaultShadow())
                important = false
            }
        }
    }

    var index: Int = 0
        set(value) {
            require(value in shadows.indices) { "Shadow index out of range: $value" }
            field = value
        }

    val count: Int get() = shadows.size
    val current: Shadow get() = shadows[index]

    fun setInset(inset: Boolean) = update { it.copy(inset = inset && kind.allowsInset) }
    fun setOffsetX(length: ShadowLength) = update { it.copy(offsetX = length) }
    fun setOffsetY(length: ShadowLength) = update { it.copy(offsetY = length) }
    fun setBlur(length: ShadowLength?) = update { it.copy(blur = length) }
    fun setSpread(length: ShadowLength?) = update { if (kind == ShadowKind.BOX) it.copy(spread = length) else it }

    /** Neue Farbe; das bisherige Format (hex/rgb/hsl/Name) bleibt erhalten. Ohne bisherige Farbe: rgb(a). */
    fun setColor(color: CssColor) = update {
        val format = (it.color as? ShadowColor.Parsed)?.parsed?.format ?: ColorFormat.RGB
        it.copy(color = ShadowColor.Parsed(ParsedColor(color, format)))
    }

    /** Fügt eine Kopie des aktuellen Schattens hinten an und wählt sie aus. */
    fun addShadow() {
        shadows += current
        index = shadows.lastIndex
    }

    /** Entfernt den aktuellen Schatten; der letzte verbleibende Schatten kann nicht entfernt werden. */
    fun removeShadow(): Boolean {
        if (shadows.size <= 1) return false
        shadows.removeAt(index)
        index = index.coerceAtMost(shadows.lastIndex)
        return true
    }

    fun text(): String = ShadowFormatter.format(ShadowValue.Shadows(shadows, important))

    private fun update(transform: (Shadow) -> Shadow) {
        shadows[index] = transform(shadows[index])
    }

    companion object {
        fun defaultShadow() = Shadow(
            offsetX = ShadowLength.Literal(0.0, "px"),
            offsetY = ShadowLength.Literal(2.0, "px"),
            blur = ShadowLength.Literal(4.0, "px"),
            color = ShadowColor.Parsed(ParsedColor(CssColor(0, 0, 0, 0.2), ColorFormat.RGB)),
        )

        /** Schrittweite für Slider/Pad: ganze Pixel, bei relativen Einheiten Zehntel. */
        fun stepFor(unit: String): Double = if (unit == "px" || unit.isEmpty()) 1.0 else 0.1
    }
}
