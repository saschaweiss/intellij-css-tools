package de.hostpress.csstools.shadow

/** Schreibt ein [ShadowValue] zurück in CSS-Text. Unveränderte Teile behalten ihre Originalschreibweise. */
object ShadowFormatter {

    fun format(value: ShadowValue): String = when (value) {
        ShadowValue.None -> "none"
        is ShadowValue.Shadows ->
            value.shadows.joinToString(", ") { format(it) } + if (value.important) " !important" else ""
    }

    fun format(shadow: Shadow): String {
        val lengths = listOfNotNull(
            shadow.offsetX,
            shadow.offsetY,
            shadow.blur ?: shadow.spread?.let { ShadowLength.Literal(0.0, "") },
            shadow.spread,
        ).joinToString(" ") { it.text }

        val parts = buildList {
            if (shadow.inset) add("inset")
            if (shadow.colorFirst) shadow.color?.let { add(it.text) }
            add(lengths)
            if (!shadow.colorFirst) shadow.color?.let { add(it.text) }
        }
        return parts.joinToString(" ")
    }
}
