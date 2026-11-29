package dev.dd.taskssidebar.ui

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowAnchor
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory
import dev.dd.taskssidebar.TasksSidebarSession

/**
 * Фабрика сайдбара задач. Один и тот же UI для всех профилей Jira и ClickUp.
 * Кнопка окна — в нижней группе правой полосы (якорь right, split/secondary).
 */
class TasksSidebarToolWindowFactory :
  ToolWindowFactory,
  DumbAware {
  override fun createToolWindowContent(
    project: Project,
    toolWindow: ToolWindow,
  ) {
    // Заголовок на полосе — отображаемое имя плагина; id окна не меняем.
    toolWindow.stripeTitle = "Tasks Sidebar [dd]"
    // Публичный API: то же, что secondary="true" в plugin.xml и split: true в YAML.
    toolWindow.setAnchor(ToolWindowAnchor.RIGHT, null)
    toolWindow.setSplitMode(true, null)
    val panel = TasksSidebarPanel(TasksSidebarSession.fromIde())
    TasksSidebarSnapshot.install(panel)
    val content = ContentFactory.getInstance().createContent(panel, "", false)
    content.isCloseable = false
    toolWindow.contentManager.addContent(content)
  }
}
