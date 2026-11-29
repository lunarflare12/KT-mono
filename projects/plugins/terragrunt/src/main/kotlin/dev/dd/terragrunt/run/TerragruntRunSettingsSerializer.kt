package dev.dd.terragrunt.run

import com.intellij.execution.configuration.EnvironmentVariablesData
import org.jdom.Element

/** Сохранение настроек запуска в XML конфигурации запуска (workspace.xml или файлы каталога .run). */
object TerragruntRunSettingsSerializer {
    private const val ROOT = "terragrunt"
    private const val VARIABLE = "variable"
    private const val VAR_FILE = "var-file"

    fun write(
        settings: TerragruntRunSettings,
        element: Element,
    ) {
        val root =
            Element(ROOT)
                .setAttribute("binary", settings.binaryPath)
                .setAttribute("command", settings.command)
                .setAttribute("working-directory", settings.workingDirectory)
                .setAttribute("arguments", settings.arguments)
                .setAttribute("pass-mode", settings.passMode.name)
                .setAttribute("non-interactive", settings.nonInteractive.toString())
        settings.variables.forEach { variable ->
            root.addContent(
                Element(VARIABLE)
                    .setAttribute("name", variable.name)
                    .setAttribute("value", variable.value)
                    .setAttribute("enabled", variable.enabled.toString()),
            )
        }
        settings.varFiles.forEach { root.addContent(Element(VAR_FILE).setAttribute("path", it)) }
        settings.environment.writeExternal(root)
        element.addContent(root)
    }

    fun read(element: Element): TerragruntRunSettings {
        val root = element.getChild(ROOT) ?: return TerragruntRunSettings()
        val defaults = TerragruntRunSettings()
        return TerragruntRunSettings(
            binaryPath = root.getAttributeValue("binary") ?: defaults.binaryPath,
            command = root.getAttributeValue("command") ?: defaults.command,
            workingDirectory = root.getAttributeValue("working-directory").orEmpty(),
            arguments = root.getAttributeValue("arguments").orEmpty(),
            variables =
                root.getChildren(VARIABLE).map {
                    TerragruntVariable(
                        name = it.getAttributeValue("name").orEmpty(),
                        value = it.getAttributeValue("value").orEmpty(),
                        enabled = it.getAttributeValue("enabled") != "false",
                    )
                },
            passMode = VariablePassMode.entries.firstOrNull { it.name == root.getAttributeValue("pass-mode") } ?: defaults.passMode,
            varFiles = root.getChildren(VAR_FILE).mapNotNull { it.getAttributeValue("path") },
            environment = EnvironmentVariablesData.readExternal(root),
            nonInteractive = root.getAttributeValue("non-interactive") == "true",
        )
    }
}
