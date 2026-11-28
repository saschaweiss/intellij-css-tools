package de.hostpress.csstools.ui

import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.icons.AllIcons
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiElement
import com.intellij.psi.css.CssDeclaration
import com.intellij.ui.awt.RelativePoint
import de.hostpress.csstools.shadow.ShadowKind
import de.hostpress.csstools.shadow.ShadowParser

/** Gutter-Icon an box-shadow / text-shadow; Klick öffnet den [ShadowEditorPopup]. */
class ShadowLineMarkerProvider : LineMarkerProvider {

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        val declaration = declarationOf(element) ?: return null
        val kind = ShadowKind.forProperty(declaration.propertyName) ?: return null
        val valueText = declaration.value?.text ?: return null
        ShadowParser.parse(valueText, kind) ?: return null

        val tooltip = "Edit ${kind.propertyName}"
        return LineMarkerInfo(
            element,
            element.textRange,
            AllIcons.Actions.Edit,
            { tooltip },
            { mouseEvent, elt -> openEditor(elt, RelativePoint(mouseEvent)) },
            GutterIconRenderer.Alignment.LEFT,
            { tooltip },
        )
    }

    private fun openEditor(element: PsiElement, point: RelativePoint) {
        // Beim Klick neu lesen: der Wert kann sich seit dem Setzen des Markers geändert haben
        val declaration = declarationOf(element) ?: return
        val kind = ShadowKind.forProperty(declaration.propertyName) ?: return
        val value = declaration.value ?: return
        val parsed = ShadowParser.parse(value.text, kind) ?: return
        val project = element.project
        val document = PsiDocumentManager.getInstance(project).getDocument(element.containingFile) ?: return
        ShadowEditorPopup.show(project, document, value.textRange, parsed, kind, point)
    }

    /** Nur das erste Leaf der Deklaration (der Property-Name) bekommt den Marker. */
    private fun declarationOf(element: PsiElement): CssDeclaration? {
        if (element.firstChild != null) return null
        val declaration = element.parent as? CssDeclaration ?: return null
        return declaration.takeIf { it.firstChild === element }
    }
}
