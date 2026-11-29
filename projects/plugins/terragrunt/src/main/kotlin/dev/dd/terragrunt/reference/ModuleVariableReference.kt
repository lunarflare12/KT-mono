package dev.dd.terragrunt.reference

import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceBase
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclElementFactory
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclObject
import dev.dd.hcl.psi.HclObjectElement
import dev.dd.hcl.psi.HclObjectKey
import dev.dd.terragruntmodel.TerragruntConfig

/** Ссылка с ключа `inputs = { name = ... }` на блок `variable "name"` модуля Terraform. */
class ModuleVariableReference(
    key: HclObjectKey,
    private val config: TerragruntConfig,
) : PsiReferenceBase<HclObjectKey>(key, TextRange(0, key.textLength), false) {
    override fun resolve(): PsiElement? = element.name?.let { config.module?.variable(it) }

    override fun handleElementRename(newElementName: String): PsiElement {
        val identifier = element.identifier ?: return element
        identifier.replace(HclElementFactory.createNameLike(element.project, newElementName, identifier))
        return element
    }

    companion object {
        private val EMPTY = emptyArray<PsiReference>()

        fun forKey(key: HclObjectKey): Array<PsiReference> {
            val config = inputsConfig(key) ?: return EMPTY
            return arrayOf(ModuleVariableReference(key, config))
        }

        /** Конфиг, если ключ находится непосредственно в `inputs = {...}` верхнего уровня terragrunt-файла. */
        fun inputsConfig(key: HclObjectKey): TerragruntConfig? {
            val inputsObject = (key.parent as? HclObjectElement)?.parent as? HclObject ?: return null
            val attribute = inputsObject.parent as? HclAttribute ?: return null
            val file = attribute.parent as? HclFile ?: return null
            if (attribute.name != "inputs" || file.isTerraformFile) return null
            return TerragruntConfig.of(file)
        }
    }
}
