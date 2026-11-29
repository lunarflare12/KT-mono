package dev.dd.terragruntmodel

import com.intellij.icons.AllIcons
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import dev.dd.hcl.psi.HclExpression
import javax.swing.Icon

/**
 * Вид символа: определяет иконку, подпись в автодополнении и правила разрешения пути.
 *
 * @property indexTransparent корень пути, в котором индексы `[0]`, `["key"]` и splat `[*]`, `.*` пропускаются:
 *   `my_resource.main[0].id` разбирается как `my_resource.main.id`.
 * @property computed члены символа известны не полностью (их возвращает провайдер), поэтому неизвестное имя
 *   не считается ошибкой, а переход ведёт к самому символу.
 */
public enum class SymbolKind(
    public val label: String,
    public val icon: Icon,
    public val indexTransparent: Boolean = false,
    public val computed: Boolean = false,
) {
    NAMESPACE("namespace", AllIcons.Nodes.Package),
    LOCAL("local", AllIcons.Nodes.Variable),
    INPUT("input", AllIcons.Nodes.Parameter),
    INCLUDE("include", AllIcons.Nodes.Folder),
    DEPENDENCY("dependency", AllIcons.Nodes.Module),
    OUTPUT("output", AllIcons.Nodes.Property),
    MOCK_OUTPUT("mock output", AllIcons.Nodes.Property),
    VARIABLE("variable", AllIcons.Nodes.Parameter),
    ATTRIBUTE("attribute", AllIcons.Nodes.Field),
    INDEXED_NAMESPACE("namespace", AllIcons.Nodes.Package, indexTransparent = true),
    BLOCK_TYPE("type", AllIcons.Nodes.Class, indexTransparent = true),
    RESOURCE("resource", AllIcons.Nodes.Variable, computed = true),
    DATA_SOURCE("data source", AllIcons.Nodes.Interface, computed = true),
    RESOURCE_ARGUMENT("argument", AllIcons.Nodes.Field, computed = true),
    NESTED_BLOCK("block", AllIcons.Nodes.Tag, computed = true),
    MODULE_CALL("module", AllIcons.Nodes.Module),
}

/** Члены символа и признак того, что список полный (тогда неизвестное имя считается ошибкой). */
public class SymbolMembers(
    public val symbols: List<TgSymbol>,
    public val complete: Boolean,
) {
    public fun find(name: String): TgSymbol? = symbols.firstOrNull { it.name == name }

    public companion object {
        public val UNKNOWN: SymbolMembers = SymbolMembers(emptyList(), complete = false)
        public val NONE: SymbolMembers = SymbolMembers(emptyList(), complete = true)

        public fun complete(symbols: List<TgSymbol>): SymbolMembers = SymbolMembers(symbols, complete = true)

        public fun partial(symbols: List<TgSymbol>): SymbolMembers = SymbolMembers(symbols, complete = false)
    }
}

/**
 * Узел дерева переменных: `local`, `local.name`, `dependency.vpc.outputs.id` и т. д.
 * Члены вычисляются лениво, потому что могут требовать разбора других файлов.
 */
public class TgSymbol(
    public val name: String,
    public val kind: SymbolKind,
    public val declaration: PsiElement?,
    public val typeText: String? = null,
    private val membersProvider: (() -> SymbolMembers)? = null,
) {
    public val members: SymbolMembers by lazy { membersProvider?.invoke() ?: SymbolMembers.UNKNOWN }

    /** Файл, в котором объявлен символ. */
    public val sourceFile: VirtualFile?
        get() = declaration?.containingFile?.originalFile?.virtualFile

    public fun member(name: String): TgSymbol? = members.find(name)
}

/** Краткое однострочное представление выражения для подсказок. */
public object Previews {
    private const val MAX_LENGTH = 40

    public fun of(expression: HclExpression?): String? {
        val line =
            expression
                ?.text
                ?.lineSequence()
                ?.firstOrNull()
                ?.trim() ?: return null
        return if (line.length > MAX_LENGTH) line.take(MAX_LENGTH - 1) + "…" else line
    }
}
