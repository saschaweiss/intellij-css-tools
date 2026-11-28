package de.hostpress.csstools.shadow

import de.hostpress.csstools.color.CssColor
import java.util.Locale

/**
 * Parst den Wert von box-shadow / text-shadow rein textbasiert.
 * Textbasiert statt PSI, damit CSS, SCSS und LESS mit derselben Logik laufen.
 *
 * Gibt null zurück, wenn der Wert nicht sicher zerlegbar ist (der Editor bietet dann nichts an).
 */
object ShadowParser {

    private val LENGTH = Regex("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([a-zA-Z]*)$")
    private val LENGTH_FUNCTIONS = setOf("calc", "min", "max", "clamp")
    private val COLOR_FUNCTIONS = setOf("hwb", "lab", "lch", "oklab", "oklch", "color", "color-mix", "light-dark")
    private val COLOR_KEYWORDS = setOf("currentcolor")
    private val UNKNOWN_FUNCTIONS = setOf("var", "env")
    private val IMPORTANT = Regex("\\s*!\\s*important\\s*$", RegexOption.IGNORE_CASE)

    fun parse(value: String, kind: ShadowKind = ShadowKind.BOX): ShadowValue? {
        var text = value.trim().removeSuffix(";").trim()
        val important = IMPORTANT.containsMatchIn(text)
        if (important) text = text.replace(IMPORTANT, "").trim()
        if (text.isEmpty()) return null
        if (text.equals("none", ignoreCase = true)) return ShadowValue.None

        val parts = splitTopLevel(text, ',')
        val shadows = parts.map { parseSingle(it, kind) ?: return null }
        return ShadowValue.Shadows(shadows, important)
    }

    private enum class Role { INSET, LENGTH, COLOR, UNKNOWN }

    private data class Token(val text: String, val role: Role)

    private fun parseSingle(text: String, kind: ShadowKind): Shadow? {
        val raw = splitTopLevel(text, null)
        if (raw.isEmpty()) return null
        val tokens = raw.map { Token(it, classify(it) ?: return null) }

        val inset = tokens.count { it.role == Role.INSET }
        if (inset > 1 || (inset == 1 && !kind.allowsInset)) return null

        val roles = tokens.map { it.role }.toMutableList()
        resolveUnknowns(roles) ?: return null

        val lengthIdx = roles.indices.filter { roles[it] == Role.LENGTH }
        val colorIdx = roles.indices.filter { roles[it] == Role.COLOR }
        if (lengthIdx.size !in 2..kind.maxLengths || colorIdx.size > 1) return null
        if (lengthIdx.last() - lengthIdx.first() + 1 != lengthIdx.size) return null // Längen müssen zusammenhängen

        val lengths = lengthIdx.map { toLength(tokens[it].text) }
        val color = colorIdx.firstOrNull()?.let { toColor(tokens[it].text) }

        return Shadow(
            inset = inset == 1,
            offsetX = lengths[0],
            offsetY = lengths[1],
            blur = lengths.getOrNull(2),
            spread = lengths.getOrNull(3),
            color = color,
            colorFirst = colorIdx.isNotEmpty() && colorIdx.first() < lengthIdx.first(),
        )
    }

    /**
     * Ordnet var()/$x/@x-Token einer Rolle zu:
     * 1. Unbekannte innerhalb des Längenblocks sind Längen.
     * 2. Fehlen Längen (< 2), werden angrenzende Unbekannte zu Längen (erst davor, dann dahinter).
     * 3. Ein verbleibender Unbekannter wird Farbe, wenn noch keine da ist.
     */
    private fun resolveUnknowns(roles: MutableList<Role>): Unit? {
        if (Role.UNKNOWN !in roles) return Unit

        var first = roles.indexOfFirst { it == Role.LENGTH }
        var last = roles.indexOfLast { it == Role.LENGTH }
        if (first >= 0) {
            for (i in first..last) if (roles[i] == Role.UNKNOWN) roles[i] = Role.LENGTH
        } else {
            first = roles.indexOfFirst { it == Role.UNKNOWN }
            roles[first] = Role.LENGTH
            last = first
        }
        while (last - first + 1 < 2) {
            when {
                // zuerst nach vorne erweitern: Offsets stehen vorne, die Farbe meist hinten
                first - 1 >= 0 && roles[first - 1] == Role.UNKNOWN -> roles[--first] = Role.LENGTH
                last + 1 < roles.size && roles[last + 1] == Role.UNKNOWN -> roles[++last] = Role.LENGTH
                else -> return null
            }
        }
        // Steht hinter dem Block noch etwas (die Farbe), gehören Unbekannte direkt davor ebenfalls zu den Längen.
        val colorAfter = roles.drop(last + 1).any { it == Role.UNKNOWN || it == Role.COLOR }
        while (colorAfter && first - 1 >= 0 && roles[first - 1] == Role.UNKNOWN) roles[--first] = Role.LENGTH

        val remaining = roles.indices.filter { roles[it] == Role.UNKNOWN }
        if (remaining.isEmpty()) return Unit
        if (remaining.size == 1 && Role.COLOR !in roles) {
            roles[remaining[0]] = Role.COLOR
            return Unit
        }
        return null
    }

    private fun classify(token: String): Role? {
        val lower = token.lowercase(Locale.ROOT)
        val fn = lower.substringBefore('(', "").takeIf { lower.endsWith(")") }
        return when {
            lower == "inset" -> Role.INSET
            LENGTH.matches(token) -> Role.LENGTH
            fn != null && fn in LENGTH_FUNCTIONS -> Role.LENGTH
            fn != null && fn in UNKNOWN_FUNCTIONS -> Role.UNKNOWN
            token.startsWith("$") || token.startsWith("@") || token.startsWith("#{") -> Role.UNKNOWN
            CssColor.parse(token) != null -> Role.COLOR
            fn != null && fn in COLOR_FUNCTIONS -> Role.COLOR
            lower in COLOR_KEYWORDS -> Role.COLOR
            else -> null
        }
    }

    /** Parst eine einzelne Länge aus einem Eingabefeld ("4px", "-1.5em", "0", "var(--x)"). Sonst null. */
    fun parseLength(text: String): ShadowLength? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val role = classify(t)
        return if (role == Role.LENGTH || role == Role.UNKNOWN) toLength(t) else null
    }

    private fun toLength(text: String): ShadowLength {
        val m = LENGTH.matchEntire(text) ?: return ShadowLength.Raw(text)
        val value = text.dropLast(m.groupValues[2].length).toDouble()
        return ShadowLength.Literal(value, m.groupValues[2].lowercase(Locale.ROOT), original = text)
    }

    private fun toColor(text: String): ShadowColor =
        CssColor.parse(text)?.let { ShadowColor.Parsed(it, original = text) } ?: ShadowColor.Raw(text)

    /**
     * Trennt auf oberster Ebene (nicht in Klammern/Strings/#{}).
     * [separator] = null trennt an Whitespace.
     */
    internal fun splitTopLevel(text: String, separator: Char?): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        var quote: Char? = null
        for (ch in text) {
            when {
                quote != null -> { current.append(ch); if (ch == quote) quote = null }
                ch == '"' || ch == '\'' -> { quote = ch; current.append(ch) }
                ch == '(' || ch == '{' -> { depth++; current.append(ch) }
                ch == ')' || ch == '}' -> { depth--; current.append(ch) }
                depth == 0 && (if (separator == null) ch.isWhitespace() else ch == separator) -> {
                    if (current.isNotBlank()) result += current.toString().trim()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotBlank()) result += current.toString().trim()
        return result
    }
}
