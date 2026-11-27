package de.hostpress.csstools.ui

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.psi.PsiElement
import com.intellij.psi.css.CssDeclaration
import com.intellij.ui.awt.RelativePoint
import de.hostpress.csstools.shadow.ShadowFormatter
import de.hostpress.csstools.shadow.ShadowKind
import de.hostpress.csstools.shadow.ShadowParser
import de.hostpress.csstools.shadow.ShadowValue

/**
 * Gutter-Icon an box-shadow / text-shadow.
 * Stub: zeigt beim Klick das Parse-Ergebnis. Wird im nächsten Schritt durch das Editor-Popup ersetzt.
 */
class ShadowLineMarkerProvider : LineMarkerProvider {

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        if (element.firstChild != null) return null // nur Leaf-Elemente (Vorgabe der Plattform)
        val declaration = element.parent as? CssDeclaration ?: return null
        if (declaration.firstChild !== element) return null
        val kind = ShadowKind.forProperty(declaration.propertyName) ?: return null
        val valueText = declaration.value?.text ?: return null
        val parsed = ShadowParser.parse(valueText, kind) ?: return null

        return LineMarkerInfo(
            element,
            element.textRange,
            AllIcons.Actions.Edit,
            { "Edit ${kind.propertyName}" },
            { mouseEvent, _ ->
                JBPopupFactory.getInstance()
                    .createMessage(describe(parsed))
                    .show(RelativePoint(mouseEvent))
            },
            GutterIconRenderer.Alignment.LEFT,
            { "Edit ${kind.propertyName}" },
        )
    }

    private fun describe(value: ShadowValue): String = when (value) {
        ShadowValue.None -> "none"
        is ShadowValue.Shadows -> "${value.shadows.size} shadow(s): ${ShadowFormatter.format(value)}"
    }
}
