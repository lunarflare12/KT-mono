package dev.dd.terragrunt.completion

import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.InsertHandler
import com.intellij.codeInsight.completion.util.ParenthesesInsertHandler
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import dev.dd.hcl.lang.HclTokenTypes
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclObject
import dev.dd.hcl.psi.HclObjectKey
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTraversal
import dev.dd.terragrunt.reference.ModuleVariableReference
import dev.dd.terragrunt.run.TerragruntEnvironmentNames
import dev.dd.terragruntmodel.HclScopes
import dev.dd.terragruntmodel.TerraformModule
import dev.dd.terragruntmodel.TgSymbol
import dev.dd.terragruntmodel.VfsPaths

/** Один вид автодополнения. Возвращает true, если позиция ему подошла. */
private interface HclCompletionProvider {
    fun complete(
        position: PsiElement,
        file: HclFile,
        result: CompletionResultSet,
    ): Boolean
}

/** Автодополнение Terragrunt: переменные с указанием источника, ключи inputs, функции, блоки и get_env. */
class TerragruntCompletionContributor : CompletionContributor() {
    private val providers: List<HclCompletionProvider> =
        listOf(
            TraversalCompletion,
            InputKeyCompletion,
            EnvironmentNameCompletion,
            TopLevelCompletion,
        )

    override fun fillCompletionVariants(
        parameters: CompletionParameters,
        result: CompletionResultSet,
    ) {
        val position = parameters.position
        val file = position.containingFile as? HclFile ?: return
        providers.firstOrNull { it.complete(position, file, result) }
    }
}

/** `local.<caret>`, `include.root.locals.<caret>`, `dependency.vpc.outputs.<caret>`, `my_resource.main[0].<caret>` и корневые имена. */
private object TraversalCompletion : HclCompletionProvider {
    override fun complete(
        position: PsiElement,
        file: HclFile,
        result: CompletionResultSet,
    ): Boolean {
        val traversal = position.parent as? HclTraversal ?: return false
        val offset = position.textRange.startOffset - traversal.textRange.startOffset
        val scope = HclScopes.of(file)
        val segments = scope.segmentsOf(traversal)
        val index = segments.indexOfFirst { it.range.startOffset == offset }
        if (index < 0) return false
        if (index == 0) {
            scope.roots.forEach {
                result.addElement(
                    LookupElementBuilder
                        .create(it.name)
                        .withIcon(it.kind.icon)
                        .bold()
                        .withTypeText(it.kind.label),
                )
            }
            HclBuiltins.functions.forEach { result.addElement(Lookups.function(it)) }
            HclBuiltins.literalKeywords.forEach { result.addElement(LookupElementBuilder.create(it).bold()) }
            return true
        }
        val parent = scope.resolve(segments.take(index).map { it.name }) ?: return true
        // Объявление, внутри которого стоит каретка, не предлагается: ссылка на себя даёт цикл
        parent.members.symbols
            .filterNot { symbol -> symbol.declaration?.let { PsiTreeUtil.isAncestor(it, traversal, false) } == true }
            .forEach { result.addElement(Lookups.symbol(it, file)) }
        return true
    }
}

/** Ключи `inputs = { <caret> }`: переменные модуля Terraform, которые ещё не заданы. */
private object InputKeyCompletion : HclCompletionProvider {
    private val insertAssignment =
        InsertHandler<LookupElement> { context, _ ->
            val document = context.document
            val tail =
                document.charsSequence
                    .subSequence(context.tailOffset, document.textLength)
                    .toString()
                    .trimStart(' ', '\t')
            if (!tail.startsWith("=")) {
                val offset = context.tailOffset
                document.insertString(offset, " = ")
                context.editor.caretModel.moveToOffset(offset + 3)
            }
        }

    override fun complete(
        position: PsiElement,
        file: HclFile,
        result: CompletionResultSet,
    ): Boolean {
        val key = position.parent as? HclObjectKey ?: return false
        val config = ModuleVariableReference.inputsConfig(key) ?: return false
        val inputsObject = key.parent.parent as? HclObject ?: return false
        val present = inputsObject.elements.mapNotNull { it.name }.toSet()
        config.module
            ?.variables
            .orEmpty()
            .filter { it.name != null && it.name !in present }
            .forEach { variable ->
                val symbol = TerraformModule.variableSymbol(variable)
                result.addElement(Lookups.symbol(symbol, file).withInsertHandler(insertAssignment))
            }
        return true
    }
}

/** Имена переменных окружения в `get_env("<caret>")`. */
private object EnvironmentNameCompletion : HclCompletionProvider {
    override fun complete(
        position: PsiElement,
        file: HclFile,
        result: CompletionResultSet,
    ): Boolean {
        if (position.node.elementType != HclTokenTypes.TEMPLATE_TEXT) return false
        val literal = position.parent as? HclStringLiteral ?: return false
        val call = literal.parent as? HclFunctionCall ?: return false
        if (call.functionName != "get_env" || call.arguments.firstOrNull() != literal) return false
        TerragruntEnvironmentNames.collect(file.project).forEach { (name, source) ->
            result.addElement(LookupElementBuilder.create(name).withIcon(AllIcons.Nodes.Variable).withTypeText(source))
        }
        return true
    }
}

/** Блоки и атрибуты верхнего уровня файла. */
private object TopLevelCompletion : HclCompletionProvider {
    override fun complete(
        position: PsiElement,
        file: HclFile,
        result: CompletionResultSet,
    ): Boolean {
        val owner = position.parent
        val isName = (owner is HclBlock && owner.typeIdentifier == position) || (owner is HclAttribute && owner.nameIdentifier == position)
        if (!isName || owner.parent != file) return false
        val keywords = if (file.isTerraformFile) HclBuiltins.terraformBlocks else HclBuiltins.terragruntBlocks
        keywords.forEach { result.addElement(LookupElementBuilder.create(it).bold().withIcon(AllIcons.Nodes.Tag)) }
        return true
    }
}

/** Построение элементов списка автодополнения. */
private object Lookups {
    fun symbol(
        symbol: TgSymbol,
        contextFile: HclFile,
    ): LookupElementBuilder {
        val type = listOfNotNull(symbol.kind.label, symbol.typeText).joinToString(": ")
        return LookupElementBuilder
            .create(symbol.name)
            .withIcon(symbol.kind.icon)
            .withTypeText(type, true)
            .withTailText(source(symbol, contextFile), true)
    }

    fun function(function: HclFunction): LookupElement =
        LookupElementBuilder
            .create(function.name)
            .withIcon(AllIcons.Nodes.Function)
            .withTailText("(${function.parameters})", true)
            .withTypeText(function.origin)
            .withInsertHandler(ParenthesesInsertHandler.getInstance(function.parameters.isNotEmpty()))

    /** Откуда пришла переменная: путь к файлу объявления относительно текущего файла. */
    private fun source(
        symbol: TgSymbol,
        contextFile: HclFile,
    ): String? {
        val sourceFile = symbol.sourceFile ?: return null
        if (sourceFile == contextFile.physicalFile) return null
        val contextDirectory = contextFile.directory ?: return "  ${sourceFile.name}"
        val sourceDirectory = sourceFile.parent ?: return "  ${sourceFile.name}"
        val directory = VfsPaths.relative(contextDirectory, sourceDirectory)
        return if (directory == ".") "  ${sourceFile.name}" else "  $directory/${sourceFile.name}"
    }
}
