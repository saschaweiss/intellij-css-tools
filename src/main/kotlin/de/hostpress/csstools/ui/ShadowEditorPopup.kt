package de.hostpress.csstools.ui

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.ui.popup.JBPopupListener
import com.intellij.openapi.ui.popup.LightweightWindowEvent
import com.intellij.openapi.util.TextRange
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.JBColor
import com.intellij.ui.awt.RelativePoint
import com.intellij.ui.colorpicker.ColorPickerBuilder
import com.intellij.ui.picker.ColorListener
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import com.intellij.util.ui.JBUI
import de.hostpress.csstools.color.CssColor
import de.hostpress.csstools.shadow.ShadowColor
import de.hostpress.csstools.shadow.ShadowEditorModel
import de.hostpress.csstools.shadow.ShadowKind
import de.hostpress.csstools.shadow.ShadowLength
import de.hostpress.csstools.shadow.ShadowParser
import de.hostpress.csstools.shadow.ShadowValue
import java.awt.AWTEvent
import java.awt.BorderLayout
import java.awt.Color
import java.awt.FlowLayout
import java.awt.Graphics
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent
import javax.swing.ButtonGroup
import javax.swing.DefaultComboBoxModel
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JSlider
import javax.swing.JToggleButton
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Popup-Editor für box-shadow / text-shadow.
 *
 * Jede Änderung wird sofort ins Dokument geschrieben. Alle Schreibvorgänge eines Popups
 * laufen unter derselben Command-Group-ID und sind damit EIN Undo-Schritt.
 */
class ShadowEditorPopup private constructor(
    private val project: Project,
    private val document: Document,
    valueRange: TextRange,
    initial: ShadowValue,
    private val kind: ShadowKind,
) {
    private val model = ShadowEditorModel(initial, kind)
    private val startOffset = valueRange.startOffset
    private var writtenText = document.getText(valueRange)
    private val commandGroup = "csstools.shadow.${System.nanoTime()}"
    private var popup: JBPopup? = null

    private lateinit var content: JComponent

    /**
     * Farb-Picker wird INLINE im Popup angezeigt (kein zweites Popup).
     * Ein verschachteltes Popup hat das Shadow-Popup beim Farbwählen geschlossen.
     */
    private val pickerHolder = JPanel(BorderLayout())
    private var pickerComponent: JComponent? = null

    /** Klick ins Shadow-Popup außerhalb von Picker und Farbfeld klappt den Picker zu. */
    private val collapsePickerOnClick = AWTEventListener { event ->
        val e = event as? MouseEvent ?: return@AWTEventListener
        val picker = pickerComponent ?: return@AWTEventListener
        if (e.id != MouseEvent.MOUSE_PRESSED) return@AWTEventListener
        val source = e.component ?: return@AWTEventListener
        if (!SwingUtilities.isDescendingFrom(source, content)) return@AWTEventListener
        if (SwingUtilities.isDescendingFrom(source, picker)) return@AWTEventListener
        if (SwingUtilities.isDescendingFrom(source, colorButton)) return@AWTEventListener // Button toggelt selbst
        hidePicker()
    }

    /** Unterdrückt Rückkopplung, während Felder programmgesteuert befüllt werden. */
    private var updatingUi = false

    // --- Komponenten ---
    private val shadowSelector = ComboBox<String>()
    private val addButton = JButton("+")
    private val removeButton = JButton("−")
    private val outsetButton = JToggleButton("Outset")
    private val insetButton = JToggleButton("Inset")
    private val xField = JBTextField(6)
    private val yField = JBTextField(6)
    private val pad = OffsetPad { x, y -> onPadMoved(x, y) }
    private val blurField = JBTextField(6)
    private val blurSlider = JSlider()
    private val spreadField = JBTextField(6)
    private val spreadSlider = JSlider()
    private val colorButton = JButton()
    private val colorRawLabel = JBLabel()

    private fun buildPanel(): JComponent {
        ButtonGroup().apply { add(outsetButton); add(insetButton) }
        outsetButton.addActionListener { if (!updatingUi) change { model.setInset(false) } }
        insetButton.addActionListener { if (!updatingUi) change { model.setInset(true) } }

        shadowSelector.addActionListener {
            if (!updatingUi && shadowSelector.selectedIndex >= 0) {
                model.index = shadowSelector.selectedIndex
                refresh(resetPad = true)
            }
        }
        addButton.toolTipText = "Add shadow"
        removeButton.toolTipText = "Remove shadow"
        addButton.addActionListener { change { model.addShadow() }; refresh(resetPad = true) }
        removeButton.addActionListener { if (model.removeShadow()) { write(); refresh(resetPad = true) } }

        bindLengthField(xField) { model.setOffsetX(it ?: return@bindLengthField) }
        bindLengthField(yField) { model.setOffsetY(it ?: return@bindLengthField) }
        bindLengthField(blurField, allowEmpty = true) { model.setBlur(it) }
        bindLengthField(spreadField, allowEmpty = true) { model.setSpread(it) }
        bindSlider(blurSlider, { model.current.blur }) { model.setBlur(it) }
        bindSlider(spreadSlider, { model.current.spread }) { model.setSpread(it) }

        colorButton.isFocusPainted = false
        colorButton.addActionListener { togglePicker() }

        val selectorRow = JPanel(FlowLayout(FlowLayout.LEFT, JBUI.scale(4), 0)).apply {
            add(shadowSelector); add(addButton); add(removeButton)
        }
        val typeRow = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { add(outsetButton); add(insetButton) }
        val offsetFields = FormBuilder.createFormBuilder()
            .addLabeledComponent("X offset", xField)
            .addLabeledComponent("Y offset", yField)
            .panel
        val offsetRow = JPanel(BorderLayout(JBUI.scale(12), 0)).apply {
            add(offsetFields, BorderLayout.WEST)
            add(pad, BorderLayout.EAST)
        }
        val colorRow = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { add(colorButton); add(colorRawLabel) }

        val form = FormBuilder.createFormBuilder()
            .addLabeledComponent("Shadow", selectorRow)
        if (kind.allowsInset) form.addLabeledComponent("Type", typeRow)
        form.addComponent(offsetRow)
            .addLabeledComponent("Blur", row(blurField, blurSlider))
        if (kind == ShadowKind.BOX) form.addLabeledComponent("Spread", row(spreadField, spreadSlider))
        form.addLabeledComponent("Color", colorRow)
        form.addComponent(pickerHolder)

        return form.panel.apply { border = JBUI.Borders.empty(10) }
    }

    private fun row(field: JComponent, slider: JSlider) = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
        add(field, BorderLayout.WEST)
        add(slider, BorderLayout.CENTER)
    }

    // --- Model -> UI ---

    private fun refresh(resetPad: Boolean = false) {
        updatingUi = true
        try {
            shadowSelector.model = DefaultComboBoxModel(Array(model.count) { "Shadow ${it + 1}" })
            shadowSelector.selectedIndex = model.index
            shadowSelector.isEnabled = model.count > 1
            removeButton.isEnabled = model.count > 1

            val s = model.current
            outsetButton.isSelected = !s.inset
            insetButton.isSelected = s.inset

            setField(xField, s.offsetX)
            setField(yField, s.offsetY)
            setField(blurField, s.blur)
            setField(spreadField, s.spread)

            val x = s.offsetX as? ShadowLength.Literal
            val y = s.offsetY as? ShadowLength.Literal
            pad.isEnabled = x != null && y != null
            if (x != null && y != null) {
                pad.step = ShadowEditorModel.stepFor(x.unit)
                if (resetPad) pad.resetRange(x.value, y.value) else pad.setValues(x.value, y.value)
            }
            updateSlider(blurSlider, s.blur, min = 0.0, resetRange = resetPad)
            updateSlider(spreadSlider, s.spread, min = null, resetRange = resetPad)
            updateColor(s.color)
        } finally {
            updatingUi = false
        }
    }

    private fun setField(field: JBTextField, length: ShadowLength?) {
        val text = length?.text.orEmpty()
        if (field.text != text) field.text = text
        field.isEditable = length !is ShadowLength.Raw
        field.foreground = JBColor.foreground()
    }

    private fun updateSlider(slider: JSlider, length: ShadowLength?, min: Double?, resetRange: Boolean) {
        val literal = length as? ShadowLength.Literal
        slider.isEnabled = length == null || literal != null
        val unit = literal?.unit ?: unitOf(model.current.offsetX)
        val step = ShadowEditorModel.stepFor(unit)
        val value = ((literal?.value ?: 0.0) / step).roundToInt()
        if (resetRange || value !in slider.minimum..slider.maximum) {
            val span = max(50, abs(value) * 2)
            slider.minimum = if (min != null) 0 else -span
            slider.maximum = span
        }
        slider.value = value
    }

    private fun updateColor(color: ShadowColor?) {
        when (color) {
            is ShadowColor.Parsed -> {
                val c = color.parsed.color
                colorButton.isVisible = true
                colorButton.icon = ColorSwatchIcon(Color(c.r, c.g, c.b, (c.alpha * 255).roundToInt()))
                colorButton.text = color.text
                colorRawLabel.text = ""
            }
            is ShadowColor.Raw -> {
                colorButton.isVisible = false
                colorRawLabel.text = color.text
            }
            null -> {
                colorButton.isVisible = true
                colorButton.icon = null
                colorButton.text = "Set color…"
                colorRawLabel.text = ""
            }
        }
    }

    // --- UI -> Model ---

    private fun bindLengthField(field: JBTextField, allowEmpty: Boolean = false, set: (ShadowLength?) -> Unit) {
        field.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(e: DocumentEvent) {
                if (updatingUi || !field.isEditable) return
                val text = field.text.trim()
                val length = if (text.isEmpty() && allowEmpty) null else ShadowParser.parseLength(text)
                if (length == null && !(text.isEmpty() && allowEmpty)) {
                    field.foreground = JBColor.RED
                    return
                }
                field.foreground = JBColor.foreground()
                change { set(length) }
                refreshPadAndSliders()
            }
        })
    }

    private fun bindSlider(slider: JSlider, get: () -> ShadowLength?, set: (ShadowLength) -> Unit) {
        slider.addChangeListener {
            if (updatingUi || !slider.isEnabled) return@addChangeListener
            val unit = (get() as? ShadowLength.Literal)?.unit ?: unitOf(model.current.offsetX)
            val value = slider.value * ShadowEditorModel.stepFor(unit)
            change { set(ShadowLength.Literal(value, unit)) }
            refresh()
        }
    }

    private fun onPadMoved(x: Double, y: Double) {
        if (updatingUi) return
        val ux = unitOf(model.current.offsetX)
        val uy = unitOf(model.current.offsetY)
        change {
            model.setOffsetX(ShadowLength.Literal(x, ux))
            model.setOffsetY(ShadowLength.Literal(y, uy))
        }
        refresh()
    }

    private fun refreshPadAndSliders() {
        // Felder nicht neu befüllen, damit der Cursor beim Tippen nicht springt
        updatingUi = true
        try {
            val s = model.current
            val x = s.offsetX as? ShadowLength.Literal
            val y = s.offsetY as? ShadowLength.Literal
            if (x != null && y != null) pad.setValues(x.value, y.value)
            updateSlider(blurSlider, s.blur, min = 0.0, resetRange = false)
            updateSlider(spreadSlider, s.spread, min = null, resetRange = false)
        } finally {
            updatingUi = false
        }
    }

    private fun togglePicker() {
        if (pickerComponent != null) hidePicker() else showPicker()
    }

    /** Baut den Farb-Picker der IDE (gleiche Komponenten wie bei "Change color") direkt ins Popup. */
    private fun showPicker() {
        val current = (model.current.color as? ShadowColor.Parsed)?.parsed?.color ?: CssColor(0, 0, 0, 0.2)
        val initial = Color(current.r, current.g, current.b, (current.alpha * 255).roundToInt())
        val listener = ColorListener { chosen, _ ->
            // auf 2 Nachkommastellen, passend zur %-Anzeige im Picker (25 % -> 0.25 statt 0.255)
            val alpha = (chosen.alpha / 255.0 * 100).roundToInt() / 100.0
            val color = CssColor(chosen.red, chosen.green, chosen.blue, alpha)
            if (color == (model.current.color as? ShadowColor.Parsed)?.parsed?.color) return@ColorListener
            change { model.setColor(color) }
            refresh()
        }
        val picker = ColorPickerBuilder(true, true)
            .setOriginalColor(initial)
            .addSaturationBrightnessComponent()
            .addColorAdjustPanel()
            .addColorValuePanel()
            .addColorListener(listener, true)
            .build()
            .content
        pickerComponent = picker
        pickerHolder.add(picker, BorderLayout.CENTER)
        relayout()
    }

    private fun hidePicker() {
        pickerComponent = null
        pickerHolder.removeAll()
        relayout()
    }

    private fun relayout() {
        pickerHolder.revalidate()
        pickerHolder.repaint()
        popup?.pack(true, true)
    }

    private fun unitOf(length: ShadowLength): String =
        (length as? ShadowLength.Literal)?.unit?.takeIf { it.isNotEmpty() } ?: "px"

    // --- Schreiben ---

    /** Führt [change] am Modell aus und schreibt das Ergebnis ins Dokument. */
    private fun change(block: () -> Unit) {
        block()
        write()
    }

    private fun write() {
        val newText = model.text()
        if (newText == writtenText) return
        val range = TextRange(startOffset, startOffset + writtenText.length)
        if (range.endOffset > document.textLength || document.getText(range) != writtenText) {
            // Dokument wurde außerhalb des Popups geändert – lieber schließen als falsch schreiben
            popup?.cancel()
            return
        }
        WriteCommandAction.runWriteCommandAction(project, "Edit ${kind.propertyName}", commandGroup, {
            document.replaceString(range.startOffset, range.endOffset, newText)
        })
        writtenText = newText
    }

    private fun show(point: RelativePoint) {
        val panel = buildPanel()
        content = panel
        refresh(resetPad = true)
        val p = JBPopupFactory.getInstance()
            .createComponentPopupBuilder(panel, xField)
            .setTitle(kind.propertyName)
            .setRequestFocus(true)
            .setFocusable(true)
            .setMovable(true)
            .setResizable(false)
            .setCancelOnClickOutside(true)
            .setCancelOnWindowDeactivation(false)
            .setCancelOnOtherWindowOpen(false)
            .addListener(object : JBPopupListener {
                override fun onClosed(event: LightweightWindowEvent) {
                    Toolkit.getDefaultToolkit().removeAWTEventListener(collapsePickerOnClick)
                }
            })
            .createPopup()
        popup = p
        Toolkit.getDefaultToolkit().addAWTEventListener(collapsePickerOnClick, AWTEvent.MOUSE_EVENT_MASK)
        p.show(point)
    }

    /** Farbfeld-Icon mit Schachbrett hinter transparenten Farben. */
    private class ColorSwatchIcon(private val color: Color) : Icon {
        private val size = JBUI.scale(14)
        override fun getIconWidth() = size
        override fun getIconHeight() = size
        override fun paintIcon(c: java.awt.Component?, g: Graphics, x: Int, y: Int) {
            val half = size / 2
            g.color = Color.WHITE
            g.fillRect(x, y, size, size)
            g.color = Color.LIGHT_GRAY
            g.fillRect(x, y, half, half)
            g.fillRect(x + half, y + half, size - half, size - half)
            g.color = color
            g.fillRect(x, y, size, size)
            g.color = JBColor.border()
            g.drawRect(x, y, size - 1, size - 1)
        }
    }

    companion object {
        fun show(
            project: Project,
            document: Document,
            valueRange: TextRange,
            value: ShadowValue,
            kind: ShadowKind,
            point: RelativePoint,
        ) {
            ShadowEditorPopup(project, document, valueRange, value, kind).show(point)
        }
    }
}
