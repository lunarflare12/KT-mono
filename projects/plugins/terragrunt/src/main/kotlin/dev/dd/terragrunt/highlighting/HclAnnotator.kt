package dev.dd.terragrunt.highlighting

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.psi.PsiElement
import dev.dd.hcl.lang.HclColors
import dev.dd.hcl.lang.HclTokenTypes
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclLiteral
import dev.dd.hcl.psi.HclObjectKey
import dev.dd.hcl.psi.HclTraversal

/** Смысловая подсветка: типы блоков, имена атрибутов, функции, корневые пространства имён, скобки интерполяций. */
class HclAnnotator : Annotator {
    private val rootKeywords = setOf("local", "include", "dependency", "var", "module", "data", "each", "count", "path", "self")
    private val templateBraces = setOf(HclTokenTypes.INTERPOLATION_START, HclTokenTypes.DIRECTIVE_START, HclTokenTypes.TEMPLATE_END)

    override fun annotate(
        element: PsiElement,
        holder: AnnotationHolder,
    ) {
        val key = attributesFor(element) ?: return
        holder.newSilentAnnotation(HighlightSeverity.INFORMATION).textAttributes(key).create()
    }

    private fun attributesFor(element: PsiElement): TextAttributesKey? {
        val type = element.node.elementType
        if (type in templateBraces) return HclColors.TEMPLATE_BRACES
        if (type != HclTokenTypes.IDENTIFIER) return null
        return when (val parent = element.parent) {
            is HclBlock -> if (parent.typeIdentifier == element) HclColors.BLOCK_TYPE else null
            is HclAttribute, is HclObjectKey -> HclColors.ATTRIBUTE
            is HclFunctionCall -> HclColors.FUNCTION_CALL
            is HclLiteral -> HclColors.KEYWORD
            is HclTraversal -> if (parent.firstChild == element && element.text in rootKeywords) HclColors.KEYWORD else null
            else -> null
        }
    }
}
