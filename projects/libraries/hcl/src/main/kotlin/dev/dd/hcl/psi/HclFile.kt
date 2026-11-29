package dev.dd.hcl.psi

import com.intellij.extapi.psi.PsiFileBase
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.FileViewProvider
import dev.dd.hcl.lang.HclFileType
import dev.dd.hcl.lang.HclLanguage

/** Файл HCL: terragrunt.hcl, root.hcl, *.tf и т. д. */
public class HclFile(
    viewProvider: FileViewProvider,
) : PsiFileBase(viewProvider, HclLanguage),
    HclBodyOwner {
    override fun getFileType(): FileType = HclFileType

    /** Файл модуля Terraform, а не конфигурация Terragrunt. */
    public val isTerraformFile: Boolean
        get() = name.endsWith(".tf")

    /** Конфигурация модуля Terragrunt, которую можно запускать. */
    public val isTerragruntUnit: Boolean
        get() = name == TERRAGRUNT_FILE_NAME

    /** Реальный файл на диске, даже если это копия для автодополнения. */
    public val physicalFile: VirtualFile?
        get() = originalFile.virtualFile ?: viewProvider.virtualFile

    public val directory: VirtualFile?
        get() = physicalFile?.parent

    override fun toString(): String = "HclFile:$name"

    public companion object {
        public const val TERRAGRUNT_FILE_NAME: String = "terragrunt.hcl"
    }
}
