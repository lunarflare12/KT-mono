package dev.dd.carettrail

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.options.ShowSettingsUtil

/** Пункт Tools | Cursor Trail… открывает страницу настроек плагина. */
class CursorTrailSettingsAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        ShowSettingsUtil.getInstance().showSettingsDialog(event.project, CaretTrailConfigurable.ID)
    }

    // Java-метод AnAction: компилятор 263 не принимает его как override val.
    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
}
