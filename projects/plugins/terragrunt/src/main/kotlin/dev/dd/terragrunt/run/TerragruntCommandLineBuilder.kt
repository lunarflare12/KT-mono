package dev.dd.terragrunt.run

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.util.execution.ParametersListUtil

/**
 * Строит командную строку Terragrunt из настроек: бинарник, необязательный `--non-interactive`, команда,
 * файлы `-var-file=...`, переменные `-var name=value` и дополнительные аргументы.
 * Переменные в режиме окружения передаются как `TF_VAR_<name>`.
 */
class TerragruntCommandLineBuilder(
    private val settings: TerragruntRunSettings,
) {
    fun build(): GeneralCommandLine {
        val commandLine =
            GeneralCommandLine(settings.binaryPath)
                .withWorkDirectory(settings.workingDirectory)
                .withParentEnvironmentType(parentEnvironment())
        commandLine.addParameters(parameters())
        commandLine.withEnvironment(environment())
        return commandLine
    }

    fun parameters(): List<String> =
        buildList {
            if (settings.nonInteractive) add("--non-interactive")
            addAll(ParametersListUtil.parse(settings.command))
            settings.varFiles.forEach { add("-var-file=${settings.resolveVarFile(it).path}") }
            if (settings.passMode == VariablePassMode.ARGUMENTS) {
                settings.enabledVariables.forEach {
                    add("-var")
                    add("${it.name}=${it.value}")
                }
            }
            addAll(ParametersListUtil.parse(settings.arguments))
        }

    /** Пользовательские переменные окружения; переменные Terraform имеют приоритет над ними. */
    fun environment(): Map<String, String> =
        buildMap {
            putAll(settings.environment.envs)
            if (settings.passMode == VariablePassMode.ENVIRONMENT) {
                settings.enabledVariables.forEach { put(TF_VAR_PREFIX + it.name, it.value) }
            }
        }

    private fun parentEnvironment(): GeneralCommandLine.ParentEnvironmentType =
        if (settings.environment.isPassParentEnvs) {
            GeneralCommandLine.ParentEnvironmentType.CONSOLE
        } else {
            GeneralCommandLine.ParentEnvironmentType.NONE
        }

    companion object {
        const val TF_VAR_PREFIX = "TF_VAR_"
    }
}
