package dev.dd.projectdefaults

import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBList
import com.intellij.util.ui.JBUI
import dev.dd.projectdefaults.apply.TemplateApplier
import dev.dd.projectdefaults.config.PluginSettings
import dev.dd.projectdefaults.config.ProjectTemplate
import dev.dd.projectdefaults.config.TemplateStore
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.ListSelectionModel

/**
 * Страница Settings → Tools → Project Templates.
 * Список шаблонов, создание, захват текущего проекта, дублирование,
 * переименование, удаление и выбор шаблона по умолчанию.
 */
class ProjectDefaultsConfigurable : SearchableConfigurable {
    private var form: SettingsForm? = null

    override fun getId(): String = ID

    override fun getDisplayName(): String = "Project Templates"

    override fun createComponent(): JComponent {
        val created = SettingsForm()
        form = created
        created.reload()
        return created.panel
    }

    override fun isModified(): Boolean = false

    override fun apply() {
        // Изменения пишутся на диск сразу кнопками формы.
    }

    override fun reset() {
        form?.reload()
    }

    override fun disposeUIResources() {
        form = null
    }

    private class SettingsForm {
        val panel = JPanel(BorderLayout(8, 8))
        private val model = DefaultListModel<String>()
        private val list = JBList(model)
        private val details = JTextArea()
        private val defaultLabel = JLabel()
        private val exclusions = JTextArea()

        init {
            list.selectionMode = ListSelectionModel.SINGLE_SELECTION
            list.addListSelectionListener { refreshDetails() }
            details.isEditable = false
            details.lineWrap = true
            details.wrapStyleWord = true
            exclusions.lineWrap = true
            exclusions.rows = 3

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
            addButton("Set as default") { setDefault() }
            addButton("New empty") { newEmpty() }
            addButton("Capture from current project") { capture() }
            addButton("Duplicate") { duplicate() }
            addButton("Rename") { rename() }
            addButton("Delete") { delete() }
            addButton("Apply to current project") { applyCurrent() }
            addButton("Apply to all open projects") { applyAll() }
            addButton("Save exclusions") { saveExclusions() }

            val left = JPanel(BorderLayout(0, 8))
            left.add(JLabel("Templates"), BorderLayout.NORTH)
            left.add(JScrollPane(list), BorderLayout.CENTER)
            left.add(buttons, BorderLayout.EAST)

            val right = JPanel(BorderLayout(0, 8))
            right.add(defaultLabel, BorderLayout.NORTH)
            right.add(JScrollPane(details), BorderLayout.CENTER)
            val exclusionPanel = JPanel(BorderLayout())
            exclusionPanel.add(JLabel("Exclusion paths (one per line)"), BorderLayout.NORTH)
            exclusionPanel.add(JScrollPane(exclusions), BorderLayout.CENTER)
            right.add(exclusionPanel, BorderLayout.SOUTH)

            panel.border = JBUI.Borders.empty(8)
            panel.add(left, BorderLayout.CENTER)
            panel.add(right, BorderLayout.SOUTH)
        }

        fun reload() {
            TemplateStore.ensureInitialized()
            val settings = TemplateStore.loadSettings()
            model.clear()
            TemplateStore.listTemplates().forEach { template -> model.addElement(template.name) }
            defaultLabel.text = "Default template: ${settings.defaultTemplate}"
            exclusions.text = settings.exclusions.joinToString("\n")
            if (model.size() > 0) {
                val index = (0 until model.size()).firstOrNull { model.get(it) == settings.defaultTemplate } ?: 0
                list.selectedIndex = index
            }
            refreshDetails()
        }

        private fun selectedName(): String? = list.selectedValue

        private fun refreshDetails() {
            val name = selectedName()
            if (name == null) {
                details.text = ""
                return
            }
            val template = TemplateStore.loadTemplateByName(name)
            details.text = template?.let { describe(it) }.orEmpty()
        }

        private fun describe(template: ProjectTemplate): String {
            val windows =
                template.toolWindows.joinToString("\n") { window ->
                    "  - ${window.id}: anchor=${window.anchor} stripe=${window.showStripeButton} split=${window.split}"
                }
            val removals =
                template.toolbarRemovals.joinToString("\n") { removal ->
                    "  - ${removal.actionId} from ${removal.groupId ?: removal.groupPath.joinToString("/")}"
                }
            return buildString {
                append("name: ${template.name}\n")
                append("more_tool_windows.side: ${template.moreToolWindowsSide}\n")
                append("tool_windows:\n")
                append(windows.ifEmpty { "  (none)" })
                append("\ntoolbar.remove:\n")
                append(removals.ifEmpty { "  (none)" })
                append("\nformat_on_save: ${template.formatOnSave}")
                append("\neditorconfig.create_if_missing: ${template.editorconfig?.createIfMissing}")
            }
        }

        private fun setDefault() {
            val name = selectedName() ?: return
            TemplateStore.setDefault(name)
            reload()
        }

        private fun newEmpty() {
            val name = askName("New template") ?: return
            TemplateStore.saveTemplate(ProjectTemplate(name = name))
            reload()
            list.setSelectedValue(name, true)
        }

        private fun capture() {
            val project = ProjectManager.getInstance().openProjects.firstOrNull()
            if (project == null) {
                Messages.showErrorDialog(panel, "Open a project first.", "Capture Project Template")
                return
            }
            val name = askName("Capture template") ?: return
            TemplateStore.saveTemplate(TemplateApplier.capture(project, name))
            reload()
            list.setSelectedValue(name, true)
        }

        private fun duplicate() {
            val current = selectedName() ?: return
            val source = TemplateStore.loadTemplateByName(current) ?: return
            val name = askName("Duplicate template", "$current-copy") ?: return
            TemplateStore.saveTemplate(source.copy(name = name))
            reload()
            list.setSelectedValue(name, true)
        }

        private fun rename() {
            val current = selectedName() ?: return
            val name = askName("Rename template", current) ?: return
            try {
                TemplateStore.renameTemplate(current, name)
            } catch (error: Exception) {
                Messages.showErrorDialog(panel, error.message, "Rename Template")
                return
            }
            reload()
            list.setSelectedValue(name, true)
        }

        private fun delete() {
            val name = selectedName() ?: return
            try {
                TemplateStore.deleteTemplate(name)
            } catch (error: Exception) {
                Messages.showErrorDialog(panel, error.message, "Delete Template")
                return
            }
            reload()
        }

        private fun applyCurrent() {
            val project = ProjectManager.getInstance().openProjects.firstOrNull()
            if (project == null) {
                return
            }
            TemplateApplier.applyDefaultTo(project)
        }

        private fun applyAll() {
            for (project in ProjectManager.getInstance().openProjects) {
                TemplateApplier.applyDefaultTo(project)
            }
        }

        private fun saveExclusions() {
            val paths =
                exclusions.text
                    .split('\n')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            val settings = PluginSettings(TemplateStore.loadSettings().defaultTemplate, paths)
            TemplateStore.saveSettings(settings)
            reload()
        }

        private fun askName(
            title: String,
            initial: String? = null,
        ): String? {
            val value = Messages.showInputDialog(panel, "Template name", title, null, initial, null)?.trim()
            return value?.takeIf { it.isNotEmpty() }
        }
    }

    companion object {
        const val ID = "dd.project.templates"
    }
}
