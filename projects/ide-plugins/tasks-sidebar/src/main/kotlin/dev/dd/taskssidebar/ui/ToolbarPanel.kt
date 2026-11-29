package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import javax.swing.DefaultComboBoxModel
import javax.swing.JComboBox
import javax.swing.JPanel
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/**
 * Верхняя панель макета: workspace, переключатель List/Kanban, обновление,
 * чип исполнителя, бейдж фильтров и поиск.
 */
class ToolbarPanel(
    private val onWorkspace: (String) -> Unit,
    private val onView: (Boolean) -> Unit,
    private val onRefresh: () -> Unit,
    private val onToggleMine: () -> Unit,
    private val onSearch: (String) -> Unit,
) : JPanel(BorderLayout()) {
    private val workspace = JComboBox<String>()
    private val toggle = SegmentedToggle("List", "Kanban", true, onView)
    private val assigneeChip = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
    private val filters = FilterBadge("Filters")
    private val search = JBTextField()
    private var updatingWorkspace = false
    private var updatingSearch = false

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        border = JBUI.Borders.empty(8, 12, 4, 12)
        workspace.addActionListener {
            if (!updatingWorkspace) {
                val value = workspace.selectedItem as? String ?: return@addActionListener
                onWorkspace(value)
            }
        }
        search.emptyText.text = "Search tasks…"
        search.preferredSize = Dimension(JBUI.scale(200), JBUI.scale(28))
        search.document.addDocumentListener(
            object : DocumentListener {
                override fun insertUpdate(event: DocumentEvent) = emitSearch()

                override fun removeUpdate(event: DocumentEvent) = emitSearch()

                override fun changedUpdate(event: DocumentEvent) = emitSearch()
            },
        )

        val left = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0))
        left.isOpaque = false
        val workspaceLabel = JBLabel("Workspace:")
        workspaceLabel.foreground = TasksSidebarColors.muted
        left.add(workspaceLabel)
        left.add(workspace)
        left.add(toggle)
        left.add(GlyphButton("↻", "Refresh", onRefresh))

        assigneeChip.isOpaque = true
        assigneeChip.background = TasksSidebarColors.raised
        assigneeChip.border =
            JBUI.Borders.compound(JBUI.Borders.customLine(TasksSidebarColors.border, 1), JBUI.Borders.empty(2, 8))
        assigneeChip.addMouseListener(
            object : java.awt.event.MouseAdapter() {
                override fun mouseClicked(event: java.awt.event.MouseEvent) {
                    onToggleMine()
                }
            },
        )

        val right = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0))
        right.isOpaque = false
        right.add(assigneeChip)
        right.add(filters)
        right.add(search)

        add(left, BorderLayout.WEST)
        add(right, BorderLayout.EAST)
    }

    fun render(
        profiles: List<TaskProfile>,
        active: TaskProfile?,
        onlyMine: Boolean,
        currentUser: User,
        filterCount: Int,
        listView: Boolean,
        query: String,
    ) {
        updatingWorkspace = true
        val workspaces = profiles.map { it.workspace }.distinct()
        workspace.model = DefaultComboBoxModel(workspaces.toTypedArray())
        workspace.selectedItem = active?.workspace
        updatingWorkspace = false
        toggle.setListSelected(listView)
        assigneeChip.removeAll()
        val prefix = JBLabel("Assignee:")
        prefix.foreground = TasksSidebarColors.muted
        assigneeChip.add(prefix)
        val shownUser = if (onlyMine) currentUser else currentUser
        assigneeChip.add(AvatarLabel(shownUser, currentUser, showName = true))
        assigneeChip.background = if (onlyMine) TasksSidebarColors.accentSoft else TasksSidebarColors.raised
        filters.setCount(filterCount)
        updatingSearch = true
        if (search.text != query) {
            search.text = query
        }
        updatingSearch = false
        revalidate()
        repaint()
    }

    private fun emitSearch() {
        if (!updatingSearch) {
            onSearch(search.text)
        }
    }
}
