package de.hostpress.csstools.ui

import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JComponent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 2D-Fläche für X/Y-Offset wie in den Chrome DevTools.
 * Mitte = 0/0, Rand = ±[range]. Ziehen setzt beide Werte, gerundet auf [step].
 */
class OffsetPad(private val onChange: (x: Double, y: Double) -> Unit) : JComponent() {

    var x = 0.0
        private set
    var y = 0.0
        private set
    var range = 20.0
        private set
    var step = 1.0

    init {
        preferredSize = JBUI.size(120, 120)
        minimumSize = preferredSize
        val mouse = object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) = drag(e)
            override fun mouseDragged(e: MouseEvent) = drag(e)
        }
        addMouseListener(mouse)
        addMouseMotionListener(mouse)
    }

    /** Setzt die Werte von außen (z. B. aus den Textfeldern), ohne [onChange] auszulösen. */
    fun setValues(newX: Double, newY: Double) {
        x = newX
        y = newY
        range = max(range, max(abs(x), abs(y)) * 1.25)
        repaint()
    }

    fun resetRange(newX: Double, newY: Double) {
        range = max(20.0 * step, max(abs(newX), abs(newY)) * 2)
        setValues(newX, newY)
    }

    private fun drag(e: MouseEvent) {
        if (!isEnabled) return
        val half = width / 2.0
        val halfH = height / 2.0
        fun toValue(px: Double, center: Double) =
            (((px - center) / center * range) / step).roundToInt() * step
        x = toValue(e.x.toDouble().coerceIn(0.0, width.toDouble()), half)
        y = toValue(e.y.toDouble().coerceIn(0.0, height.toDouble()), halfH)
        repaint()
        onChange(x, y)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val w = width
            val h = height
            g2.color = UIUtil.getTextFieldBackground()
            g2.fillRoundRect(0, 0, w - 1, h - 1, JBUI.scale(6), JBUI.scale(6))
            g2.color = JBColor.border()
            g2.drawRoundRect(0, 0, w - 1, h - 1, JBUI.scale(6), JBUI.scale(6))

            g2.stroke = BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, floatArrayOf(2f, 3f), 0f)
            g2.color = JBColor.GRAY
            g2.drawLine(w / 2, 0, w / 2, h)
            g2.drawLine(0, h / 2, w, h / 2)

            val cx = (w / 2.0 + x / range * (w / 2.0)).roundToInt()
            val cy = (h / 2.0 + y / range * (h / 2.0)).roundToInt()
            g2.stroke = BasicStroke(1.5f)
            g2.color = DOT_COLOR.withAlpha(if (isEnabled) 90 else 40)
            g2.drawLine(w / 2, h / 2, cx, cy)
            val r = JBUI.scale(6)
            g2.color = if (isEnabled) DOT_COLOR else JBColor.GRAY
            g2.fillOval(cx - r, cy - r, r * 2, r * 2)
        } finally {
            g2.dispose()
        }
    }

    private fun Color.withAlpha(a: Int) = Color(red, green, blue, a)

    private companion object {
        val DOT_COLOR = JBColor(Color(0x3574F0), Color(0x548AF7))
    }
}
