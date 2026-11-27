package de.hostpress.csstools.shadow

import de.hostpress.csstools.color.CssColor
import de.hostpress.csstools.color.ParsedColor

enum class ShadowKind(val propertyName: String, val maxLengths: Int, val allowsInset: Boolean) {
    BOX("box-shadow", 4, true),
    TEXT("text-shadow", 3, false);

    companion object {
        fun forProperty(name: String): ShadowKind? = entries.firstOrNull { it.propertyName.equals(name.trim(), ignoreCase = true) }
    }
}

/** Längenwert. [Literal] ist im Editor bearbeitbar, [Raw] (calc(), var(), $x, @x …) nur anzeigbar. */
sealed interface ShadowLength {
    val text: String

    data class Literal(val value: Double, val unit: String, private val original: String? = null) : ShadowLength {
        override val text: String get() = original ?: render(value, unit)

        companion object {
            fun render(value: Double, unit: String): String {
                val num = CssColor.formatNumber(value)
                return if (value == 0.0) "0" else num + unit
            }
        }
    }

    data class Raw(override val text: String) : ShadowLength
}

/** Farbwert. [Parsed] ist im Editor bearbeitbar, [Raw] (var(), oklch(), currentcolor …) nur anzeigbar. */
sealed interface ShadowColor {
    val text: String

    data class Parsed(val parsed: ParsedColor, private val original: String? = null) : ShadowColor {
        override val text: String get() = original ?: parsed.color.format(parsed.format)
    }

    data class Raw(override val text: String) : ShadowColor
}

data class Shadow(
    val inset: Boolean = false,
    val offsetX: ShadowLength,
    val offsetY: ShadowLength,
    val blur: ShadowLength? = null,
    val spread: ShadowLength? = null,
    val color: ShadowColor? = null,
    /** true, wenn die Farbe im Quelltext vor den Längen stand – wird beim Schreiben beibehalten. */
    val colorFirst: Boolean = false,
)

sealed interface ShadowValue {
    data object None : ShadowValue
    data class Shadows(val shadows: List<Shadow>, val important: Boolean = false) : ShadowValue
}
