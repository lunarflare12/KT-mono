package dev.dd.terragrunt.inspection

import com.intellij.codeInspection.LocalInspectionTool
import com.intellij.codeInspection.ProblemHighlightType
import com.intellij.codeInspection.ProblemsHolder
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementVisitor
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclTraversal
import dev.dd.terragruntmodel.HclScopes

/**
 * Неразрешённые ссылки `local.*`, `include.*`, `dependency.*`, `var.*`, `module.*` и имена ресурсов `<type>.<name>`.
 * Предупреждение выдаётся только там, где список членов известен полностью, чтобы не было ложных срабатываний:
 * поля ресурсов и источников данных не проверяются, так как без схемы провайдера их состав неизвестен,
 * а пути с неизвестным корнем (итераторы, переменные for) пропускаются.
 */
class TerragruntUnresolvedReferenceInspection : LocalInspectionTool() {
    override fun buildVisitor(
        holder: ProblemsHolder,
        isOnTheFly: Boolean,
    ): PsiElementVisitor =
        object : PsiElementVisitor() {
            override fun visitElement(element: PsiElement) {
                if (element is HclTraversal) check(element, holder)
            }
        }

    private fun check(
        traversal: HclTraversal,
        holder: ProblemsHolder,
    ) {
        val file = traversal.containingFile as? HclFile ?: return
        val scope = HclScopes.of(file)
        val segments = scope.segmentsOf(traversal)
        var current = scope.root(segments.firstOrNull()?.name ?: return) ?: return
        for (index in 1 until segments.size) {
            if (current.kind.computed) return
            val segment = segments[index]
            val next = current.member(segment.name)
            if (next == null) {
                if (current.members.complete) {
                    val path = segments.take(index).joinToString(".") { it.name }
                    holder.registerProblem(
                        traversal,
                        "Cannot resolve '${segment.name}' in '$path'",
                        ProblemHighlightType.LIKE_UNKNOWN_SYMBOL,
                        segment.range,
                    )
                }
                return
            }
            current = next
        }
    }
}
