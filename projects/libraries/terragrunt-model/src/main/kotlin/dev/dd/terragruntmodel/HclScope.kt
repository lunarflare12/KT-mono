package dev.dd.terragruntmodel

import com.intellij.openapi.util.RecursionManager
import com.intellij.psi.PsiElement
import dev.dd.hcl.psi.HclExpression
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclLiteral
import dev.dd.hcl.psi.HclObject
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTraversal

/**
 * Результат разрешения пути.
 * @property exact путь найден целиком; иначе [symbol] — ближайший предок с вычисляемыми членами (ресурс без схемы).
 */
public class PathResolution(
    public val symbol: TgSymbol,
    public val exact: Boolean,
)

/** Область видимости файла: корневые пространства имён (`local`, `var`, ...) и разрешение путей. */
public interface HclScope {
    public val roots: List<TgSymbol>

    public fun root(name: String): TgSymbol? = roots.firstOrNull { it.name == name }

    /** Разрешает путь `[local, tags, team]` в символ или возвращает null. */
    public fun resolve(path: List<String>): TgSymbol? = resolveWithFallback(path)?.takeIf { it.exact }?.symbol

    /**
     * Разрешает путь; неизвестное имя внутри символа с вычисляемыми членами (например, `id` ресурса)
     * даёт неточный результат с этим символом, а не null.
     */
    public fun resolveWithFallback(path: List<String>): PathResolution? {
        var current = root(path.firstOrNull() ?: return null) ?: return null
        for (name in path.drop(1)) {
            val next = current.member(name) ?: return if (current.kind.computed) PathResolution(current, exact = false) else null
            current = next
        }
        return PathResolution(current, exact = true)
    }

    /** Сегменты пути обращения: для корней ресурсов индексы и splat пропускаются, для остальных путь обрывается на них. */
    public fun segmentsOf(traversal: HclTraversal): List<HclTraversal.Segment> {
        val root = traversal.rootName?.let(::root) ?: return traversal.segments
        return if (root.kind.indexTransparent) traversal.segmentsSkippingIndices else traversal.segments
    }

    /** Члены значения выражения: ключи объекта, поля прочитанного конфига и т. д. */
    public fun membersOf(expression: HclExpression?): SymbolMembers
}

/** Общая часть областей видимости: структура объектов и псевдонимы вида `local.a = local.b`. */
public abstract class HclScopeBase(
    public val file: HclFile,
) : HclScope {
    override fun membersOf(expression: HclExpression?): SymbolMembers =
        when (expression) {
            is HclObject -> {
                SymbolMembers.complete(
                    expression.elements.mapNotNull { element ->
                        element.name?.let {
                            TgSymbol(
                                it,
                                SymbolKind.ATTRIBUTE,
                                element,
                                Previews.of(element.value),
                            ) { membersOf(element.value) }
                        }
                    },
                )
            }

            is HclTraversal -> {
                if (expression.isSimplePath) aliasMembers(expression) else SymbolMembers.UNKNOWN
            }

            is HclStringLiteral, is HclLiteral -> {
                SymbolMembers.NONE
            }

            else -> {
                SymbolMembers.UNKNOWN
            }
        }

    protected fun attributeSymbol(
        name: String,
        kind: SymbolKind,
        declaration: PsiElement,
        value: HclExpression?,
    ): TgSymbol = TgSymbol(name, kind, declaration, Previews.of(value)) { membersOf(value) }

    private fun aliasMembers(traversal: HclTraversal): SymbolMembers =
        RecursionManager.doPreventingRecursion(traversal, false) { resolve(traversal.names)?.members } ?: SymbolMembers.UNKNOWN
}

/** Выбор области видимости по виду файла. */
public object HclScopes {
    public fun of(file: HclFile): HclScope = if (file.isTerraformFile) TerraformScope.of(file) else TerragruntConfig.of(file)
}
