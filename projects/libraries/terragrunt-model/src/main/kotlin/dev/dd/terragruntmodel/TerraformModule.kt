package dev.dd.terragruntmodel

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.psi.PsiManager
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclLiteral
import dev.dd.hcl.psi.HclStringLiteral

/** Модуль Terraform: все *.tf файлы одного каталога. */
public class TerraformModule private constructor(
    public val directory: VirtualFile,
    private val files: List<HclFile>,
) {
    public val variables: List<HclBlock> = blocks("variable")
    public val outputs: List<HclBlock> = blocks("output")

    /** Блоки заданного типа из всех файлов модуля. */
    public fun blocks(type: String): List<HclBlock> = files.flatMap { it.blocks(type) }

    public fun variable(name: String): HclBlock? = variables.firstOrNull { it.name == name }

    public fun output(name: String): HclBlock? = outputs.firstOrNull { it.name == name }

    public companion object {
        public fun of(
            project: Project,
            directory: VirtualFile,
        ): TerraformModule? {
            val psiDirectory = PsiManager.getInstance(project).findDirectory(directory) ?: return null
            return CachedValuesManager.getCachedValue(psiDirectory) {
                val files = psiDirectory.files.filter { it.name.endsWith(".tf") }.filterIsInstance<HclFile>()
                CachedValueProvider.Result.create(
                    TerraformModule(directory, files),
                    PsiModificationTracker.getInstance(project),
                    VirtualFileManager.VFS_STRUCTURE_MODIFICATIONS,
                )
            }
        }

        public fun isRequired(variable: HclBlock): Boolean = variable.attribute("default") == null

        /** Значение по умолчанию переменной в виде, пригодном для -var / TF_VAR_*. */
        public fun defaultValue(variable: HclBlock): String? =
            when (val value = variable.attribute("default")?.value) {
                null -> null
                is HclStringLiteral -> value.literalValue ?: value.text
                is HclLiteral -> value.text.takeUnless { it == "null" }
                else -> value.text
            }

        public fun variableSymbol(variable: HclBlock): TgSymbol {
            val type = variable.attribute("type")?.value?.text ?: "any"
            val required = if (isRequired(variable)) ", required" else ""
            return TgSymbol(variable.name.orEmpty(), SymbolKind.VARIABLE, variable, type + required)
        }

        public fun outputSymbol(
            output: HclBlock,
            membersProvider: (() -> SymbolMembers)?,
        ): TgSymbol =
            TgSymbol(
                output.name.orEmpty(),
                SymbolKind.OUTPUT,
                output,
                output.attribute("description")?.let { Previews.of(it.value) },
                membersProvider,
            )
    }
}

/** Область видимости *.tf файла: `var.*`, `local.*`, ресурсы `<type>.<name>`, `data.*` и `module.*` модуля. */
public class TerraformScope private constructor(
    file: HclFile,
) : HclScopeBase(file) {
    private val module: TerraformModule? = file.directory?.let { TerraformModule.of(file.project, it) }
    private val blockSymbols = TerraformBlockSymbols(this, file)

    override val roots: List<TgSymbol> by lazy {
        listOf(
            TgSymbol("var", SymbolKind.NAMESPACE, null) {
                module?.let { m -> SymbolMembers.complete(m.variables.map(TerraformModule::variableSymbol)) } ?: SymbolMembers.UNKNOWN
            },
            TgSymbol("local", SymbolKind.NAMESPACE, null) {
                SymbolMembers.complete(
                    moduleBlocks("locals")
                        .flatMap {
                            it.attributes
                        }.map { attributeSymbol(it.name.orEmpty(), SymbolKind.LOCAL, it, it.value) },
                )
            },
            TgSymbol("data", SymbolKind.INDEXED_NAMESPACE, null) { blockSymbols.dataSources(moduleBlocks("data")) },
            TgSymbol("module", SymbolKind.INDEXED_NAMESPACE, null) { blockSymbols.moduleCalls(moduleBlocks("module")) },
        ) + blockSymbols.resourceTypes(moduleBlocks("resource"))
    }

    /** Блоки модуля заданного типа; для текущего файла берутся из его (возможно, редактируемой) копии. */
    private fun moduleBlocks(type: String): List<HclBlock> {
        val otherBlocks = module?.blocks(type).orEmpty().filter { it.containingFile.originalFile != file.originalFile }
        return file.blocks(type) + otherBlocks
    }

    public companion object {
        public fun of(file: HclFile): TerraformScope =
            CachedValuesManager.getCachedValue(file) {
                CachedValueProvider.Result.create(TerraformScope(file), file, PsiModificationTracker.getInstance(file.project))
            }
    }
}
