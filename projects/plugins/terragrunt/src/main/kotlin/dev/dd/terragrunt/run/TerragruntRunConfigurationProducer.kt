package dev.dd.terragrunt.run

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiElement
import dev.dd.hcl.psi.HclFile

/** Что запускать для выбранного в редакторе или дереве проекта элемента. */
data class TerragruntRunTarget(
    val directory: VirtualFile,
    val command: String,
) {
    companion object {
        private const val SEARCH_DEPTH = 6

        /**
         * terragrunt.hcl или каталог с ним запускают `plan`,
         * каталог, внутри которого есть модули Terragrunt, запускает `run --all plan`.
         */
        fun of(element: PsiElement?): TerragruntRunTarget? =
            when (element) {
                null -> {
                    null
                }

                is PsiDirectory -> {
                    ofDirectory(element.virtualFile)
                }

                else -> {
                    (element.containingFile as? HclFile)
                        ?.takeIf { it.isTerragruntUnit }
                        ?.directory
                        ?.let { TerragruntRunTarget(it, TerragruntCommands.PLAN) }
                }
            }

        private fun ofDirectory(directory: VirtualFile): TerragruntRunTarget? =
            when {
                directory.findChild(HclFile.TERRAGRUNT_FILE_NAME) != null -> TerragruntRunTarget(directory, TerragruntCommands.PLAN)
                containsUnits(directory, SEARCH_DEPTH) -> TerragruntRunTarget(directory, TerragruntCommands.RUN_ALL_PLAN)
                else -> null
            }

        private fun containsUnits(
            directory: VirtualFile,
            depth: Int,
        ): Boolean =
            depth > 0 &&
                directory.children.any { child ->
                    child.isDirectory && !child.name.startsWith(".") &&
                        (child.findChild(HclFile.TERRAGRUNT_FILE_NAME) != null || containsUnits(child, depth - 1))
                }
    }
}

/** Создание конфигурации Terragrunt из контекста: «Run» на terragrunt.hcl или на каталоге. */
class TerragruntRunConfigurationProducer : LazyRunConfigurationProducer<TerragruntRunConfiguration>() {
    override fun getConfigurationFactory(): ConfigurationFactory = TerragruntRunConfigurationType.getInstance().factory

    override fun setupConfigurationFromContext(
        configuration: TerragruntRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>,
    ): Boolean {
        val target = TerragruntRunTarget.of(context.psiLocation) ?: return false
        configuration.settings = configuration.settings.copy(workingDirectory = target.directory.path, command = target.command)
        configuration.name = configuration.suggestedName()
        return true
    }

    override fun isConfigurationFromContext(
        configuration: TerragruntRunConfiguration,
        context: ConfigurationContext,
    ): Boolean {
        val target = TerragruntRunTarget.of(context.psiLocation) ?: return false
        return configuration.settings.workingDirectory == target.directory.path && configuration.settings.command == target.command
    }
}
