package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.model.DueFilter
import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import java.awt.FlowLayout
import javax.swing.DefaultComboBoxModel
import javax.swing.JComboBox
import javax.swing.JPanel

/**
 * Строка фильтров макета: Status, Priority, Tags, Due date и Clear filters.
 */
class FilterRowPanel(
    private val onChange: (TaskFilter) -> Unit,
    private val onClear: () -> Unit,
) : JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)) {
    private val status = JComboBox<String>()
    private val priority = JComboBox<String>()
    private val tags = JComboBox<String>()
    private val due = JComboBox<String>()
    private var updating = false
    private var current = TaskFilter()

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        border = JBUI.Borders.empty(0, 12, 8, 12)
        add(labeled("Status:", status))
        add(labeled("Priority:", priority))
        add(labeled("Tags:", tags))
        add(labeled("Due date:", due))
        add(AccentLink("Clear filters", onClear))
        status.addActionListener { emit() }
        priority.addActionListener { emit() }
        tags.addActionListener { emit() }
        due.addActionListener { emit() }
    }

    fun render(
        filter: TaskFilter,
        availableTags: List<String>,
    ) {
        updating = true
        current = filter
        status.model = DefaultComboBoxModel((listOf("All") + Status.entries.map { it.listLabel() }).toTypedArray())
        status.selectedItem = filter.status?.listLabel() ?: "All"
        priority.model = DefaultComboBoxModel((listOf("All") + Priority.entries.map { it.name }).toTypedArray())
        priority.selectedItem = filter.priority?.name ?: "All"
        tags.model = DefaultComboBoxModel((listOf("All") + availableTags).toTypedArray())
        tags.selectedItem = filter.tag ?: "All"
        due.model = DefaultComboBoxModel(DueFilter.entries.map { it.label() }.toTypedArray())
        due.selectedItem = filter.due.label()
        updating = false
    }

    private fun labeled(
        title: String,
        field: JComboBox<String>,
    ): JPanel {
        val panel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
        panel.isOpaque = false
        val label = JBLabel(title)
        label.foreground = TasksSidebarColors.muted
        panel.add(label)
        panel.add(field)
        return panel
    }

    private fun emit() {
        if (updating) {
            return
        }
        val statusValue = Status.entries.firstOrNull { it.listLabel() == status.selectedItem }
        val priorityValue = Priority.entries.firstOrNull { it.name == priority.selectedItem }
        val tagValue = (tags.selectedItem as? String)?.takeIf { it != "All" }
        val dueValue = DueFilter.entries.firstOrNull { it.label() == due.selectedItem } ?: DueFilter.Any
        onChange(
            current.copy(
                status = statusValue,
                priority = priorityValue,
                tag = tagValue,
                due = dueValue,
            ),
        )
    }
}
