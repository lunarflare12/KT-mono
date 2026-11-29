package dev.dd.terragruntmodel

import com.intellij.openapi.util.RecursionManager
import com.intellij.openapi.vfs.VirtualFile
import dev.dd.hcl.psi.HclExpression
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclLiteral
import dev.dd.hcl.psi.HclParenthesized
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTraversal
import dev.dd.hcl.psi.TemplatePart

/**
 * Контекст вычисления: каталог запускаемого terragrunt.hcl, каталог включённого файла
 * (для path_relative_to_include и get_parent_terragrunt_dir) и конфиг, чьи `local.*` видны выражению.
 */
public class EvaluationContext(
    public val terragruntDir: VirtualFile,
    public val includeDir: VirtualFile?,
    public val scope: TerragruntConfig,
)

/** Статическое вычисление строковых выражений Terragrunt, достаточное для путей к файлам и модулям. */
public object TerragruntEvaluator {
    public fun evaluate(
        expression: HclExpression?,
        context: EvaluationContext,
    ): String? {
        if (expression == null) return null
        return RecursionManager.doPreventingRecursion(expression, false) { evaluateUnguarded(expression, context) }
    }

    private fun evaluateUnguarded(
        expression: HclExpression,
        context: EvaluationContext,
    ): String? =
        when (expression) {
            is HclStringLiteral -> evaluateTemplate(expression, context)
            is HclLiteral -> expression.text.takeUnless { it == "null" }
            is HclParenthesized -> evaluate(expression.expression, context)
            is HclFunctionCall -> TerragruntFunctions.evaluate(expression, context)
            is HclTraversal -> evaluateTraversal(expression, context)
            else -> null
        }

    private fun evaluateTemplate(
        literal: HclStringLiteral,
        context: EvaluationContext,
    ): String? {
        val result = StringBuilder()
        for (part in literal.parts) {
            when (part) {
                is TemplatePart.Text -> result.append(part.value)
                is TemplatePart.Interpolation -> result.append(evaluate(part.expression, context) ?: return null)
                TemplatePart.Directive -> return null
            }
        }
        return result.toString()
    }

    private fun evaluateTraversal(
        traversal: HclTraversal,
        context: EvaluationContext,
    ): String? {
        val names = traversal.names
        if (!traversal.isSimplePath || names.size != 2 || names[0] != "local") return null
        return evaluate(context.scope.localValue(names[1]), context)
    }
}

/** Встроенные функции Terragrunt, значения которых известны статически. */
private object TerragruntFunctions {
    /** Аргументы вызова, вычисляемые по требованию. */
    private class Invocation(
        val call: HclFunctionCall,
        val context: EvaluationContext,
    ) {
        val argumentCount: Int get() = call.arguments.size

        fun argument(index: Int): String? = TerragruntEvaluator.evaluate(call.arguments.getOrNull(index), context)
    }

    private val evaluators: Map<String, (Invocation) -> String?> =
        mapOf(
            "find_in_parent_folders" to ::findInParentFolders,
            "get_terragrunt_dir" to { it.context.terragruntDir.path },
            "get_original_terragrunt_dir" to { it.context.terragruntDir.path },
            "get_parent_terragrunt_dir" to { (it.context.includeDir ?: it.context.terragruntDir).path },
            "get_repo_root" to { VfsPaths.repositoryRoot(it.context.terragruntDir)?.path },
            "get_path_from_repo_root" to
                { inv -> VfsPaths.repositoryRoot(inv.context.terragruntDir)?.let { VfsPaths.relative(it, inv.context.terragruntDir) } },
            "get_path_to_repo_root" to
                { inv -> VfsPaths.repositoryRoot(inv.context.terragruntDir)?.let { VfsPaths.relative(inv.context.terragruntDir, it) } },
            "path_relative_to_include" to { inv ->
                inv.context.includeDir?.let { VfsPaths.relative(it, inv.context.terragruntDir) } ?: "."
            },
            "path_relative_from_include" to
                { inv -> inv.context.includeDir?.let { VfsPaths.relative(inv.context.terragruntDir, it) } ?: "." },
            "get_env" to { inv -> inv.argument(0)?.let(System::getenv) ?: inv.argument(1) },
            "dirname" to { inv -> inv.argument(0)?.substringBeforeLast('/', ".") },
            "basename" to { inv -> inv.argument(0)?.substringAfterLast('/') },
            "abspath" to { inv -> inv.argument(0)?.let { VfsPaths.resolve(inv.context.terragruntDir, it)?.path } },
        )

    fun evaluate(
        call: HclFunctionCall,
        context: EvaluationContext,
    ): String? = evaluators[call.functionName]?.invoke(Invocation(call, context))

    /** Поиск файла вверх по дереву, начиная с родителя каталога terragrunt.hcl, как это делает Terragrunt. */
    private fun findInParentFolders(invocation: Invocation): String? {
        val name = if (invocation.argumentCount == 0) DEFAULT_PARENT_FILE else invocation.argument(0) ?: return null
        val found =
            generateSequence(invocation.context.terragruntDir.parent) { it.parent }
                .mapNotNull { VfsPaths.resolve(it, name) }
                .firstOrNull { !it.isDirectory }
        return found?.path ?: invocation.argument(1)
    }

    private const val DEFAULT_PARENT_FILE = "terragrunt.hcl"
}
