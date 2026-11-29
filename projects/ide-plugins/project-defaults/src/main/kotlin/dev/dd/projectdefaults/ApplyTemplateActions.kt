package dev.dd.projectdefaults

import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.Messages
import dev.dd.projectdefaults.apply.TemplateApplier
import dev.dd.projectdefaults.config.TemplateStore

class ApplyTemplateToCurrentAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project
        if (project == null) {
            return
        }
        TemplateStore.ensureInitialized()
        TemplateApplier.applyDefaultTo(project)
    }
}

class ApplyTemplateToAllOpenAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        TemplateStore.ensureInitialized()
        for (project in ProjectManager.getInstance().openProjects) {
            TemplateApplier.applyDefaultTo(project)
        }
    }
}

class CaptureTemplateAction : AnAction() {
    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project
        if (project == null) {
            return
        }
        TemplateStore.ensureInitialized()
        val name =
            Messages
                .showInputDialog(
                    project,
                    "Template name",
                    "Capture Project Template",
                    null,
                )?.trim()
                .orEmpty()
        if (name.isEmpty()) {
            return
        }
        val template = TemplateApplier.capture(project, name)
        TemplateStore.saveTemplate(template)
    }
}
