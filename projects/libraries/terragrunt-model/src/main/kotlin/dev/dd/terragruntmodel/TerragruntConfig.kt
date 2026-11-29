package dev.dd.terragruntmodel

import com.intellij.openapi.util.RecursionManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import com.intellij.psi.util.PsiModificationTracker
import dev.dd.common.ModuleSources
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclExpression
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclObject

/** Блок `include "name" { path = ... }` и файл, на который он указывает. */
public class IncludeLink(
    public val block: HclBlock,
    public val target: HclFile?,
) {
    public val name: String get() = block.labels.firstOrNull().orEmpty()
}

/** Блок `dependency "name" { config_path = ... }` и terragrunt.hcl зависимости. */
public class DependencyLink(
    public val block: HclBlock,
    public val target: HclFile?,
) {
    public val name: String get() = block.labels.firstOrNull().orEmpty()

    public val mockOutputs: HclObject? get() = block.attribute("mock_outputs")?.value as? HclObject
}

/**
 * Модель конфигурации Terragrunt: locals, include, dependency, inputs и модуль Terraform из `terraform { source }`.
 * Кэшируется на файле до его изменения или любого изменения PSI в проекте, так как зависит от других файлов.
 */
public class TerragruntConfig private constructor(
    file: HclFile,
) : HclScopeBase(file) {
    public val directory: VirtualFile? = file.directory
    private val ownContext: EvaluationContext? = directory?.let { EvaluationContext(it, null, this) }

    public val localAttributes: List<HclAttribute>
        get() = file.blocks("locals").flatMap { it.attributes }

    public val locals: List<TgSymbol> by lazy { localAttributes.map { attributeSymbol(it.name.orEmpty(), SymbolKind.LOCAL, it, it.value) } }

    public val includes: List<IncludeLink> by lazy {
        file.blocks("include").map { IncludeLink(it, configFile(it.attribute("path")?.value)) }
    }

    public val dependencies: List<DependencyLink> by lazy {
        file.blocks("dependency").map { DependencyLink(it, configFile(it.attribute("config_path")?.value)) }
    }

    public val inputsAttribute: HclAttribute?
        get() = file.attribute("inputs")

    /** Собственные inputs и унаследованные из включённых файлов (собственные важнее). */
    public val effectiveInputs: List<TgSymbol> by lazy {
        RecursionManager.doPreventingRecursion(file, false) { collectInputs() }.orEmpty()
    }

    /** Каталог локального модуля Terraform из собственного или унаследованного блока terraform. */
    public val moduleDirectory: VirtualFile? by lazy {
        RecursionManager.doPreventingRecursion(file, false) { findModuleDirectory() }
    }

    public val module: TerraformModule?
        get() = moduleDirectory?.let { TerraformModule.of(file.project, it) }

    override val roots: List<TgSymbol> by lazy {
        listOf(
            namespace("local") { SymbolMembers.complete(locals) },
            namespace("include") { SymbolMembers.complete(includes.filter { it.name.isNotEmpty() }.map(::includeSymbol)) },
            namespace("dependency") { SymbolMembers.complete(dependencies.map(::dependencySymbol)) },
        )
    }

    public fun localValue(name: String): HclExpression? = localAttributes.firstOrNull { it.name == name }?.value

    /** Вычисляет строковое значение выражения этого файла. */
    public fun evaluate(expression: HclExpression?): String? = ownContext?.let { TerragruntEvaluator.evaluate(expression, it) }

    /** Файл или каталог, на который указывает выражение-путь. */
    public fun resolveFile(expression: HclExpression?): VirtualFile? {
        val base = directory ?: return null
        return evaluate(expression)?.let { VfsPaths.resolve(base, it) }
    }

    /** terragrunt.hcl по пути к файлу или к каталогу модуля. */
    public fun configFile(expression: HclExpression?): HclFile? {
        val target = resolveFile(expression) ?: return null
        val configFile = if (target.isDirectory) target.findChild(HclFile.TERRAGRUNT_FILE_NAME) else target
        return configFile?.let { PsiManager.getInstance(file.project).findFile(it) } as? HclFile
    }

    override fun membersOf(expression: HclExpression?): SymbolMembers {
        if (expression is HclFunctionCall && expression.functionName == "read_terragrunt_config") {
            val target = configFile(expression.arguments.firstOrNull()) ?: return SymbolMembers.UNKNOWN
            return ConfigMembers.of(of(target))
        }
        return super.membersOf(expression)
    }

    public fun includeSymbol(link: IncludeLink): TgSymbol =
        TgSymbol(link.name, SymbolKind.INCLUDE, link.block, link.target?.name ?: "unresolved") {
            link.target?.let { ConfigMembers.of(of(it)) } ?: SymbolMembers.UNKNOWN
        }

    public fun dependencySymbol(link: DependencyLink): TgSymbol =
        TgSymbol(link.name, SymbolKind.DEPENDENCY, link.block, Previews.of(link.block.attribute("config_path")?.value)) {
            val targetConfig = link.target?.let(::of)
            SymbolMembers.complete(
                listOf(
                    TgSymbol("outputs", SymbolKind.NAMESPACE, link.mockOutputs) { dependencyOutputs(link, targetConfig) },
                    TgSymbol("inputs", SymbolKind.NAMESPACE, targetConfig?.inputsAttribute) {
                        targetConfig?.let { SymbolMembers.complete(it.effectiveInputs) } ?: SymbolMembers.UNKNOWN
                    },
                ),
            )
        }

    /**
     * Выходы зависимости: `output` блоки её модуля плюс ключи `mock_outputs`.
     * Список полный, только если модуль зависимости найден.
     */
    private fun dependencyOutputs(
        link: DependencyLink,
        targetConfig: TerragruntConfig?,
    ): SymbolMembers {
        val mocks =
            link.mockOutputs
                ?.elements
                .orEmpty()
                .filter { it.name != null }
        val module = targetConfig?.module
        val moduleOutputs =
            module?.outputs.orEmpty().map { output ->
                val mock = mocks.firstOrNull { it.name == output.name }
                TerraformModule.outputSymbol(output, mock?.let { { membersOf(it.value) } })
            }
        val mockOnly =
            mocks
                .filter { mock -> moduleOutputs.none { it.name == mock.name } }
                .map { attributeSymbol(it.name.orEmpty(), SymbolKind.MOCK_OUTPUT, it, it.value) }
        return SymbolMembers(moduleOutputs + mockOnly, complete = module != null)
    }

    private fun collectInputs(): List<TgSymbol> {
        val own =
            (inputsAttribute?.value as? HclObject)
                ?.elements
                .orEmpty()
                .filter { it.name != null }
                .map { attributeSymbol(it.name.orEmpty(), SymbolKind.INPUT, it, it.value) }
        val inherited = includes.mapNotNull { it.target }.flatMap { of(it).effectiveInputs }
        return (own + inherited).distinctBy { it.name }
    }

    private fun findModuleDirectory(): VirtualFile? {
        val ownDirectory = directory ?: return null
        val ownSource = sourceExpression(file)
        if (ownSource != null) return ownContext?.let { localModuleDirectory(ownSource, it, listOf(ownDirectory)) }
        for (link in includes) {
            val target = link.target ?: continue
            val source = sourceExpression(target) ?: continue
            val targetDirectory = target.directory ?: continue
            val context = EvaluationContext(ownDirectory, targetDirectory, of(target))
            return localModuleDirectory(source, context, listOf(ownDirectory, targetDirectory))
        }
        return null
    }

    private fun sourceExpression(config: HclFile): HclExpression? = config.block("terraform")?.attribute("source")?.value

    private fun localModuleDirectory(
        source: HclExpression,
        context: EvaluationContext,
        bases: List<VirtualFile>,
    ): VirtualFile? {
        val path = TerragruntEvaluator.evaluate(source, context)?.let(ModuleSources::localPath) ?: return null
        return bases.firstNotNullOfOrNull { base -> VfsPaths.resolve(base, path)?.takeIf { it.isDirectory } }
    }

    private fun namespace(
        name: String,
        members: () -> SymbolMembers,
    ) = TgSymbol(name, SymbolKind.NAMESPACE, null, null, members)

    public companion object {
        public fun of(file: HclFile): TerragruntConfig =
            CachedValuesManager.getCachedValue(file) {
                CachedValueProvider.Result.create(TerragruntConfig(file), file, PsiModificationTracker.getInstance(file.project))
            }
    }
}

/**
 * Поля конфигурации, видимые через `include.<name>.*` и `read_terragrunt_config(...)`:
 * locals, inputs, dependency, атрибуты верхнего уровня и блоки (с метками и без).
 */
private object ConfigMembers {
    private val reservedBlocks = setOf("locals", "include", "dependency")

    fun of(config: TerragruntConfig): SymbolMembers {
        val file = config.file
        val symbols =
            buildList {
                add(TgSymbol("locals", SymbolKind.NAMESPACE, file.block("locals")) { SymbolMembers.complete(config.locals) })
                add(TgSymbol("inputs", SymbolKind.NAMESPACE, config.inputsAttribute) { SymbolMembers.complete(config.effectiveInputs) })
                add(
                    TgSymbol("dependency", SymbolKind.NAMESPACE, file.block("dependency")) {
                        SymbolMembers.complete(config.dependencies.map(config::dependencySymbol))
                    },
                )
                file.attributes.filter { it.name != "inputs" }.forEach { add(attribute(config, it)) }
                addAll(blockGroups(config, file.blocks.filter { it.typeName !in reservedBlocks }))
            }
        return SymbolMembers.complete(symbols)
    }

    private fun attribute(
        scope: HclScope,
        attribute: HclAttribute,
    ): TgSymbol =
        TgSymbol(
            attribute.name.orEmpty(),
            SymbolKind.ATTRIBUTE,
            attribute,
            Previews.of(attribute.value),
        ) { scope.membersOf(attribute.value) }

    /** Блоки без меток становятся объектами, блоки с метками группируются по типу: `generate.provider`. */
    private fun blockGroups(
        scope: HclScope,
        blocks: List<HclBlock>,
    ): List<TgSymbol> =
        blocks.groupBy { it.typeName }.map { (type, group) ->
            if (group.all { it.labels.isEmpty() }) {
                TgSymbol(type, SymbolKind.ATTRIBUTE, group.first()) { blockMembers(scope, group.first()) }
            } else {
                TgSymbol(type, SymbolKind.NAMESPACE, group.first()) {
                    SymbolMembers.complete(
                        group.map { block ->
                            TgSymbol(block.labels.firstOrNull().orEmpty(), SymbolKind.ATTRIBUTE, block) { blockMembers(scope, block) }
                        },
                    )
                }
            }
        }

    private fun blockMembers(
        scope: HclScope,
        block: HclBlock,
    ): SymbolMembers = SymbolMembers.complete(block.attributes.map { attribute(scope, it) } + blockGroups(scope, block.blocks))
}
