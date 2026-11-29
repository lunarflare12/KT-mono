package dev.dd.terragrunt.run

import com.intellij.execution.configuration.EnvironmentVariablesData
import java.io.File

/** Переменная Terraform, с которой запускается команда. Отключённые переменные сохраняются, но не передаются. */
data class TerragruntVariable(
    val name: String,
    val value: String,
    val enabled: Boolean = true,
)

/** Способ передачи переменных в Terraform. */
enum class VariablePassMode(
    val title: String,
) {
    ENVIRONMENT("TF_VAR_* environment variables"),
    ARGUMENTS("-var command-line arguments"),
}

/** Типовые команды для выпадающего списка и действий в гуттере. */
object TerragruntCommands {
    const val PLAN = "plan"
    const val RUN_ALL_PLAN = "run --all plan"

    val presets =
        listOf(
            PLAN,
            "apply",
            "init",
            "validate",
            "output",
            "destroy",
            "show",
            "refresh",
            "providers",
            "console",
            RUN_ALL_PLAN,
            "run --all apply",
            "run --all init",
            "run --all validate",
            "run --all destroy",
            "run-all plan",
            "run-all apply",
            "hcl fmt",
            "hcl validate",
            "render --format json",
        )

    /** Команды, которые предлагаются в гуттере terragrunt.hcl. */
    val gutterCommands = listOf(PLAN, "apply", "init", "validate")
}

/** Все параметры конфигурации запуска Terragrunt. Неизменяемые, чтобы копирование было безопасным. */
data class TerragruntRunSettings(
    val binaryPath: String = "terragrunt",
    val command: String = TerragruntCommands.PLAN,
    val workingDirectory: String = "",
    val arguments: String = "",
    val variables: List<TerragruntVariable> = emptyList(),
    val passMode: VariablePassMode = VariablePassMode.ENVIRONMENT,
    val varFiles: List<String> = emptyList(),
    val environment: EnvironmentVariablesData = EnvironmentVariablesData.DEFAULT,
    val nonInteractive: Boolean = false,
) {
    val enabledVariables: List<TerragruntVariable>
        get() = variables.filter { it.enabled }

    /** Добавляет переменные, которых ещё нет в списке, сохраняя уже заданные значения. */
    fun withMergedVariables(extra: List<TerragruntVariable>): TerragruntRunSettings {
        val known = variables.map { it.name }.toSet()
        return copy(variables = variables + extra.filter { it.name !in known })
    }

    /** Текст первой найденной ошибки настроек или null. */
    fun validate(): String? {
        val names = enabledVariables.map { it.name }
        return when {
            binaryPath.isBlank() -> "Terragrunt executable is not specified"
            command.isBlank() -> "Command is not specified"
            workingDirectory.isBlank() -> "Working directory is not specified"
            !File(workingDirectory).isDirectory -> "Working directory does not exist: $workingDirectory"
            names.any { !isValidVariableName(it) } -> "Invalid variable name: '${names.first { !isValidVariableName(it) }}'"
            names.size != names.toSet().size -> "Duplicate variable: '${names.groupBy { it }.filterValues { it.size > 1 }.keys.first()}'"
            else -> varFiles.firstOrNull { !resolveVarFile(it).isFile }?.let { "Var file does not exist: $it" }
        }
    }

    /** Var-файл относительно рабочего каталога: Terragrunt запускает Terraform в своём кэше, поэтому путь делается абсолютным. */
    fun resolveVarFile(path: String): File {
        val file = File(path)
        return if (file.isAbsolute) file else File(workingDirectory, path).normalize()
    }

    companion object {
        fun isValidVariableName(name: String): Boolean =
            name.isNotEmpty() && (name[0].isLetter() || name[0] == '_') && name.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }
}
