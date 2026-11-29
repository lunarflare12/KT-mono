package dev.dd.taskssidebar.ui

import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JTextArea
import javax.swing.TransferHandler

/**
 * Канбан: колонки из реальных статусов списка. Карточки перетаскиваются по id задачи.
 */
class KanbanPanel(
    private val onSelect: (Task) -> Unit,
    private val onAdd: (Status, String) -> Unit,
    private val onMove: (String, BoardColumn) -> Unit = { _, _ -> },
) : JPanel(GridLayout(1, 1, 8, 0)) {
    private var columns: List<BoardColumn> = emptyList()
    private val columnPanels = LinkedHashMap<String, KanbanColumn>()

    init {
        isOpaque = true
        background = TasksSidebarColors.panel
        border = JBUI.Borders.empty(0, 8, 8, 8)
    }

    fun render(
        tasks: List<Task>,
        currentUser: User,
        selectedId: String?,
        available: List<BoardColumn> = defaultColumns(),
    ) {
        val next = available.ifEmpty { defaultColumns() }
        if (next.map { it.key } != columns.map { it.key }) {
            rebuild(next)
        }
        columns.forEach { column ->
            columnPanels[columnKey(column)]?.render(tasks.filter { belongs(it, column) }, currentUser, selectedId)
        }
    }

    private fun rebuild(next: List<BoardColumn>) {
        removeAll()
        columnPanels.clear()
        columns = next
        layout = GridLayout(1, next.size.coerceAtLeast(1), 8, 0)
        next.forEach { column ->
            val panel = KanbanColumn(column)
            columnPanels[columnKey(column)] = panel
            add(panel)
        }
        revalidate()
        repaint()
    }

    private inner class KanbanColumn(
        private val column: BoardColumn,
    ) : JPanel(BorderLayout()) {
        private val countLabel = JBLabel("0")
        private val cards = JPanel()

        init {
            isOpaque = true
            background = TasksSidebarColors.sidebar
            border = JBUI.Borders.empty(8)
            transferHandler = dropHandler()
            val header = JPanel(BorderLayout())
            header.isOpaque = false
            val title = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
            title.isOpaque = false
            val color = TasksSidebarColors.columnDot[column.mapped] ?: TasksSidebarColors.muted
            title.add(JBLabel(DotIcon(color)))
            val name = JBLabel(column.label)
            applyFont(name, Font.BOLD, 0)
            name.foreground = TasksSidebarColors.text
            title.add(name)
            countLabel.foreground = TasksSidebarColors.muted
            title.add(countLabel)
            header.add(title, BorderLayout.WEST)
            val menu =
                GlyphButton("⋯", "Column menu") {
                    val popup = JPopupMenu()
                    popup.add(
                        JMenuItem("Add task").also { item ->
                            item.addActionListener { promptAdd() }
                        },
                    )
                    popup.show(this, width - 24, 24)
                }
            header.add(menu, BorderLayout.EAST)

            cards.layout = BoxLayout(cards, BoxLayout.Y_AXIS)
            cards.isOpaque = false
            cards.transferHandler = dropHandler()
            val scroll = JBScrollPane(cards)
            scroll.border = JBUI.Borders.empty()
            scroll.isOpaque = false
            scroll.viewport.isOpaque = false
            scroll.transferHandler = dropHandler()

            val addLink = AccentLink("+ Add task") { promptAdd() }
            addLink.border = JBUI.Borders.empty(8, 0, 0, 0)

            add(header, BorderLayout.NORTH)
            add(scroll, BorderLayout.CENTER)
            add(addLink, BorderLayout.SOUTH)
        }

        fun render(
            tasks: List<Task>,
            currentUser: User,
            selectedId: String?,
        ) {
            countLabel.text = tasks.size.toString()
            cards.removeAll()
            tasks.forEach { task ->
                cards.add(card(task, currentUser, task.id == selectedId))
                cards.add(vgap(8))
            }
            cards.add(Box.createVerticalGlue())
            cards.revalidate()
            cards.repaint()
        }

        private fun card(
            task: Task,
            currentUser: User,
            selected: Boolean,
        ): JPanel {
            val panel = JPanel(BorderLayout())
            panel.alignmentX = LEFT_ALIGNMENT
            panel.isOpaque = true
            panel.background = if (selected) TasksSidebarColors.selectedRow else TasksSidebarColors.raised
            panel.border =
                JBUI.Borders.compound(
                    JBUI.Borders.customLine(
                        if (selected) TasksSidebarColors.accent else TasksSidebarColors.border,
                        1,
                    ),
                    JBUI.Borders.empty(8),
                )
            panel.maximumSize = Dimension(Integer.MAX_VALUE, JBUI.scale(140))
            panel.preferredSize = Dimension(JBUI.scale(180), JBUI.scale(128))
            val top = JPanel(BorderLayout())
            top.isOpaque = false
            val key = JBLabel(task.id)
            key.foreground = TasksSidebarColors.muted
            top.add(key, BorderLayout.WEST)
            top.add(PriorityBadge(task.priority, showLabel = true), BorderLayout.EAST)
            val title = JTextArea(task.title)
            title.isEditable = false
            title.isOpaque = false
            title.lineWrap = true
            title.wrapStyleWord = true
            title.rows = 2
            title.foreground = TasksSidebarColors.text
            title.border = JBUI.Borders.empty(6, 0, 6, 0)
            title.font = key.font
            val bottom = JPanel(BorderLayout())
            bottom.isOpaque = false
            val tags = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
            tags.isOpaque = false
            task.tags.take(3).forEachIndexed { index, tag -> tags.add(TagChip(tag, index)) }
            bottom.add(tags, BorderLayout.CENTER)
            if (task.assignee != null) {
                bottom.add(AvatarLabel(task.assignee, currentUser), BorderLayout.EAST)
            }
            panel.add(top, BorderLayout.NORTH)
            panel.add(title, BorderLayout.CENTER)
            panel.add(bottom, BorderLayout.SOUTH)
            panel.putClientProperty(TaskTransfer.TASK_ID_KEY, task.id)
            panel.transferHandler = TaskTransfer.exportHandler()
            val drag =
                object : MouseAdapter() {
                    override fun mouseClicked(event: MouseEvent) {
                        onSelect(task)
                    }

                    override fun mouseDragged(event: MouseEvent) {
                        val source = event.component as? JComponent ?: return
                        source.transferHandler.exportAsDrag(source, event, TransferHandler.MOVE)
                    }
                }
            panel.addMouseListener(drag)
            panel.addMouseMotionListener(drag)
            title.addMouseListener(drag)
            title.addMouseMotionListener(drag)
            title.putClientProperty(TaskTransfer.TASK_ID_KEY, task.id)
            title.transferHandler = TaskTransfer.exportHandler()
            return panel
        }

        private fun promptAdd() {
            val title = Messages.showInputDialog(this, "Task title", "Add task", null)?.trim()
            if (!title.isNullOrEmpty()) {
                onAdd(column.mapped, title)
            }
        }

        private fun dropHandler(): TransferHandler =
            object : TransferHandler() {
                override fun canImport(support: TransferSupport): Boolean = TaskTransfer.taskId(support) != null

                override fun importData(support: TransferSupport): Boolean {
                    val id = TaskTransfer.taskId(support) ?: return false
                    onMove(id, column)
                    return true
                }
            }
    }

    companion object {
        fun defaultColumns(): List<BoardColumn> =
            Status.entries.map { status ->
                BoardColumn(key = status.name, label = status.columnLabel(), mapped = status)
            }

        fun belongs(
            task: Task,
            column: BoardColumn,
        ): Boolean {
            val name = task.statusName.trim()
            if (name.isNotEmpty()) {
                return name.equals(column.key, ignoreCase = true)
            }
            return task.status == column.mapped
        }

        private fun columnKey(column: BoardColumn): String = column.key.lowercase()
    }
}
