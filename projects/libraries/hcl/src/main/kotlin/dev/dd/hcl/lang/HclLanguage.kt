package dev.dd.hcl.lang

import com.intellij.icons.AllIcons
import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import javax.swing.Icon

/** Язык HCL в том виде, в котором его используют Terragrunt и Terraform. */
public object HclLanguage : Language("TerragruntHCL") {
    override fun getDisplayName(): String = "Terragrunt HCL"
}

/** Тип файлов *.hcl, *.tf и *.tfvars. */
public object HclFileType : LanguageFileType(HclLanguage) {
    override fun getName(): String = "Terragrunt HCL"

    override fun getDescription(): String = "Terragrunt / Terraform HCL configuration"

    override fun getDefaultExtension(): String = "hcl"

    override fun getIcon(): Icon = AllIcons.FileTypes.Config
}
