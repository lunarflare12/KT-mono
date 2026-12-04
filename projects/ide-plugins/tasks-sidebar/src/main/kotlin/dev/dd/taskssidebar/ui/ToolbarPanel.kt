package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.model.User
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.BoxLayout
import javax.swing.DefaultComboBoxModel
import javax.swing.JComboBox
import javax.swing.JPanel
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/**
 * Верхняя панель: workspace, переключатель List/Kanban, обновление,
 * чип исполнителя, бейдж фильтров и поиск.
 * На узкой ширине строки складываются, на широкой — одна линия, без наложений.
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
  private val rows = JPanel()
  private var updatingWorkspace = false
  private var updatingSearch = false
  private var lastMode: Mode? = null

  private enum class Mode { Narrow, Medium, Wide }

  init {
    isOpaque = true
    background = TasksSidebarColors.panel
    border = JBUI.Borders.empty(8, 12, 4, 12)
    rows.isOpaque = false
    rows.layout = BoxLayout(rows, BoxLayout.Y_AXIS)
    add(rows, BorderLayout.NORTH)
    workspace.addActionListener {
      if (!updatingWorkspace) {
        val value = workspace.selectedItem as? String ?: return@addActionListener
        onWorkspace(value)
      }
    }
    search.emptyText.text = "Search tasks…"
    search.minimumSize = Dimension(JBUI.scale(80), JBUI.scale(28))
    search.document.addDocumentListener(
      object : DocumentListener {
        override fun insertUpdate(event: DocumentEvent) = emitSearch()

        override fun removeUpdate(event: DocumentEvent) = emitSearch()

        override fun changedUpdate(event: DocumentEvent) = emitSearch()
      },
    )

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
    addComponentListener(
      object : ComponentAdapter() {
        override fun componentResized(event: ComponentEvent) {
          adaptToWidth(width)
        }
      },
    )
    adaptToWidth(0)
  }

  fun adaptToWidth(width: Int) {
    val mode = modeFor(width)
    if (mode == lastMode && rows.componentCount > 0) {
      applySearchWidth(mode, width)
      return
    }
    lastMode = mode
    rows.removeAll()
    when (mode) {
      Mode.Wide -> {
        rows.add(singleRow())
      }

      Mode.Medium -> {
        rows.add(wrapRow(workspaceLabel(), workspace, toggle, GlyphButton("↻", "Refresh", onRefresh)))
        rows.add(growSearchRow())
      }

      Mode.Narrow -> {
        rows.add(fullRow(workspaceLabel(), workspace))
        rows.add(wrapRow(toggle, GlyphButton("↻", "Refresh", onRefresh), assigneeChip, filters))
        rows.add(fullRow(search))
      }
    }
    applySearchWidth(mode, width)
    revalidate()
    repaint()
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
    assigneeChip.add(AvatarLabel(currentUser, currentUser, showName = true))
    assigneeChip.background = if (onlyMine) TasksSidebarColors.accentSoft else TasksSidebarColors.raised
    filters.setCount(filterCount)
    updatingSearch = true
    if (search.text != query) {
      search.text = query
    }
    updatingSearch = false
    adaptToWidth(width)
    revalidate()
    repaint()
  }

  private fun modeFor(width: Int): Mode {
    val w = width.takeIf { it > 0 } ?: parent?.width ?: 0
    return when {
      w <= 0 -> Mode.Narrow
      w < JBUI.scale(500) -> Mode.Narrow
      w < JBUI.scale(700) -> Mode.Medium
      else -> Mode.Wide
    }
  }

  private fun applySearchWidth(
    mode: Mode,
    width: Int,
  ) {
    val wide = mode == Mode.Wide
    val target =
      if (wide) {
        JBUI.scale(200).coerceAtMost((width / 3).coerceAtLeast(JBUI.scale(120)))
      } else {
        0
      }
    if (wide) {
      search.preferredSize = Dimension(target, JBUI.scale(28))
      search.maximumSize = Dimension(target, JBUI.scale(28))
    } else {
      search.preferredSize = Dimension(Integer.MAX_VALUE / 4, JBUI.scale(28))
      search.maximumSize = Dimension(Integer.MAX_VALUE, JBUI.scale(28))
    }
  }

  private fun workspaceLabel(): JBLabel {
    val label = JBLabel("Workspace:")
    label.foreground = TasksSidebarColors.muted
    return label
  }

  private fun singleRow(): JPanel {
    val row = JPanel(BorderLayout(8, 0))
    row.isOpaque = false
    row.add(
      wrapRow(workspaceLabel(), workspace, toggle, GlyphButton("↻", "Refresh", onRefresh)),
      BorderLayout.WEST,
    )
    row.add(growSearchRow(), BorderLayout.CENTER)
    return row
  }

  private fun growSearchRow(): JPanel {
    val row = JPanel(BorderLayout(8, 0))
    row.isOpaque = false
    val left = wrapRow(assigneeChip, filters)
    row.add(left, BorderLayout.WEST)
    row.add(search, BorderLayout.CENTER)
    return row
  }

  private fun wrapRow(vararg children: java.awt.Component): JPanel {
    val row = JPanel(WrapLayout(FlowLayout.LEFT, 8, 4))
    row.isOpaque = false
    children.forEach { row.add(it) }
    row.alignmentX = LEFT_ALIGNMENT
    return row
  }

  private fun fullRow(vararg children: java.awt.Component): JPanel {
    val row = JPanel(BorderLayout(8, 0))
    row.isOpaque = false
    row.alignmentX = LEFT_ALIGNMENT
    if (children.size == 1) {
      row.add(children[0], BorderLayout.CENTER)
    } else {
      val left = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0))
      left.isOpaque = false
      children.dropLast(1).forEach { left.add(it) }
      row.add(left, BorderLayout.WEST)
      row.add(children.last(), BorderLayout.CENTER)
    }
    return row
  }

  private fun emitSearch() {
    if (!updatingSearch) {
      onSearch(search.text)
    }
  }
}
