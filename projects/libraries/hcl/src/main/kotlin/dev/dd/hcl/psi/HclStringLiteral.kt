package dev.dd.hcl.psi

import com.intellij.openapi.util.TextRange
import com.intellij.psi.ContributedReferenceHost
import com.intellij.psi.PsiReference
import com.intellij.psi.impl.source.resolve.reference.ReferenceProvidersRegistry
import com.intellij.psi.impl.source.tree.LazyParseablePsiElement
import com.intellij.psi.tree.IElementType
import dev.dd.common.HclEscapes
import dev.dd.hcl.lang.HclTokenTypes

/** Часть шаблона строки. */
public sealed interface TemplatePart {
    /** Обычный текст с уже раскрытыми escape-последовательностями. */
    public data class Text(
        val value: String,
    ) : TemplatePart

    /** Интерполяция `${expression}`. */
    public data class Interpolation(
        val expression: HclExpression?,
    ) : TemplatePart

    /** Директива `%{...}`, значение которой статически не вычисляется. */
    public data object Directive : TemplatePart
}

/** Строка в кавычках или heredoc. Содержимое разбирается лениво, интерполяции становятся настоящим PSI. */
public class HclStringLiteral(
    type: IElementType,
    text: CharSequence?,
) : LazyParseablePsiElement(type, text),
    HclExpression,
    ContributedReferenceHost {
    public val isHeredoc: Boolean
        get() = elementType == HclTokenTypes.HEREDOC

    public val parts: List<TemplatePart>
        get() =
            node.getChildren(null).mapNotNull { child ->
                val psi = child.psi
                when {
                    child.elementType == HclTokenTypes.TEMPLATE_TEXT -> TemplatePart.Text(HclEscapes.unescape(child.text, !isHeredoc))
                    psi is HclTemplateSegment && psi.isInterpolation -> TemplatePart.Interpolation(psi.expression)
                    psi is HclTemplateSegment -> TemplatePart.Directive
                    else -> null
                }
            }

    /** Значение строки без интерполяций или null, если в ней есть шаблоны. */
    public val literalValue: String?
        get() {
            val textParts = parts.map { it as? TemplatePart.Text ?: return null }
            return textParts.joinToString("") { it.value }
        }

    /** Диапазон содержимого без кавычек или заголовка и терминатора heredoc. */
    public val contentRange: TextRange
        get() {
            val children = node.getChildren(null)
            val first = children.firstOrNull()
            val last = children.lastOrNull()
            val start = if (first != null && first.elementType in openers) first.textLength else 0
            val end = if (last != null && last !== first && last.elementType in closers) textLength - last.textLength else textLength
            return TextRange(start, maxOf(start, end))
        }

    /** Ссылки-пути на файлы добавляют поставщики ссылок плагина. */
    override fun getReferences(): Array<PsiReference> = ReferenceProvidersRegistry.getReferencesFromProviders(this)

    override fun getReference(): PsiReference? = references.firstOrNull()

    override fun toString(): String = "HclStringLiteral"

    private companion object {
        val openers = setOf(HclTokenTypes.QUOTE, HclTokenTypes.HEREDOC_HEADER)
        val closers = setOf(HclTokenTypes.QUOTE, HclTokenTypes.HEREDOC_END)
    }
}
