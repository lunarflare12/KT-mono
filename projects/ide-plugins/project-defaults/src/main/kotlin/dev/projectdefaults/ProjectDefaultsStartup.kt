package dev.projectdefaults

import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import dev.projectdefaults.apply.TemplateApplier
import dev.projectdefaults.config.TemplateStore

/**
 * На каждое открытие проекта применяет шаблон по умолчанию,
 * если путь проекта не входит в список исключений из конфига.
 */
class ProjectDefaultsStartup : ProjectActivity {
  override suspend fun execute(project: Project) {
    try {
      TemplateStore.ensureInitialized()
      TemplateApplier.applyDefaultTo(project)
    } catch (error: Throwable) {
      LOG.warn("ProjectDefaults: startup apply failed", error)
    }
  }

  companion object {
    private val LOG = Logger.getInstance(ProjectDefaultsStartup::class.java)
  }
}
