package dev.dd.sample

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAware
import dev.dd.platformutils.SampleNotifier

/**
 * Показывает уведомление, собранное из общих модулей монорепозитория.
 */
class ShowSampleInfoAction :
    AnAction(),
    DumbAware {
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun actionPerformed(event: AnActionEvent) {
        SampleNotifier.showGreeting(event.project)
    }
}
