package dev.dd.taskssidebar.ui

import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.RelativeTime
import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import javax.swing.DefaultComboBoxModel
import javax.swing.JComboBox
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu

/**
 * Правая карточка выбранной задачи: ключ, заголовок, поля и описание.
 */
class TaskDetailPanel(
    private val onStatus: (BoardColumn) -> Unit,
    private val onComment: (String) -> Unit,
    private val onClose: () -> Unit,
) : JPanel(BorderLayout()) {
    private val keyRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
    private val keyLabel = JBLabel()
    private val titleLabel = JBLabel()
    private val status = JComboBox<String>()
    private val fields = JPanel(GridBagLayout())
    private val description = JBTextArea()
    private var updating = false
    private var task: Task? = null
    private var tracker: TrackerKind = TrackerKind.CLICKUP
    private var currentUser: User = User("?", "?")
    private var columns: List<BoardColumn> = KanbanPanel.defaultColumns()

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        preferredSize = Dimension(JBUI.scale(300), 0)
        minimumSize = Dimension(JBUI.scale(240), 0)
        border =
            JBUI.Borders.compound(
                JBUI.Borders.customLine(TasksSidebarColors.border, 0, 1, 0, 0),
                JBUI.Borders.empty(12),
            )

        val header = JPanel(BorderLayout())
        header.isOpaque = false
        keyRow.isOpaque = false
        header.add(keyRow, BorderLayout.WEST)
        val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0))
        actions.isOpaque = false
        actions.add(GlyphButton("↗", "Open") { /* stub: no remote URL */ })
        actions.add(GlyphButton("⧉", "Copy key") { copyKey() })
        actions.add(GlyphButton("⋯", "More") { showMore(actions) })
        header.add(actions, BorderLayout.EAST)

        titleLabel.foreground = TasksSidebarColors.text
        applyFont(titleLabel, Font.BOLD, 3)
        titleLabel.border = JBUI.Borders.empty(8, 0, 12, 0)

        status.model = DefaultComboBoxModel(columns.map { it.label }.toTypedArray())
        status.addActionListener {
            if (!updating) {
                val selected = columns.firstOrNull { it.label == status.selectedItem }
                if (selected != null) {
                    onStatus(selected)
                }
            }
        }

        description.isEditable = false
        description.lineWrap = true
        description.wrapStyleWord = true
        description.background = TasksSidebarColors.panel
        description.foreground = TasksSidebarColors.text
        description.border = JBUI.Borders.empty()

        val body = JPanel(BorderLayout())
        body.isOpaque = false
        body.add(titleLabel, BorderLayout.NORTH)
        val mid = JPanel(BorderLayout())
        mid.isOpaque = false
        mid.add(fields, BorderLayout.NORTH)
        val descHeader = JBLabel("Description")
        descHeader.foreground = TasksSidebarColors.muted
        descHeader.border = JBUI.Borders.empty(12, 0, 4, 0)
        val descWrap = JPanel(BorderLayout())
        descWrap.isOpaque = false
        descWrap.add(descHeader, BorderLayout.NORTH)
        descWrap.add(JBScrollPane(description).also { it.border = JBUI.Borders.empty() }, BorderLayout.CENTER)
        mid.add(descWrap, BorderLayout.CENTER)
        body.add(mid, BorderLayout.CENTER)

        add(header, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        showEmpty()
    }

    fun render(
        task: Task?,
        tracker: TrackerKind,
        currentUser: User,
        columns: List<BoardColumn> = KanbanPanel.defaultColumns(),
    ) {
        this.task = task
        this.tracker = tracker
        this.currentUser = currentUser
        this.columns = columns.ifEmpty { KanbanPanel.defaultColumns() }
        updating = true
        status.model = DefaultComboBoxModel(this.columns.map { it.label }.toTypedArray())
        updating = false
        if (task == null) {
            showEmpty()
            return
        }
        updating = true
        keyRow.removeAll()
        keyRow.add(TrackerMark(tracker))
        keyLabel.text = task.id
        keyLabel.foreground = TasksSidebarColors.muted
        keyRow.add(keyLabel)
        titleLabel.text = "<html>${task.title}</html>"
        val selectedColumn =
            this.columns.firstOrNull { column ->
                task.statusName.isNotBlank() && column.key.equals(task.statusName, true)
            } ?: this.columns.firstOrNull { it.mapped == task.status }
        status.selectedItem = selectedColumn?.label
        rebuildFields(task)
        description.text = task.description
        updating = false
        isVisible = true
        revalidate()
        repaint()
    }

    private fun rebuildFields(task: Task) {
        fields.removeAll()
        var row = 0
        row = addField(row, "Status", status)
        val assignee = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
        assignee.isOpaque = false
        if (task.assignee != null) {
            assignee.add(AvatarLabel(task.assignee, currentUser))
        } else {
            assignee.add(JBLabel("Unassigned").also { it.foreground = TasksSidebarColors.muted })
        }
        row = addField(row, "Assignee", assignee)
        row = addField(row, "Priority", PriorityBadge(task.priority))
        val due = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        due.isOpaque = false
        due.add(CalendarMark())
        due.add(JBLabel(RelativeTime.formatDue(task.dueDate)).also { it.foreground = TasksSidebarColors.text })
        row = addField(row, "Due date", due)
        val tags = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
        tags.isOpaque = false
        if (task.tags.isEmpty()) {
            tags.add(JBLabel("None").also { it.foreground = TasksSidebarColors.muted })
        } else {
            task.tags.forEachIndexed { index, tag -> tags.add(TagChip(tag, index)) }
        }
        addField(row, "Tags", tags)
        fields.revalidate()
    }

    private fun addField(
        row: Int,
        label: String,
        component: java.awt.Component,
    ): Int {
        val constraints = GridBagConstraints()
        constraints.gridx = 0
        constraints.gridy = row
        constraints.anchor = GridBagConstraints.WEST
        constraints.insets = JBUI.insets(0, 0, 8, 12)
        val caption = JBLabel(label)
        caption.foreground = TasksSidebarColors.muted
        fields.add(caption, constraints)
        constraints.gridx = 1
        constraints.weightx = 1.0
        constraints.fill = GridBagConstraints.HORIZONTAL
        constraints.insets = JBUI.insets(0, 0, 8, 0)
        fields.add(component, constraints)
        return row + 1
    }

    private fun showEmpty() {
        keyLabel.text = ""
        titleLabel.text = "Select a task"
        titleLabel.foreground = TasksSidebarColors.muted
        fields.removeAll()
        description.text = ""
        revalidate()
        repaint()
    }

    private fun copyKey() {
        val key = task?.id ?: return
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(key), null)
    }

    private fun showMore(source: java.awt.Component) {
        val menu = JPopupMenu()
        val comment = JMenuItem("Add comment")
        comment.addActionListener {
            val body = Messages.showInputDialog(this, "Comment", "Add comment", null)?.trim()
            if (!body.isNullOrEmpty()) {
                onComment(body)
            }
        }
        val close = JMenuItem("Close task")
        close.addActionListener { onClose() }
        menu.add(comment)
        menu.add(close)
        menu.show(source, 0, source.height)
    }
}
