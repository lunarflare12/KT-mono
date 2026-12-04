package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.model.RelativeTime
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.time.Clock
import java.time.ZoneId
import javax.swing.JCheckBox
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants
import javax.swing.table.AbstractTableModel
import javax.swing.table.DefaultTableCellRenderer
import javax.swing.table.TableCellRenderer

/**
 * Табличный вид List: чекбокс, Key, Summary, Status, Assignee, Priority, Updated.
 */
class TaskTablePanel(
  private val clock: Clock,
  private val zone: ZoneId,
  private val onSelect: (Task?) -> Unit,
) : JPanel(BorderLayout()) {
  private val model = TaskTableModel()
  private val table = JBTable(model)
  private var currentUser: User = User("?", "?")

  init {
    isOpaque = true
    background = TasksSidebarColors.panel
    border = JBUI.Borders.empty(0, 8, 8, 8)
    table.rowHeight = JBUI.scale(36)
    table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
    table.tableHeader.reorderingAllowed = false
    table.tableHeader.resizingAllowed = true
    table.tableHeader.isOpaque = true
    table.tableHeader.background = TasksSidebarColors.sidebar
    table.tableHeader.foreground = TasksSidebarColors.muted
    table.tableHeader.preferredSize = Dimension(0, JBUI.scale(28))
    table.tableHeader.defaultRenderer = HeaderRenderer()
    table.autoResizeMode = JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS
    table.fillsViewportHeight = true
    table.autoCreateColumnsFromModel = false
    table.columnModel.getColumn(0).maxWidth = JBUI.scale(28)
    table.columnModel.getColumn(0).minWidth = JBUI.scale(28)
    table.columnModel.getColumn(1).minWidth = JBUI.scale(48)
    table.columnModel.getColumn(1).preferredWidth = JBUI.scale(72)
    table.columnModel.getColumn(2).minWidth = JBUI.scale(80)
    table.columnModel.getColumn(2).preferredWidth = JBUI.scale(200)
    table.columnModel.getColumn(3).minWidth = JBUI.scale(56)
    table.columnModel.getColumn(3).preferredWidth = JBUI.scale(100)
    table.columnModel.getColumn(4).minWidth = JBUI.scale(56)
    table.columnModel.getColumn(4).preferredWidth = JBUI.scale(110)
    table.columnModel.getColumn(5).minWidth = JBUI.scale(56)
    table.columnModel.getColumn(5).preferredWidth = JBUI.scale(90)
    table.columnModel.getColumn(6).minWidth = JBUI.scale(56)
    table.columnModel.getColumn(6).preferredWidth = JBUI.scale(90)
    table.setDefaultRenderer(String::class.java, TextRenderer())
    table.columnModel.getColumn(0).cellRenderer = CheckboxRenderer()
    table.columnModel.getColumn(3).cellRenderer = StatusRenderer()
    table.columnModel.getColumn(4).cellRenderer = AssigneeRenderer()
    table.columnModel.getColumn(5).cellRenderer = PriorityRenderer()
    table.selectionModel.addListSelectionListener { event ->
      if (!event.valueIsAdjusting) {
        onSelect(model.taskAt(table.selectedRow))
      }
    }
    val scroll = JBScrollPane(table)
    scroll.border = JBUI.Borders.customLine(TasksSidebarColors.border, 1)
    scroll.background = TasksSidebarColors.panel
    scroll.viewport.background = TasksSidebarColors.panel
    scroll.setColumnHeaderView(table.tableHeader)
    val columnHeader = scroll.columnHeader
    if (columnHeader != null) {
      columnHeader.isOpaque = true
      columnHeader.background = TasksSidebarColors.sidebar
    }
    add(scroll, BorderLayout.CENTER)
  }

  fun render(
    tasks: List<Task>,
    currentUser: User,
    selectedId: String?,
  ) {
    this.currentUser = currentUser
    val previous = selectedId
    model.update(tasks)
    val index = tasks.indexOfFirst { it.id == previous }
    if (index >= 0) {
      table.setRowSelectionInterval(index, index)
    } else if (tasks.isNotEmpty()) {
      table.setRowSelectionInterval(0, 0)
    } else {
      table.clearSelection()
      onSelect(null)
    }
  }

  fun adaptToWidth(width: Int) {
    val hideSecondary = width > 0 && width < JBUI.scale(420)
    val model = table.columnModel
    // 0 checkbox, 1 key, 2 summary, 3 status, 4 assignee, 5 priority, 6 updated
    listOf(4, 5, 6).forEach { index ->
      val column = model.getColumn(index)
      val target =
        if (hideSecondary) {
          0
        } else {
          when (index) {
            4 -> JBUI.scale(110)
            5 -> JBUI.scale(90)
            else -> JBUI.scale(90)
          }
        }
      val min = if (hideSecondary) 0 else JBUI.scale(56)
      if (column.minWidth != min || column.preferredWidth != target) {
        column.minWidth = min
        column.maxWidth = if (hideSecondary) 0 else Integer.MAX_VALUE
        column.preferredWidth = target
        column.resizable = !hideSecondary
      }
    }
    table.doLayout()
  }

  private inner class TaskTableModel : AbstractTableModel() {
    private var tasks: List<Task> = emptyList()
    private val columns = arrayOf("", "Key", "Summary", "Status", "Assignee", "Priority", "Updated")

    fun update(value: List<Task>) {
      tasks = value
      fireTableDataChanged()
    }

    fun taskAt(row: Int): Task? = tasks.getOrNull(row)

    override fun getRowCount(): Int = tasks.size

    override fun getColumnCount(): Int = columns.size

    override fun getColumnName(column: Int): String = columns[column]

    override fun getColumnClass(columnIndex: Int): Class<*> = if (columnIndex == 0) Boolean::class.javaObjectType else String::class.java

    override fun getValueAt(
      rowIndex: Int,
      columnIndex: Int,
    ): Any {
      val task = tasks[rowIndex]
      return when (columnIndex) {
        0 -> false
        1 -> task.id
        2 -> task.title
        3 -> task.status.listLabel()
        4 -> task.assignee?.displayName.orEmpty()
        5 -> task.priority.name
        6 -> RelativeTime.formatUpdated(task.updatedAt, clock, zone)
        else -> ""
      }
    }
  }

  private inner class TextRenderer : DefaultTableCellRenderer() {
    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      val component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
      foreground = if (column == 1) TasksSidebarColors.muted else TasksSidebarColors.text
      background = if (isSelected) TasksSidebarColors.selectedRow else TasksSidebarColors.panel
      border = JBUI.Borders.empty(0, 8)
      return component
    }
  }

  private inner class CheckboxRenderer : TableCellRenderer {
    private val box = JCheckBox()

    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      box.isOpaque = true
      box.background = if (isSelected) TasksSidebarColors.selectedRow else TasksSidebarColors.panel
      box.isSelected = false
      box.horizontalAlignment = JCheckBox.CENTER
      return box
    }
  }

  private inner class StatusRenderer : TableCellRenderer {
    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      val task = model.taskAt(row)
      val wrap = JPanel(BorderLayout())
      wrap.border = JBUI.Borders.empty(4, 8)
      if (task != null) {
        wrap.add(statusPill(task.status), BorderLayout.WEST)
      }
      return prepared(wrap, table, column, isSelected)
    }
  }

  private inner class AssigneeRenderer : TableCellRenderer {
    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      val wrap = JPanel(BorderLayout())
      wrap.border = JBUI.Borders.empty(0, 8)
      val assignee = model.taskAt(row)?.assignee
      if (assignee != null) {
        wrap.add(AvatarLabel(assignee, currentUser), BorderLayout.WEST)
      } else {
        val empty =
          com.intellij.ui.components
            .JBLabel("Unassigned")
        empty.foreground = TasksSidebarColors.muted
        wrap.add(empty, BorderLayout.WEST)
      }
      return prepared(wrap, table, column, isSelected)
    }
  }

  private inner class PriorityRenderer : TableCellRenderer {
    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      val wrap = JPanel(BorderLayout())
      wrap.border = JBUI.Borders.empty(0, 8)
      val task = model.taskAt(row)
      if (task != null) {
        wrap.add(PriorityBadge(task.priority, showLabel = true), BorderLayout.WEST)
      }
      return prepared(wrap, table, column, isSelected)
    }
  }

  private fun prepared(
    wrap: JPanel,
    table: JTable,
    column: Int,
    isSelected: Boolean,
  ): JPanel {
    wrap.isOpaque = true
    wrap.background = if (isSelected) TasksSidebarColors.selectedRow else TasksSidebarColors.panel
    val width =
      table.columnModel
        .getColumn(column)
        .width
        .coerceAtLeast(1)
    val height = table.rowHeight.coerceAtLeast(1)
    wrap.setSize(width, height)
    wrap.preferredSize = Dimension(width, height)
    wrap.doLayout()
    wrap.validate()
    return wrap
  }

  private class HeaderRenderer : DefaultTableCellRenderer() {
    override fun getTableCellRendererComponent(
      table: JTable,
      value: Any?,
      isSelected: Boolean,
      hasFocus: Boolean,
      row: Int,
      column: Int,
    ): Component {
      val component = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
      text = value?.toString().orEmpty()
      horizontalAlignment = if (column == 0) SwingConstants.CENTER else SwingConstants.LEFT
      foreground = TasksSidebarColors.muted
      background = TasksSidebarColors.sidebar
      isOpaque = true
      border = JBUI.Borders.empty(6, 8)
      return component
    }
  }
}
