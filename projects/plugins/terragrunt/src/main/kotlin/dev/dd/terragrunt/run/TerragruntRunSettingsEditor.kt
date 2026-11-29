package dev.dd.terragrunt.run

import com.intellij.execution.configuration.EnvironmentVariablesTextFieldWithBrowseButton
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.CollectionListModel
import com.intellij.ui.ListUtil
import com.intellij.ui.RawCommandLineEditor
import com.intellij.ui.TableUtil
import com.intellij.ui.ToolbarDecorator
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBList
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.listCellRenderer.textListCellRenderer
import com.intellij.ui.table.TableView
import com.intellij.util.ui.ColumnInfo
import com.intellij.util.ui.ListTableModel
import javax.swing.JComponent
import javax.swing.JTable

/** Редактор конфигурации запуска: команда, каталог, переменные, var-файлы и окружение. */
class TerragruntRunSettingsEditor(
    project: Project,
) : SettingsEditor<TerragruntRunConfiguration>() {
    private val binaryField =
        TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(project, FileChooserDescriptorFactory.singleFile().withTitle("Terragrunt Executable"))
        }
    private val commandBox = ComboBox(TerragruntCommands.presets.toTypedArray()).apply { isEditable = true }
    private val workingDirectoryField =
        TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(project, FileChooserDescriptorFactory.singleDir().withTitle("Working Directory"))
        }
    private val argumentsField = RawCommandLineEditor()
    private val nonInteractiveBox = JBCheckBox("Add --non-interactive")
    private val passModeBox =
        ComboBox(VariablePassMode.entries.toTypedArray()).apply {
            renderer = textListCellRenderer("") { mode: VariablePassMode -> mode.title }
        }
    private val variablesPanel = VariablesTablePanel(project) { workingDirectoryField.text }
    private val varFilesPanel = VarFilesPanel(project)
    private val environmentField = EnvironmentVariablesTextFieldWithBrowseButton(project)

    override fun createEditor(): JComponent =
        panel {
            row("Command:") { cell(commandBox).align(AlignX.FILL) }
            row("Working directory:") { cell(workingDirectoryField).align(AlignX.FILL) }
            row("Terragrunt executable:") { cell(binaryField).align(AlignX.FILL) }
            row("Additional arguments:") { cell(argumentsField).align(AlignX.FILL) }
            row { cell(nonInteractiveBox) }
            group("Terraform Variables") {
                row("Pass variables as:") { cell(passModeBox) }
                row { cell(variablesPanel.component).align(Align.FILL) }.resizableRow()
                row("Var files:") { cell(varFilesPanel.component).align(AlignX.FILL) }
            }
            row("Environment variables:") { cell(environmentField).align(AlignX.FILL) }
        }

    override fun resetEditorFrom(configuration: TerragruntRunConfiguration) {
        val settings = configuration.settings
        binaryField.text = settings.binaryPath
        commandBox.selectedItem = settings.command
        workingDirectoryField.text = settings.workingDirectory
        argumentsField.text = settings.arguments
        nonInteractiveBox.isSelected = settings.nonInteractive
        passModeBox.selectedItem = settings.passMode
        variablesPanel.variables = settings.variables
        varFilesPanel.files = settings.varFiles
        environmentField.data = settings.environment
    }

    override fun applyEditorTo(configuration: TerragruntRunConfiguration) {
        configuration.settings =
            TerragruntRunSettings(
                binaryPath = binaryField.text.trim(),
                command =
                    commandBox.editor.item
                        ?.toString()
                        ?.trim()
                        .orEmpty(),
                workingDirectory = workingDirectoryField.text.trim(),
                arguments = argumentsField.text,
                variables = variablesPanel.variables,
                passMode = passModeBox.item ?: VariablePassMode.ENVIRONMENT,
                varFiles = varFilesPanel.files,
                environment = environmentField.data,
                nonInteractive = nonInteractiveBox.isSelected,
            )
    }
}

/** Строка таблицы переменных; изменяемая, потому что её редактирует таблица. */
private class VariableRow(
    var enabled: Boolean,
    var name: String,
    var value: String,
) {
    fun toVariable() = TerragruntVariable(name.trim(), value, enabled)

    companion object {
        fun of(variable: TerragruntVariable) = VariableRow(variable.enabled, variable.name, variable.value)
    }
}

/** Таблица переменных Terraform с кнопкой заполнения из модуля. */
private class VariablesTablePanel(
    private val project: Project,
    private val workingDirectory: () -> String,
) {
    private val model = ListTableModel<VariableRow>(EnabledColumn, NameColumn, ValueColumn)
    private val table = TableView(model)

    val component: JComponent =
        ToolbarDecorator
            .createDecorator(table)
            .setAddAction {
                table.stopEditing()
                model.addRow(VariableRow(true, "", ""))
                val row = model.rowCount - 1
                table.selectionModel.setSelectionInterval(row, row)
                table.editCellAt(row, 1)
            }.setRemoveAction {
                table.stopEditing()
                TableUtil.removeSelectedItems(table)
            }.addExtraAction(
                object : DumbAwareAction(
                    "Add Module Variables",
                    "Add variables declared in the Terraform module of terragrunt.hcl",
                    AllIcons.Nodes.Parameter,
                ) {
                    override fun actionPerformed(e: AnActionEvent) = addModuleVariables()
                },
            ).createPanel()

    var variables: List<TerragruntVariable>
        get() {
            table.stopEditing()
            return model.items.map { it.toVariable() }.filter { it.name.isNotEmpty() }
        }
        set(value) {
            model.items = value.map(VariableRow::of)
        }

    private fun addModuleVariables() {
        val known = model.items.map { it.name }.toSet()
        ModuleVariables.forPath(project, workingDirectory()).filter { it.name !in known }.forEach { model.addRow(VariableRow.of(it)) }
    }

    private object EnabledColumn : ColumnInfo<VariableRow, Boolean>("On") {
        override fun valueOf(item: VariableRow): Boolean = item.enabled

        override fun isCellEditable(item: VariableRow): Boolean = true

        override fun setValue(
            item: VariableRow,
            value: Boolean,
        ) {
            item.enabled = value
        }

        override fun getColumnClass(): Class<*> = Boolean::class.javaObjectType

        override fun getWidth(table: JTable): Int = 40
    }

    private object NameColumn : ColumnInfo<VariableRow, String>("Name") {
        override fun valueOf(item: VariableRow): String = item.name

        override fun isCellEditable(item: VariableRow): Boolean = true

        override fun setValue(
            item: VariableRow,
            value: String,
        ) {
            item.name = value
        }
    }

    private object ValueColumn : ColumnInfo<VariableRow, String>("Value") {
        override fun valueOf(item: VariableRow): String = item.value

        override fun isCellEditable(item: VariableRow): Boolean = true

        override fun setValue(
            item: VariableRow,
            value: String,
        ) {
            item.value = value
        }
    }
}

/** Список var-файлов (*.tfvars) с выбором через диалог. */
private class VarFilesPanel(
    private val project: Project,
) {
    private val model = CollectionListModel<String>()
    private val list = JBList(model)

    val component: JComponent =
        ToolbarDecorator
            .createDecorator(list)
            .setAddAction {
                FileChooser.chooseFiles(FileChooserDescriptorFactory.multiFiles().withTitle("Var Files"), project, null) { files ->
                    files.forEach { model.add(it.path) }
                }
            }.setRemoveAction { ListUtil.removeSelectedItems(list) }
            .setVisibleRowCount(3)
            .createPanel()

    var files: List<String>
        get() = model.items.toList()
        set(value) {
            model.replaceAll(value)
        }
}
