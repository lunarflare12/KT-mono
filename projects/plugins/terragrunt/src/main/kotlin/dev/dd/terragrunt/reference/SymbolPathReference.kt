package dev.dd.terragrunt.reference

import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceBase
import dev.dd.hcl.psi.HclElementFactory
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclTraversal
import dev.dd.terragruntmodel.HclScopes
import dev.dd.terragruntmodel.PathResolution

/**
 * Ссылка с сегмента пути (`local.<name>`, `dependency.vpc.outputs.<id>`, `my_resource.<main>.<field>`) на объявление.
 * Каждый сегмент после корневого имени получает собственную ссылку; [path] — имена от корня до этого сегмента.
 */
class SymbolPathReference(
    traversal: HclTraversal,
    private val path: List<String>,
    segment: HclTraversal.Segment,
) : PsiReferenceBase<HclTraversal>(traversal, segment.range, false) {
    override fun resolve(): PsiElement? = resolution()?.symbol?.declaration

    /**
     * Сегмент переименовывается, только если он точно указывает на объявление с тем же именем.
     * Иначе (поле ресурса, разрешённое в сам блок, или тип источника данных) текст не меняется.
     */
    override fun handleElementRename(newElementName: String): PsiElement {
        val resolution = resolution() ?: return element
        if (!resolution.exact || resolution.symbol.name != path.last()) return element
        val identifier = element.findElementAt(rangeInElement.startOffset) ?: return element
        identifier.replace(HclElementFactory.createIdentifier(element.project, newElementName))
        return element
    }

    private fun resolution(): PathResolution? {
        val file = element.containingFile as? HclFile ?: return null
        return HclScopes.of(file).resolveWithFallback(path)
    }

    companion object {
        fun forTraversal(traversal: HclTraversal): Array<PsiReference> {
            val file = traversal.containingFile as? HclFile ?: return PsiReference.EMPTY_ARRAY
            val scope = HclScopes.of(file)
            if (traversal.rootName?.let(scope::root) == null) return PsiReference.EMPTY_ARRAY
            val segments = scope.segmentsOf(traversal)
            val names = segments.map { it.name }
            return (1 until segments.size).map { SymbolPathReference(traversal, names.take(it + 1), segments[it]) }.toTypedArray()
        }
    }
}
