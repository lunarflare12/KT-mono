package dev.dd.taskssidebar

import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.ui.components.JBList
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.PasswordSafeSecretStore
import dev.dd.taskssidebar.config.SecretStore
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TasksSidebarSettingsStore
import dev.dd.taskssidebar.ui.ProfileEditorDialog
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.ListSelectionModel

/**
 * Страница Settings → Tools → Tasks Sidebar [dd].
 * Здесь создаются и выбираются профили Jira и ClickUp; токены уходят в PasswordSafe.
 */
class TasksSidebarConfigurable : SearchableConfigurable {
    /**
     * Форма живёт только между createComponent() и disposeUIResources().
     * Nullable var здесь — жизненный цикл Swing, не «забыли инициализировать».
     */
    private var form: SettingsForm? = null
    private val secrets: SecretStore = PasswordSafeSecretStore()

    override fun getId(): String = ID

    override fun getDisplayName(): String = "Tasks Sidebar [dd]"

    override fun createComponent(): JComponent {
        val created = SettingsForm(secrets)
        form = created
        created.resetFrom(currentSettings())
        return created.panel
    }

    override fun isModified(): Boolean {
        val currentForm = form ?: return false
        return currentForm.isModified(currentSettings())
    }

    override fun apply() {
        val currentForm = form ?: return
        TasksSidebarSettingsStore.getInstance().update(currentForm.values())
        currentForm.flushPendingTokens()
    }

    override fun reset() {
        form?.resetFrom(currentSettings())
    }

    override fun disposeUIResources() {
        form = null
    }

    private fun currentSettings(): TasksSidebarSettings = TasksSidebarSettingsStore.getInstance().settings()

    private class SettingsForm(
        private val secrets: SecretStore,
    ) {
        val panel = JPanel(BorderLayout(8, 8))
        private val model = DefaultListModel<String>()
        private val list = JBList(model)
        private var profiles: MutableList<TaskProfile> = mutableListOf()
        private var activeId: String? = null
        private val pendingTokens = mutableMapOf<String, String>()
        private var original: TasksSidebarSettings = TasksSidebarSettings()

        init {
            list.selectionMode = ListSelectionModel.SINGLE_SELECTION
            val buttons = JPanel(GridBagLayout())
            val constraints = GridBagConstraints()
            constraints.fill = GridBagConstraints.HORIZONTAL
            constraints.gridx = 0
            constraints.weightx = 1.0
            constraints.insets = JBUI.insets(0, 0, 4, 0)
            var row = 0

            fun addButton(
                title: String,
                action: () -> Unit,
            ) {
                constraints.gridy = row
                row += 1
                val button = JButton(title)
                button.addActionListener { action() }
                buttons.add(button, constraints)
            }
            addButton("Set active") { setActive() }
            addButton("Add profile") { addProfile() }
            addButton("Edit profile") { editProfile() }
            addButton("Delete") { delete() }

            val left = JPanel(BorderLayout(0, 8))
            left.add(JLabel("Profiles"), BorderLayout.NORTH)
            left.add(JScrollPane(list), BorderLayout.CENTER)
            left.add(buttons, BorderLayout.EAST)
            panel.border = JBUI.Borders.empty(8)
            panel.add(left, BorderLayout.CENTER)
        }

        fun resetFrom(settings: TasksSidebarSettings) {
            profiles = settings.profiles.toMutableList()
            activeId = settings.activeProfile()?.id
            pendingTokens.clear()
            original = settings
            reloadList()
        }

        fun values(): TasksSidebarSettings = TasksSidebarSettings(profiles.toList(), activeId)

        fun isModified(settings: TasksSidebarSettings): Boolean = values() != settings || pendingTokens.isNotEmpty()

        fun flushPendingTokens() {
            pendingTokens.forEach { (id, token) -> secrets.setToken(id, token) }
            pendingTokens.clear()
        }

        private fun reloadList() {
            model.clear()
            profiles.forEach { profile ->
                val mark = if (profile.id == activeId) " (active)" else ""
                model.addElement("${profile.name} — ${profile.tracker.label()}$mark")
            }
            val index = profiles.indexOfFirst { it.id == activeId }.takeIf { it >= 0 } ?: 0
            if (model.size() > 0) {
                list.selectedIndex = index
            }
        }

        private fun selected(): TaskProfile? = profiles.getOrNull(list.selectedIndex)

        private fun setActive() {
            activeId = selected()?.id ?: activeId
            reloadList()
        }

        private fun addProfile() {
            val id = "profile-${profiles.size + 1}-${System.currentTimeMillis()}"
            val draft = ProfileEditorDialog.show(panel, existing = null, newId = id, secrets = secrets) ?: return
            if (draft.name.isBlank()) {
                return
            }
            val profile = draft.toProfile()
            profiles.add(profile)
            rememberToken(draft)
            activeId = profile.id
            reloadList()
        }

        private fun editProfile() {
            val index = list.selectedIndex
            val profile = selected() ?: return
            val draft = ProfileEditorDialog.show(panel, existing = profile, newId = profile.id, secrets = secrets) ?: return
            if (draft.name.isBlank()) {
                return
            }
            profiles[index] = draft.toProfile(profile.lists)
            rememberToken(draft)
            reloadList()
        }

        private fun delete() {
            val profile = selected() ?: return
            profiles.removeAll { it.id == profile.id }
            pendingTokens.remove(profile.id)
            secrets.removeToken(profile.id)
            if (activeId == profile.id) {
                activeId = profiles.firstOrNull()?.id
            }
            reloadList()
        }

        private fun rememberToken(draft: dev.dd.taskssidebar.ui.ProfileDraft) {
            if (draft.token.isNotBlank()) {
                pendingTokens[draft.id] = draft.token
            }
        }
    }

    companion object {
        const val ID = "dd.tasks.sidebar"
    }
}
