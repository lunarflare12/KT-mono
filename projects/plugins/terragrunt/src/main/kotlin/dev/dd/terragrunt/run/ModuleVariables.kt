package dev.dd.terragrunt.run

import com.intellij.execution.RunManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclObjectElement
import dev.dd.hcl.psi.HclStringLiteral
import dev.dd.terragruntmodel.TerraformModule
import dev.dd.terragruntmodel.TerragruntConfig

/**
 * Переменные модуля Terraform для каталога с terragrunt.hcl.
 * Обязательные переменные без значения в inputs включены, остальные добавляются выключенными со значением по умолчанию.
 */
object ModuleVariables {
    fun forPath(
        project: Project,
        path: String,
    ): List<TerragruntVariable> =
        LocalFileSystem
            .getInstance()
            .findFileByPath(path)
            ?.let { forDirectory(project, it) }
            .orEmpty()

    fun forDirectory(
        project: Project,
        directory: VirtualFile,
    ): List<TerragruntVariable> =
        ReadAction.computeBlocking<List<TerragruntVariable>, RuntimeException> {
            val file = directory.findChild(HclFile.TERRAGRUNT_FILE_NAME)?.let { PsiManager.getInstance(project).findFile(it) } as? HclFile
            if (file == null) emptyList() else fromConfig(TerragruntConfig.of(file))
        }

    private fun fromConfig(config: TerragruntConfig): List<TerragruntVariable> {
        val inputs = config.effectiveInputs.associateBy { it.name }
        return config.module?.variables.orEmpty().mapNotNull { variable ->
            val name = variable.name ?: return@mapNotNull null
            val input = inputs[name]
            val inputValue = ((input?.declaration as? HclObjectElement)?.value as? HclStringLiteral)?.literalValue
            val required = TerraformModule.isRequired(variable) && input == null
            TerragruntVariable(name, inputValue ?: TerraformModule.defaultValue(variable).orEmpty(), enabled = required)
        }
    }
}

/** Имена переменных окружения для автодополнения в get_env(): окружение IDE и конфигурации запуска Terragrunt. */
object TerragruntEnvironmentNames {
    fun collect(project: Project): Map<String, String> {
        val result = sortedMapOf<String, String>()
        System.getenv().keys.forEach { result[it] = "environment" }
        RunManager
            .getInstance(project)
            .getConfigurationsList(TerragruntRunConfigurationType.getInstance())
            .filterIsInstance<TerragruntRunConfiguration>()
            .forEach { configuration ->
                val source = "run configuration '${configuration.name}'"
                configuration.settings.environment.envs.keys
                    .forEach { result[it] = source }
                configuration.settings.variables.forEach { result[TerragruntCommandLineBuilder.TF_VAR_PREFIX + it.name] = source }
            }
        return result
    }
}
