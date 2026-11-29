package dev.dd.statusbar

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * Точка входа вместо устаревшего ProjectManagerListener.projectOpened:
 * для каждого открытого проекта запускает отложенное применение оверлея.
 */
class TransparentStatusBarStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        TransparentStatusBar.projectStarted(project)
    }
}
