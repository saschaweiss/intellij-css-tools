package de.hostpress.csstools.color

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Format, in dem eine Farbe im Quelltext stand – wird beim Zurückschreiben beibehalten. */
enum class ColorFormat { HEX, RGB, HSL, NAMED }

/**
 * sRGB-Farbe. r/g/b 0..255, alpha 0..1.
 * Bewusst plattformunabhängig (kein java.awt), damit ohne IDE testbar.
 */
data class CssColor(val r: Int, val g: Int, val b: Int, val alpha: Double = 1.0) {

    init {
        require(r in 0..255 && g in 0..255 && b in 0..255) { "RGB out of range: $r,$g,$b" }
        require(alpha in 0.0..1.0) { "Alpha out of range: $alpha" }
    }

    val isOpaque: Boolean get() = alpha >= 1.0

    /** #rgb/#rrggbb bzw. #rrggbbaa bei Alpha < 1. Kurzform, wenn verlustfrei möglich und [short] = true. */
    fun toHex(short: Boolean = false): String {
        val parts = buildList {
            add(r); add(g); add(b)
            if (!isOpaque) add((alpha * 255).roundToInt())
        }
        val canShorten = short && parts.all { (it shr 4) == (it and 0xF) }
        return if (canShorten) {
            "#" + parts.joinToString("") { (it and 0xF).toString(16) }
        } else {
            "#" + parts.joinToString("") { "%02x".format(it) }
        }
    }

    /** rgb(r, g, b) bzw. rgba(r, g, b, a) – Legacy-Komma-Syntax, wie sie in den meisten Codebasen steht. */
    fun toRgb(): String =
        if (isOpaque) "rgb($r, $g, $b)" else "rgba($r, $g, $b, ${formatNumber(alpha)})"

    fun toHsl(): String {
        val (h, s, l) = toHslComponents()
        val body = "${formatNumber(h)}, ${formatNumber(s)}%, ${formatNumber(l)}%"
        return if (isOpaque) "hsl($body)" else "hsla($body, ${formatNumber(alpha)})"
    }

    /** Ausgabe im gewünschten Format. NAMED fällt auf HEX zurück, wenn es keinen passenden Namen gibt. */
    fun format(format: ColorFormat): String = when (format) {
        ColorFormat.HEX -> toHex()
        ColorFormat.RGB -> toRgb()
        ColorFormat.HSL -> toHsl()
        ColorFormat.NAMED -> NamedColors.nameOf(this) ?: if (isOpaque) toHex() else toRgb()
    }

    fun withAlpha(newAlpha: Double): CssColor = copy(alpha = newAlpha.coerceIn(0.0, 1.0))

    private fun toHslComponents(): Triple<Double, Double, Double> {
        val rf = r / 255.0
        val gf = g / 255.0
        val bf = b / 255.0
        val mx = max(rf, max(gf, bf))
        val mn = min(rf, min(gf, bf))
        val l = (mx + mn) / 2
        val d = mx - mn
        if (d == 0.0) return Triple(0.0, 0.0, round1(l * 100))
        val s = if (l > 0.5) d / (2 - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            rf -> ((gf - bf) / d + (if (gf < bf) 6 else 0))
            gf -> ((bf - rf) / d + 2)
            else -> ((rf - gf) / d + 4)
        } * 60
        return Triple(round1(h), round1(s * 100), round1(l * 100))
    }

    companion object {
        private val HEX = Regex("^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
        private val FUNC = Regex("^(rgba?|hsla?)\\((.*)\\)$", RegexOption.IGNORE_CASE)

        /** Parst hex, rgb[a](), hsl[a]() (Komma- und Leerzeichen-Syntax) und Farbnamen. Sonst null. */
        fun parse(text: String): ParsedColor? {
            val t = text.trim()
            HEX.matchEntire(t)?.let { return ParsedColor(parseHex(it.groupValues[1]), ColorFormat.HEX) }
            FUNC.matchEntire(t)?.let { m ->
                val fn = m.groupValues[1].lowercase(Locale.ROOT)
                val args = splitArgs(m.groupValues[2]) ?: return null
                return when {
                    fn.startsWith("rgb") -> parseRgbArgs(args)?.let { ParsedColor(it, ColorFormat.RGB) }
                    else -> parseHslArgs(args)?.let { ParsedColor(it, ColorFormat.HSL) }
                }
            }
            NamedColors.byName(t)?.let { return ParsedColor(it, ColorFormat.NAMED) }
            return null
        }

        private fun parseHex(h: String): CssColor {
            val full = if (h.length <= 4) h.map { "$it$it" }.joinToString("") else h
            val r = full.substring(0, 2).toInt(16)
            val g = full.substring(2, 4).toInt(16)
            val b = full.substring(4, 6).toInt(16)
            val a = if (full.length == 8) full.substring(6, 8).toInt(16) / 255.0 else 1.0
            return CssColor(r, g, b, round3(a))
        }

        /** Liefert [c1, c2, c3] oder [c1, c2, c3, alpha]; akzeptiert "a, b, c, d" und "a b c / d". */
        private fun splitArgs(body: String): List<String>? {
            val b = body.trim()
            val parts = if (b.contains(',')) {
                b.split(',').map { it.trim() }
            } else {
                val slash = b.split('/')
                if (slash.size > 2) return null
                val main = slash[0].trim().split(Regex("\\s+"))
                if (slash.size == 2) main + slash[1].trim() else main
            }
            return parts.takeIf { it.size == 3 || it.size == 4 }?.takeIf { p -> p.none { it.isEmpty() } }
        }

        private fun parseRgbArgs(a: List<String>): CssColor? {
            val ch = a.take(3).map { parseChannel(it) ?: return null }
            val alpha = if (a.size == 4) parseAlpha(a[3]) ?: return null else 1.0
            return CssColor(ch[0], ch[1], ch[2], alpha)
        }

        private fun parseHslArgs(a: List<String>): CssColor? {
            val h = a[0].removeSuffix("deg").toDoubleOrNull() ?: return null
            val s = a[1].removeSuffix("%").toDoubleOrNull()?.div(100) ?: return null
            val l = a[2].removeSuffix("%").toDoubleOrNull()?.div(100) ?: return null
            val alpha = if (a.size == 4) parseAlpha(a[3]) ?: return null else 1.0
            val (r, g, b) = hslToRgb(((h % 360) + 360) % 360, s.coerceIn(0.0, 1.0), l.coerceIn(0.0, 1.0))
            return CssColor(r, g, b, alpha)
        }

        private fun parseChannel(s: String): Int? =
            if (s.endsWith("%")) s.dropLast(1).toDoubleOrNull()?.let { (it * 2.55).roundToInt().coerceIn(0, 255) }
            else s.toDoubleOrNull()?.roundToInt()?.coerceIn(0, 255)

        private fun parseAlpha(s: String): Double? =
            if (s.endsWith("%")) s.dropLast(1).toDoubleOrNull()?.div(100)?.coerceIn(0.0, 1.0)
            else s.toDoubleOrNull()?.coerceIn(0.0, 1.0)

        private fun hslToRgb(h: Double, s: Double, l: Double): Triple<Int, Int, Int> {
            val c = (1 - abs(2 * l - 1)) * s
            val x = c * (1 - abs((h / 60) % 2 - 1))
            val m = l - c / 2
            val (r1, g1, b1) = when {
                h < 60 -> Triple(c, x, 0.0)
                h < 120 -> Triple(x, c, 0.0)
                h < 180 -> Triple(0.0, c, x)
                h < 240 -> Triple(0.0, x, c)
                h < 300 -> Triple(x, 0.0, c)
                else -> Triple(c, 0.0, x)
            }
            fun ch(v: Double) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
            return Triple(ch(r1), ch(g1), ch(b1))
        }

        private fun round1(v: Double) = (v * 10).roundToInt() / 10.0
        private fun round3(v: Double) = (v * 1000).roundToInt() / 1000.0

        internal fun formatNumber(v: Double): String =
            if (v == v.toLong().toDouble()) v.toLong().toString()
            else "%.3f".format(Locale.ROOT, v).trimEnd('0').trimEnd('.')
    }
}

data class ParsedColor(val color: CssColor, val format: ColorFormat)
