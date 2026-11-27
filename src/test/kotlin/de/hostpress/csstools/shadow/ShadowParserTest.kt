package de.hostpress.csstools.shadow

import de.hostpress.csstools.color.CssColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowParserTest {

    private fun box(s: String) = ShadowParser.parse(s) as? ShadowValue.Shadows ?: error("not parsed: $s")
    private fun single(s: String) = box(s).shadows.single()

    @Test fun simpleShadowFromScreenshot() {
        val s = single("3px 3px 3px rgba(0, 0, 0, 0.1)")
        assertFalse(s.inset)
        assertEquals(ShadowLength.Literal(3.0, "px", "3px"), s.offsetX)
        assertEquals("3px", s.blur!!.text)
        assertNull(s.spread)
        val color = s.color as ShadowColor.Parsed
        assertEquals(CssColor(0, 0, 0, 0.1), color.parsed.color)
    }

    @Test fun fourLengthsWithHexColor() {
        val s = single("0 0 0 1px #a8a8a8")
        assertEquals(0.0, (s.offsetX as ShadowLength.Literal).value, 0.0)
        assertEquals("1px", s.spread!!.text)
        assertEquals("#a8a8a8", s.color!!.text)
    }

    @Test fun insetAnywhereAndColorFirst() {
        val a = single("inset 2px 2px red")
        val b = single("red 2px 2px inset")
        assertTrue(a.inset && b.inset)
        assertTrue(b.colorFirst)
        assertEquals("inset red 2px 2px", ShadowFormatter.format(b))
    }

    @Test fun multipleShadowsWithCommasInsideFunctions() {
        val v = box("0 1px 2px rgba(0,0,0,.2), inset 0 0 0 1px hsl(0 0% 100% / 50%)")
        assertEquals(2, v.shadows.size)
        assertTrue(v.shadows[1].inset)
        assertEquals("rgba(0,0,0,.2)", v.shadows[0].color!!.text)
    }

    @Test fun importantIsKept() {
        val v = box("1px 1px black !important")
        assertTrue(v.important)
        assertEquals("1px 1px black !important", ShadowFormatter.format(v))
    }

    @Test fun none() {
        assertEquals(ShadowValue.None, ShadowParser.parse("none"))
    }

    @Test fun negativeAndDecimalLengths() {
        val s = single("-2px .5em 1.25rem #000")
        assertEquals(-2.0, (s.offsetX as ShadowLength.Literal).value, 0.0)
        assertEquals(0.5, (s.offsetY as ShadowLength.Literal).value, 0.0)
        assertEquals("rem", (s.blur as ShadowLength.Literal).unit)
    }

    @Test fun variablesBecomeRawParts() {
        val css = single("0 var(--y) 4px var(--shadow-color)")
        assertEquals(ShadowLength.Raw("var(--y)"), css.offsetY)
        assertEquals(ShadowColor.Raw("var(--shadow-color)"), css.color)

        val scss = single("\$x \$y 4px \$shadow")
        assertEquals("\$x", scss.offsetX.text)
        assertEquals("\$shadow", scss.color!!.text)

        val colorFirst = single("\$c 1px 1px")
        assertEquals("\$c", colorFirst.color!!.text)
        assertTrue(colorFirst.colorFirst)

        val less = single("@x 2px @c")
        assertEquals("@x", less.offsetX.text)
        assertEquals("@c", less.color!!.text)
    }

    @Test fun calcAndModernColorsAreRaw() {
        val s = single("calc(1px + 2px) 0 oklch(0.5 0.1 200 / 0.3)")
        assertEquals(ShadowLength.Raw("calc(1px + 2px)"), s.offsetX)
        assertEquals(ShadowColor.Raw("oklch(0.5 0.1 200 / 0.3)"), s.color)
    }

    @Test fun textShadowRules() {
        assertTrue(ShadowParser.parse("1px 1px 2px black", ShadowKind.TEXT) is ShadowValue.Shadows)
        assertNull(ShadowParser.parse("1px 1px 2px 3px black", ShadowKind.TEXT))
        assertNull(ShadowParser.parse("inset 1px 1px black", ShadowKind.TEXT))
    }

    @Test fun invalidValuesReturnNull() {
        assertNull(ShadowParser.parse(""))
        assertNull(ShadowParser.parse("1px"))
        assertNull(ShadowParser.parse("1px 2px 3px 4px 5px"))
        assertNull(ShadowParser.parse("1px red 2px"))
        assertNull(ShadowParser.parse("1px 1px red blue"))
        assertNull(ShadowParser.parse("inset inset 1px 1px"))
        assertNull(ShadowParser.parse("1px 1px foo"))
    }

    @Test fun wholeValueWrappedInVarIsNotSupportedYet() {
        assertNull(ShadowParser.parse("var(--wvs-item-box-shadow, 0 0 0 1px #a8a8a8)"))
    }

    @Test fun roundTripKeepsOriginalSpelling() {
        val src = "0 1px 2px rgba(0,0,0,.2), inset 0 0 0 1px #FFF"
        assertEquals(src, ShadowFormatter.format(ShadowParser.parse(src)!!))
    }

    @Test fun editedValuesAreRenderedFresh() {
        val s = single("3px 3px 3px rgba(0, 0, 0, 0.1)")
        val edited = s.copy(offsetX = ShadowLength.Literal(0.0, "px"), spread = ShadowLength.Literal(1.5, "px"))
        assertEquals("0 3px 3px 1.5px rgba(0, 0, 0, 0.1)", ShadowFormatter.format(edited))
    }

    @Test fun spreadWithoutBlurGetsZeroBlur() {
        val s = Shadow(offsetX = ShadowLength.Literal(1.0, "px"), offsetY = ShadowLength.Literal(1.0, "px"),
            spread = ShadowLength.Literal(2.0, "px"))
        assertEquals("1px 1px 0 2px", ShadowFormatter.format(s))
    }
}
