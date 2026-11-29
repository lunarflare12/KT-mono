package dev.dd.terragruntmodel

import dev.dd.common.ModuleSources
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclStringLiteral

/**
 * Символы блоков `resource`, `data` и `module` модуля Terraform без схем провайдеров.
 * Типы и имена берутся из меток блоков, поля — из объявленных аргументов и вложенных блоков,
 * поэтому навигация работает и для самописных провайдеров, нигде не объявленных в проекте.
 */
public class TerraformBlockSymbols(
    private val scope: HclScope,
    private val file: HclFile,
) {
    /** Корневые символы типов ресурсов: `my_resource_1` с членами-экземплярами `main`, `backup`, ... */
    public fun resourceTypes(blocks: List<HclBlock>): List<TgSymbol> =
        typeSymbols(blocks, SymbolKind.RESOURCE).filter { it.name !in reservedRoots }

    /** Члены `data`: типы источников данных, у каждого — экземпляры. Тип может быть объявлен вне модуля. */
    public fun dataSources(blocks: List<HclBlock>): SymbolMembers = SymbolMembers.partial(typeSymbols(blocks, SymbolKind.DATA_SOURCE))

    /** Члены `module`: вызовы модулей, у каждого — outputs модуля из локального `source`. */
    public fun moduleCalls(blocks: List<HclBlock>): SymbolMembers =
        SymbolMembers.complete(
            blocks.mapNotNull { block ->
                block.name?.let { name ->
                    TgSymbol(name, SymbolKind.MODULE_CALL, block, Previews.of(block.attribute("source")?.value)) { moduleOutputs(block) }
                }
            },
        )

    /** Группирует блоки с двумя метками по типу; объявлением типа считается его первый блок. */
    private fun typeSymbols(
        blocks: List<HclBlock>,
        instanceKind: SymbolKind,
    ): List<TgSymbol> =
        blocks.filter { it.labels.size >= 2 }.groupBy { it.labels.first() }.map { (type, group) ->
            TgSymbol(type, SymbolKind.BLOCK_TYPE, group.first(), instanceKind.label) { instances(type, group, instanceKind) }
        }

    private fun instances(
        type: String,
        group: List<HclBlock>,
        kind: SymbolKind,
    ): SymbolMembers =
        SymbolMembers.complete(
            group.mapNotNull { block -> block.name?.let { TgSymbol(it, kind, block, type) { bodyMembers(block) } } },
        )

    /** Объявленные аргументы и вложенные блоки; остальные поля вычисляет провайдер, поэтому список неполный. */
    private fun bodyMembers(block: HclBlock): SymbolMembers {
        val arguments =
            block.attributes.filter { it.name !in metaArguments }.map { attribute ->
                TgSymbol(attribute.name.orEmpty(), SymbolKind.RESOURCE_ARGUMENT, attribute, Previews.of(attribute.value)) {
                    scope.membersOf(attribute.value)
                }
            }
        val nestedBlocks =
            block.blocks.filter { it.typeName !in metaArguments }.map { nested ->
                TgSymbol(nested.typeName, SymbolKind.NESTED_BLOCK, nested, null) { bodyMembers(nested) }
            }
        return SymbolMembers.partial(arguments + nestedBlocks)
    }

    /** Outputs вызываемого модуля, если его `source` — локальный путь; для удалённых модулей состав неизвестен. */
    private fun moduleOutputs(block: HclBlock): SymbolMembers {
        val source = (block.attribute("source")?.value as? HclStringLiteral)?.literalValue ?: return SymbolMembers.UNKNOWN
        val localPath = ModuleSources.localPath(source) ?: return SymbolMembers.UNKNOWN
        val directory = file.directory?.let { VfsPaths.resolve(it, localPath) } ?: return SymbolMembers.UNKNOWN
        val module = TerraformModule.of(file.project, directory) ?: return SymbolMembers.UNKNOWN
        return SymbolMembers.complete(module.outputs.map { TerraformModule.outputSymbol(it, null) })
    }

    private companion object {
        /** Корневые имена языка, которые не могут быть типами ресурсов. */
        val reservedRoots = setOf("var", "local", "data", "module", "each", "count", "path", "self", "terraform")

        /** Мета-аргументы Terraform: не являются полями ресурса и недоступны через `<type>.<name>.*`. */
        val metaArguments = setOf("count", "for_each", "provider", "depends_on", "lifecycle", "provisioner", "connection")
    }
}
