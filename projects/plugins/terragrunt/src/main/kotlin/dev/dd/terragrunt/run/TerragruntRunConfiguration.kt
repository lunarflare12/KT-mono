package dev.dd.terragrunt.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.LocatableConfigurationBase
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.process.KillableColoredProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.icons.AllIcons
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import org.jdom.Element
import java.io.File

/** Тип конфигурации запуска «Terragrunt». */
class TerragruntRunConfigurationType : ConfigurationTypeBase(ID, "Terragrunt", "Run Terragrunt commands", AllIcons.Actions.Execute) {
    init {
        addFactory(TerragruntConfigurationFactory(this))
    }

    val factory: ConfigurationFactory
        get() = configurationFactories.single()

    companion object {
        const val ID = "TerragruntRunConfiguration"

        fun getInstance(): TerragruntRunConfigurationType =
            ConfigurationTypeUtil.findConfigurationType(TerragruntRunConfigurationType::class.java)
    }
}

/** Фабрика конфигураций Terragrunt. */
class TerragruntConfigurationFactory(
    type: TerragruntRunConfigurationType,
) : ConfigurationFactory(type) {
    override fun getId(): String = "Terragrunt"

    override fun createTemplateConfiguration(project: Project): RunConfiguration = TerragruntRunConfiguration(project, this, "Terragrunt")
}

/** Конфигурация запуска команды Terragrunt с набором переменных. */
class TerragruntRunConfiguration(
    project: Project,
    factory: ConfigurationFactory,
    name: String,
) : LocatableConfigurationBase<RunProfileState>(project, factory, name) {
    var settings: TerragruntRunSettings = TerragruntRunSettings()

    override fun getConfigurationEditor(): SettingsEditor<out RunConfiguration> = TerragruntRunSettingsEditor(project)

    override fun checkConfiguration() {
        settings.validate()?.let { throw RuntimeConfigurationError(it) }
    }

    override fun getState(
        executor: Executor,
        environment: ExecutionEnvironment,
    ): RunProfileState {
        settings.validate()?.let { throw ExecutionException(it) }
        return TerragruntCommandLineState(environment, settings)
    }

    override fun suggestedName(): String {
        val directory = File(settings.workingDirectory).name
        return if (directory.isEmpty()) "terragrunt ${settings.command}" else "terragrunt ${settings.command} ($directory)"
    }

    override fun readExternal(element: Element) {
        super.readExternal(element)
        settings = TerragruntRunSettingsSerializer.read(element)
    }

    override fun writeExternal(element: Element) {
        super.writeExternal(element)
        TerragruntRunSettingsSerializer.write(settings, element)
    }
}

/** Запуск процесса Terragrunt с выводом в стандартную консоль. */
class TerragruntCommandLineState(
    environment: ExecutionEnvironment,
    private val settings: TerragruntRunSettings,
) : CommandLineState(environment) {
    override fun startProcess(): ProcessHandler {
        val handler = KillableColoredProcessHandler(TerragruntCommandLineBuilder(settings).build())
        ProcessTerminatedListener.attach(handler)
        return handler
    }
}
