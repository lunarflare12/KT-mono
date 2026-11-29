package dev.dd.hcl.psi

import com.intellij.lang.ASTNode
import com.intellij.openapi.util.TextRange
import com.intellij.psi.ContributedReferenceHost
import com.intellij.psi.PsiReference
import com.intellij.psi.impl.source.resolve.reference.ReferenceProvidersRegistry
import com.intellij.psi.tree.TokenSet
import dev.dd.hcl.lang.HclTokenTypes

/**
 * Обращение к переменной: `local.name`, `dependency.vpc.outputs.id`, `var.region[0]`.
 * Путь состоит из имён, разделённых точками, до первого индекса в квадратных скобках.
 */
public class HclTraversal(
    node: ASTNode,
) : HclElementBase(node),
    HclExpression,
    ContributedReferenceHost {
    /** Сегмент пути: имя и его диапазон внутри элемента. */
    public data class Segment(
        val name: String,
        val range: TextRange,
    )

    /** Сегменты до первого индекса или splat-оператора. */
    public val segments: List<Segment>
        get() = collectSegments(skipIndices = false)

    /** Все сегменты-имена пути, индексы `[0]`, `["key"]`, `.0` и splat `[*]`, `.*` пропускаются. */
    public val segmentsSkippingIndices: List<Segment>
        get() = collectSegments(skipIndices = true)

    public val names: List<String>
        get() = segments.map { it.name }

    public val rootName: String?
        get() = node.findChildByType(HclTokenTypes.IDENTIFIER)?.text

    /** Путь без индексов и splat-операторов: его можно разрешить целиком. */
    public val isSimplePath: Boolean
        get() = node.findChildByType(HclTokenTypes.LBRACKET) == null && node.findChildByType(HclTokenTypes.OPERATOR) == null

    /** Ссылки на объявления по сегментам пути добавляют поставщики ссылок плагина. */
    override fun getReferences(): Array<PsiReference> = ReferenceProvidersRegistry.getReferencesFromProviders(this)

    private fun collectSegments(skipIndices: Boolean): List<Segment> {
        val result = mutableListOf<Segment>()
        var expectName = true
        val base = node.startOffset
        for (child in node.getChildren(null)) {
            val type = child.elementType
            val isName = type == HclTokenTypes.IDENTIFIER || (type == HclTokenTypes.NUMBER && !skipIndices)
            when {
                isName -> {
                    if (expectName) {
                        result += Segment(child.text, TextRange.from(child.startOffset - base, child.textLength))
                        expectName = false
                    }
                }

                type == HclTokenTypes.DOT -> {
                    expectName = true
                }

                type in indexTokens -> {
                    if (skipIndices) expectName = false else return result
                }
            }
        }
        return result
    }

    private companion object {
        /** Лексемы индексов и splat-операторов на уровне самого обращения. */
        val indexTokens = TokenSet.create(HclTokenTypes.LBRACKET, HclTokenTypes.RBRACKET, HclTokenTypes.OPERATOR, HclTokenTypes.NUMBER)
    }
}
