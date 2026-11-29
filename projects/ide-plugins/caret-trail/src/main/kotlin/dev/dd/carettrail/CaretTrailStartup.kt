package dev.dd.carettrail

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.editor.event.EditorFactoryEvent
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

/**
 * В CLion/WebStorm 2026.3 тема EditorFactoryListener как application-listener не доставляется,
 * поэтому след не подключался. При первом открытии проекта слушатель регистрируется
 * напрямую в EditorFactory, и оверлей вешается на уже открытые редакторы.
 * CaretTrail.editorCreated повторно уже прикреплённые редакторы пропускает.
 */
class CaretTrailStartup : ProjectActivity {
    override suspend fun execute(project: Project) {
        ApplicationManager.getApplication().invokeLater {
            CaretTrailProof.install()
            if (alreadyAttached) {
                return@invokeLater
            }
            alreadyAttached = true
            try {
                val factory = EditorFactory.getInstance()
                val trail = CaretTrail()
                factory.addEditorFactoryListener(trail, ApplicationManager.getApplication())
                var count = 0
                for (editor in factory.allEditors) {
                    trail.editorCreated(EditorFactoryEvent(factory, editor))
                    count++
                }
                LOG.info("CaretTrail: attached via EditorFactory, existing editors=$count")
            } catch (error: Throwable) {
                LOG.warn("CaretTrail: startup attach failed", error)
            }
        }
    }

    companion object {
        private val LOG = Logger.getInstance(CaretTrailStartup::class.java)

        @Volatile
        private var alreadyAttached = false
    }
}
