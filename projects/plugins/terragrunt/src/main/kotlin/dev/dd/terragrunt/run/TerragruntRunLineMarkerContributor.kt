package dev.dd.terragrunt.run

import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.RunnerAndConfigurationSettings
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.lineMarker.ExecutorAction
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import dev.dd.hcl.lang.HclTokenTypes
import dev.dd.hcl.psi.HclFile
import dev.dd.hcl.psi.HclNamedElement

/**
 * Значок запуска в гуттере на первой строке terragrunt.hcl:
 * стандартные Run/Debug, быстрые команды и запуск с вводом переменных.
 */
class TerragruntRunLineMarkerContributor : RunLineMarkerContributor() {
  override fun getInfo(element: PsiElement): Info? {
    if (element.node.elementType != HclTokenTypes.IDENTIFIER) return null
    val file = element.containingFile as? HclFile ?: return null
    if (!file.isTerragruntUnit) return null
    val firstItem = PsiTreeUtil.getChildOfType(file, HclNamedElement::class.java) ?: return null
    if (firstItem.firstChild != element) return null
    val directory = file.directory ?: return null
    val actions =
      buildList<AnAction> {
        addAll(ExecutorAction.getActions(0))
        add(Separator.getInstance())
        TerragruntCommands.gutterCommands.forEach { add(RunTerragruntCommandAction(directory, it, askForVariables = false)) }
        add(Separator.getInstance())
        add(RunTerragruntCommandAction(directory, TerragruntCommands.PLAN, askForVariables = true))
        add(RunTerragruntCommandAction(directory, "apply", askForVariables = true))
      }
    return Info(AllIcons.RunConfigurations.TestState.Run, actions.toTypedArray()) { "Run Terragrunt" }
  }
}

/** Быстрый запуск команды Terragrunt для каталога; с [askForVariables] сначала открывается диалог с переменными модуля. */
class RunTerragruntCommandAction(
  private val directory: VirtualFile,
  private val command: String,
  private val askForVariables: Boolean,
) : DumbAwareAction(
  if (askForVariables) "terragrunt $command with variables…" else "terragrunt $command",
  null,
  if (askForVariables) AllIcons.Actions.Edit else AllIcons.Actions.Execute,
) {
  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    TerragruntLauncher.launch(project, directory, command, askForVariables)
  }
}

/** Создание и запуск конфигураций Terragrunt из действий. */
object TerragruntLauncher {
  /**
   * Берёт настройки существующей конфигурации этого каталога (бинарник, переменные, окружение),
   * подставляет команду и запускает. При запросе переменных конфигурация сохраняется для повторных запусков.
   */
  fun launch(
    project: Project,
    directory: VirtualFile,
    command: String,
    askForVariables: Boolean,
  ) {
    val runManager = RunManager.getInstance(project)
    val base = findForDirectory(project, directory)?.settings ?: TerragruntRunSettings()
    var settings = base.copy(command = command, workingDirectory = directory.path)
    if (askForVariables) settings = settings.withMergedVariables(ModuleVariables.forDirectory(project, directory))
    val runSettings =
      runManager.createConfiguration(
        "terragrunt $command (${directory.name})",
        TerragruntRunConfigurationType.getInstance().factory,
      )
    (runSettings.configuration as TerragruntRunConfiguration).settings = settings
    val executor = DefaultRunExecutor.getRunExecutorInstance()
    if (askForVariables) {
      if (!editTerragruntConfiguration(project, runSettings)) return
      runManager.addConfiguration(runSettings)
    } else {
      runManager.setTemporaryConfiguration(runSettings)
    }
    runManager.selectedConfiguration = runSettings
    ProgramRunnerUtil.executeConfiguration(runSettings, executor)
  }

  fun findForDirectory(
    project: Project,
    directory: VirtualFile,
  ): TerragruntRunConfiguration? = RunManager
    .getInstance(project)
    .getConfigurationsList(TerragruntRunConfigurationType.getInstance())
    .filterIsInstance<TerragruntRunConfiguration>()
    .firstOrNull { it.settings.workingDirectory == directory.path }

  /** Публичный диалог настроек. RunDialog — внутренний API и верификатором запрещён. */
  private fun editTerragruntConfiguration(
    project: Project,
    runSettings: RunnerAndConfigurationSettings,
  ): Boolean {
    val configuration = runSettings.configuration as TerragruntRunConfiguration
    val editor = TerragruntRunSettingsEditor(project)
    editor.reset(configuration)
    val dialog =
      object : DialogWrapper(project, true) {
        init {
          title = "Run Terragrunt"
          init()
        }

        override fun createCenterPanel() = editor.component

        override fun doOKAction() {
          editor.apply(configuration)
          super.doOKAction()
        }

        override fun dispose() {
          editor.dispose()
          super.dispose()
        }
      }
    return dialog.showAndGet()
  }
}
