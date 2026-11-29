package dev.dd.taskssidebar.ui

import com.intellij.openapi.ui.DialogWrapper
import dev.dd.taskssidebar.config.SecretStore
import dev.dd.taskssidebar.config.TaskProfile
import java.awt.Component
import javax.swing.JComponent

/**
 * Диалог создания и правки профиля с выбором сервиса и полем токена.
 */
class ProfileEditorDialog(
    existing: TaskProfile?,
    newId: String,
    secrets: SecretStore,
    tester: ConnectionTester = DefaultConnectionTester,
) : DialogWrapper(true) {
    val form =
        ProfileEditorPanel(
            tester = tester,
            storedToken = { existing?.id?.let { secrets.getToken(it) } },
        )

    init {
        title = if (existing == null) "Add profile" else "Edit profile"
        form.load(existing, newId)
        init()
    }

    override fun createCenterPanel(): JComponent = form

    fun result(): ProfileDraft? {
        val draft = form.draft()
        if (draft.name.isBlank()) {
            return null
        }
        return draft
    }

    companion object {
        fun show(
            parent: Component?,
            existing: TaskProfile?,
            newId: String,
            secrets: SecretStore,
            tester: ConnectionTester = DefaultConnectionTester,
        ): ProfileDraft? {
            val dialog = ProfileEditorDialog(existing, newId, secrets, tester)
            return if (dialog.showAndGet()) dialog.result() else null
        }
    }
}
