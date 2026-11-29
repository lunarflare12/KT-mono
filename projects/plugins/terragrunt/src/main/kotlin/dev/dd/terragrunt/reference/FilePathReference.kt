package dev.dd.terragrunt.reference

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFileSystemItem
import com.intellij.psi.PsiManager
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceBase
import dev.dd.common.ModuleSources
import dev.dd.hcl.psi.HclAttribute
import dev.dd.hcl.psi.HclBlock
import dev.dd.hcl.psi.HclElementFactory
import dev.dd.hcl.psi.HclExpression
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclFunctionCall
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.hcl.psi.HclTuple
import dev.dd.terragruntmodel.TerragruntConfig
import dev.dd.terragruntmodel.VfsPaths

/** Как строка-путь превращается в цель навигации. */
enum class PathKind {
    /** Путь к файлу: include path, read_terragrunt_config, file(). */
    FILE,

    /** Путь к каталогу модуля Terragrunt: переход в его terragrunt.hcl. */
    CONFIG,

    /** Источник модуля Terraform: только локальные пути. */
    MODULE_SOURCE,
}

/** Выражение, значение которого является путём, и вид этого пути. */
class PathTarget(
    val expression: HclExpression,
    val kind: PathKind,
) {
    /** Файл или каталог, на который указывает путь, относительно каталога файла [file]. */
    fun resolve(file: HclFile): PsiFileSystemItem? {
        val base = file.directory ?: return null
        val value = evaluate(file) ?: return null
        val resolved =
            when (kind) {
                PathKind.FILE -> VfsPaths.resolve(base, value)
                PathKind.CONFIG -> VfsPaths.resolve(base, value)?.let { it.findChild(HclFile.TERRAGRUNT_FILE_NAME) ?: it }
                PathKind.MODULE_SOURCE -> ModuleSources.localPath(value)?.let { VfsPaths.resolve(base, it) }
            } ?: return null
        return toPsi(file, resolved)
    }

    /** В файлах Terraform функции Terragrunt недоступны, поэтому вычисляется только строка без шаблонов. */
    private fun evaluate(file: HclFile): String? =
        if (file.isTerraformFile) (expression as? HclStringLiteral)?.literalValue else TerragruntConfig.of(file).evaluate(expression)

    private fun toPsi(
        file: HclFile,
        target: VirtualFile,
    ): PsiFileSystemItem? {
        val manager = PsiManager.getInstance(file.project)
        return if (target.isDirectory) manager.findDirectory(target) else manager.findFile(target)
    }
}

/** Функции, аргумент или результат которых является путём к файлу. */
object PathFunctions {
    /** Функция ищет файл вверх по дереву каталогов и возвращает его путь. */
    const val FIND_IN_PARENT_FOLDERS = "find_in_parent_folders"

    /** Функции, первым аргументом которых является путь к читаемому файлу. */
    private val fileReaders = setOf("read_terragrunt_config", "read_tfvars_file", "sops_decrypt_file", "file", "templatefile", "fileexists")

    /** Цель для строки, переданной первым аргументом в [call]. */
    fun argumentTarget(
        call: HclFunctionCall,
        argument: HclExpression,
    ): PathTarget? {
        if (call.arguments.firstOrNull() != argument) return null
        return when (call.functionName) {
            FIND_IN_PARENT_FOLDERS -> PathTarget(call, PathKind.FILE)
            in fileReaders -> PathTarget(argument, PathKind.FILE)
            else -> null
        }
    }

    /** Цель для имени функции: найденный файл для find_in_parent_folders или читаемый файл для остальных. */
    fun callTarget(call: HclFunctionCall): PathTarget? =
        when (call.functionName) {
            FIND_IN_PARENT_FOLDERS -> PathTarget(call, PathKind.FILE)
            in fileReaders -> call.arguments.firstOrNull()?.let { PathTarget(it, PathKind.FILE) }
            else -> null
        }
}

/** Ссылка со строки-пути на файл или каталог. */
class FilePathReference(
    literal: HclStringLiteral,
    private val target: PathTarget,
) : PsiReferenceBase<HclStringLiteral>(literal, literal.contentRange, true) {
    override fun resolve(): PsiFileSystemItem? = (element.containingFile as? HclFile)?.let(target::resolve)

    /** При переименовании файла меняется последний сегмент пути, если строка не содержит шаблонов. */
    override fun handleElementRename(newElementName: String): PsiElement {
        val value = element.literalValue ?: return element
        val oldName = resolve()?.name ?: return element
        if (!value.endsWith(oldName)) return element
        val renamed = value.removeSuffix(oldName) + newElementName
        return element.replace(HclElementFactory.createStringLiteral(element.project, renamed))
    }

    companion object {
        private val attributeKinds =
            mapOf(
                ("include" to "path") to PathKind.FILE,
                ("dependency" to "config_path") to PathKind.CONFIG,
                ("dependencies" to "paths") to PathKind.CONFIG,
                ("terraform" to "source") to PathKind.MODULE_SOURCE,
                ("module" to "source") to PathKind.MODULE_SOURCE,
            )

        fun forLiteral(literal: HclStringLiteral): Array<PsiReference> {
            if (literal.isHeredoc) return PsiReference.EMPTY_ARRAY
            val target = detect(literal) ?: return PsiReference.EMPTY_ARRAY
            return arrayOf(FilePathReference(literal, target))
        }

        private fun detect(literal: HclStringLiteral): PathTarget? {
            val parent = literal.parent
            if (parent is HclFunctionCall) return PathFunctions.argumentTarget(parent, literal)
            val attribute = parent as? HclAttribute ?: (parent as? HclTuple)?.parent as? HclAttribute ?: return null
            val block = attribute.parent as? HclBlock ?: return null
            val kind = attributeKinds[block.typeName to attribute.name.orEmpty()] ?: return null
            return PathTarget(literal, kind)
        }
    }
}

/**
 * Ссылка с имени функции (`find_in_parent_folders`, `read_terragrunt_config`, ...) на файл, к которому она обращается.
 * Нужна для вызова без аргументов, где нет строки, по которой можно кликнуть.
 */
class FunctionPathReference(
    call: HclFunctionCall,
    private val target: PathTarget,
) : PsiReferenceBase<HclFunctionCall>(call, call.nameRange, true) {
    override fun resolve(): PsiFileSystemItem? = (element.containingFile as? HclFile)?.let(target::resolve)

    /** Имя встроенной функции не зависит от имени файла, поэтому при переименовании файла не меняется. */
    override fun handleElementRename(newElementName: String): PsiElement = element

    companion object {
        fun forCall(call: HclFunctionCall): Array<PsiReference> {
            val target = PathFunctions.callTarget(call) ?: return PsiReference.EMPTY_ARRAY
            return arrayOf(FunctionPathReference(call, target))
        }
    }
}
