package de.hostpress.csstools.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CssColorTest {

    private fun parse(s: String) = CssColor.parse(s) ?: error("not parsed: $s")

    @Test fun hexShortAndLong() {
        assertEquals(CssColor(0x33, 0x33, 0x33), parse("#333").color)
        assertEquals(CssColor(0xa8, 0xa8, 0xa8), parse("#A8A8A8").color)
        assertEquals(ColorFormat.HEX, parse("#333").format)
    }

    @Test fun hexWithAlpha() {
        val c = parse("#0000001a").color
        assertEquals(0.102, c.alpha, 0.001)
        assertEquals("#0000001a", c.toHex())
    }

    @Test fun rgbaLegacyAndModern() {
        val legacy = parse("rgba(0, 0, 0, 0.1)")
        val modern = parse("rgb(0 0 0 / 10%)")
        assertEquals(legacy.color, modern.color)
        assertEquals(ColorFormat.RGB, legacy.format)
        assertEquals("rgba(0, 0, 0, 0.1)", legacy.color.toRgb())
    }

    @Test fun rgbaToHexKeepsAlpha() {
        assertEquals("#0000001a", parse("rgba(0,0,0,.1)").color.toHex())
    }

    @Test fun hslRoundTrip() {
        val c = parse("hsl(0 0% 66%)").color
        assertEquals(CssColor(168, 168, 168), c)
        assertEquals("hsl(0, 0%, 65.9%)", c.toHsl())
        assertEquals(CssColor(255, 0, 0), parse("hsl(0, 100%, 50%)").color)
        assertEquals(CssColor(0, 0, 255), parse("hsla(240deg, 100%, 50%, 1)").color)
    }

    @Test fun namedColors() {
        assertEquals(CssColor(255, 0, 0), parse("Red").color)
        assertEquals(ColorFormat.NAMED, parse("red").format)
        assertEquals("transparent", parse("transparent").color.format(ColorFormat.NAMED))
        assertEquals("rebeccapurple", CssColor(0x66, 0x33, 0x99).format(ColorFormat.NAMED))
    }

    @Test fun shortHexOnlyWhenLossless() {
        assertEquals("#333", CssColor(0x33, 0x33, 0x33).toHex(short = true))
        assertEquals("#a8a8a8", CssColor(0xa8, 0xa8, 0xa8).toHex(short = true))
    }

    @Test fun invalidReturnsNull() {
        assertNull(CssColor.parse("#12"))
        assertNull(CssColor.parse("rgb(1, 2)"))
        assertNull(CssColor.parse("notacolor"))
        assertNull(CssColor.parse("oklch(0.5 0.1 200)"))
    }
}
