package de.hostpress.csstools.shadow

import de.hostpress.csstools.color.CssColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowEditorModelTest {

    private fun model(css: String, kind: ShadowKind = ShadowKind.BOX) =
        ShadowEditorModel(ShadowParser.parse(css, kind)!!, kind)

    @Test fun untouchedModelWritesOriginalText() {
        val src = "3px 3px 3px rgba(0, 0, 0, 0.1)"
        assertEquals(src, model(src).text())
    }

    @Test fun editOffsetsBlurSpread() {
        val m = model("3px 3px 3px rgba(0, 0, 0, 0.1)")
        m.setOffsetX(ShadowLength.Literal(0.0, "px"))
        m.setOffsetY(ShadowLength.Literal(-2.0, "px"))
        m.setSpread(ShadowLength.Literal(1.0, "px"))
        assertEquals("0 -2px 3px 1px rgba(0, 0, 0, 0.1)", m.text())
    }

    @Test fun insetToggle() {
        val m = model("1px 1px red")
        m.setInset(true)
        assertEquals("inset 1px 1px red", m.text())
        m.setInset(false)
        assertEquals("1px 1px red", m.text())
    }

    @Test fun colorKeepsOriginalFormat() {
        val hex = model("1px 1px #a8a8a8")
        hex.setColor(CssColor(255, 0, 0))
        assertEquals("1px 1px #ff0000", hex.text())

        val rgba = model("1px 1px rgba(0,0,0,.1)")
        rgba.setColor(CssColor(0, 0, 0, 0.5))
        assertEquals("1px 1px rgba(0, 0, 0, 0.5)", rgba.text())

        val none = model("1px 1px")
        none.setColor(CssColor(0, 0, 0, 0.25))
        assertEquals("1px 1px rgba(0, 0, 0, 0.25)", none.text())
    }

    @Test fun multipleShadowsAddRemove() {
        val m = model("1px 1px red, inset 0 0 0 1px blue")
        assertEquals(2, m.count)
        m.index = 1
        m.setSpread(ShadowLength.Literal(2.0, "px"))
        assertEquals("1px 1px red, inset 0 0 0 2px blue", m.text())

        m.addShadow()
        assertEquals(2, m.index)
        assertEquals(3, m.count)
        assertTrue(m.removeShadow())
        assertTrue(m.removeShadow())
        assertFalse(m.removeShadow())
        assertEquals("1px 1px red", m.text())
    }

    @Test fun importantIsPreserved() {
        val m = model("1px 1px red !important")
        m.setOffsetX(ShadowLength.Literal(2.0, "px"))
        assertEquals("2px 1px red !important", m.text())
    }

    @Test fun noneStartsWithDefaultShadow() {
        val m = ShadowEditorModel(ShadowValue.None, ShadowKind.BOX)
        assertEquals("0 2px 4px rgba(0, 0, 0, 0.2)", m.text())
    }

    @Test fun textShadowIgnoresInsetAndSpread() {
        val m = model("1px 1px 2px black", ShadowKind.TEXT)
        m.setInset(true)
        m.setSpread(ShadowLength.Literal(3.0, "px"))
        assertEquals("1px 1px 2px black", m.text())
    }

    @Test fun parseLengthForInputFields() {
        assertEquals(ShadowLength.Literal(4.0, "px", "4px"), ShadowParser.parseLength(" 4px "))
        assertEquals(ShadowLength.Raw("var(--x)"), ShadowParser.parseLength("var(--x)"))
        assertNull(ShadowParser.parseLength("red"))
        assertNull(ShadowParser.parseLength(""))
    }
}
