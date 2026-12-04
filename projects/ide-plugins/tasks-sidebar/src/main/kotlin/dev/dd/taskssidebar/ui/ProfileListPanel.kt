package dev.dd.taskssidebar.ui

import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.model.TaskList
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.BoxLayout
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.TransferHandler

/**
 * Левая колонка макета: Tasks, Profiles, список профилей, Manage profiles…,
 * папки и Settings внизу. Всё выровнено по верху, без вертикальных дыр.
 */
class ProfileListPanel(
  private val onSelectProfile: (String) -> Unit,
  private val onSelectList: (String?) -> Unit,
  private val onAddProfile: () -> Unit,
  private val onManageProfiles: () -> Unit,
  private val onSettings: () -> Unit,
  private val onDropTask: (String, String) -> Unit = { _, _ -> },
) : JPanel(BorderLayout()) {
  private val profileBox = JPanel()
  private val listBox = JPanel()

  init {
    background = TasksSidebarColors.sidebar
    isOpaque = true
    preferredSize = Dimension(JBUI.scale(180), JBUI.scale(600))
    minimumSize = Dimension(JBUI.scale(120), 0)

    profileBox.layout = BoxLayout(profileBox, BoxLayout.Y_AXIS)
    profileBox.isOpaque = false
    listBox.layout = BoxLayout(listBox, BoxLayout.Y_AXIS)
    listBox.isOpaque = false
    stretch(profileBox)
    stretch(listBox)

    val title = JBLabel("Tasks")
    applyFont(title, Font.BOLD, 2)
    title.foreground = TasksSidebarColors.text
    val titleRow = padded(title, 12, 12, 8, 12)

    val profilesLabel = JBLabel("Profiles")
    profilesLabel.foreground = TasksSidebarColors.muted
    applyFont(profilesLabel, Font.PLAIN, -1)
    val add = GlyphButton("+", "Add profile") { onAddProfile() }
    add.foreground = TasksSidebarColors.text
    val profilesHeader = JPanel(BorderLayout())
    profilesHeader.isOpaque = false
    profilesHeader.border = JBUI.Borders.empty(0, 8, 4, 4)
    profilesHeader.add(profilesLabel, BorderLayout.WEST)
    profilesHeader.add(add, BorderLayout.EAST)
    stretch(profilesHeader, JBUI.scale(28))

    val manage = AccentLink("Manage profiles…") { onManageProfiles() }
    manage.horizontalAlignment = javax.swing.SwingConstants.LEFT
    manage.border = JBUI.Borders.empty(4, 12, 12, 8)
    stretch(manage, JBUI.scale(28))

    val top = JPanel()
    top.layout = BoxLayout(top, BoxLayout.Y_AXIS)
    top.isOpaque = false
    listOf(titleRow, profilesHeader, profileBox, manage, listBox).forEach { child ->
      stretch(child)
      top.add(child)
    }

    val settings = AccentLink("Settings") { onSettings() }
    settings.horizontalAlignment = javax.swing.SwingConstants.LEFT
    settings.foreground = TasksSidebarColors.text
    settings.border = JBUI.Borders.empty(8, 12, 12, 8)

    val scroll = JBScrollPane(top)
    scroll.border = JBUI.Borders.empty()
    scroll.horizontalScrollBarPolicy = javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
    scroll.verticalScrollBarPolicy = javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
    scroll.isOpaque = true
    scroll.background = TasksSidebarColors.sidebar
    scroll.viewport.isOpaque = true
    scroll.viewport.background = TasksSidebarColors.sidebar
    add(scroll, BorderLayout.CENTER)
    add(settings, BorderLayout.SOUTH)
  }

  fun render(
    profiles: List<TaskProfile>,
    activeId: String?,
    selectedListId: String?,
  ) {
    profileBox.removeAll()
    profiles.forEach { profile ->
      profileBox.add(profileRow(profile, profile.id == activeId))
    }
    listBox.removeAll()
    val lists = profiles.firstOrNull { it.id == activeId }?.lists.orEmpty()
    lists.forEach { list ->
      listBox.add(listRow(list, list.id == selectedListId))
    }
    fitBox(profileBox)
    fitBox(listBox)
    profileBox.revalidate()
    listBox.revalidate()
    revalidate()
    repaint()
    val activeRow =
      profileBox.components.firstOrNull { child ->
        child is JComponent && child.background == TasksSidebarColors.accentSoft
      } as? JComponent
    activeRow?.scrollRectToVisible(activeRow.bounds)
  }

  private fun fitBox(box: JPanel) {
    val height = box.components.sumOf { it.preferredSize.height }.coerceAtLeast(0)
    box.preferredSize = Dimension(0, height)
    box.minimumSize = Dimension(0, height)
    box.maximumSize = Dimension(Integer.MAX_VALUE, height.coerceAtLeast(1))
  }

  private fun profileRow(
    profile: TaskProfile,
    selected: Boolean,
  ): JPanel {
    val row = JPanel(BorderLayout(8, 0))
    row.isOpaque = true
    row.background = if (selected) TasksSidebarColors.accentSoft else TasksSidebarColors.sidebar
    row.border = JBUI.Borders.empty(6, 10)
    stretch(row, JBUI.scale(32))
    val markWrap = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0))
    markWrap.isOpaque = false
    markWrap.add(TrackerMark(profile.tracker))
    val name = JBLabel(profile.name)
    name.foreground = if (selected) TasksSidebarColors.accentText else TasksSidebarColors.text
    if (selected) {
      applyFont(name, Font.BOLD, 0)
    }
    row.add(markWrap, BorderLayout.WEST)
    row.add(name, BorderLayout.CENTER)
    row.addMouseListener(
      object : MouseAdapter() {
        override fun mouseClicked(event: MouseEvent) {
          onSelectProfile(profile.id)
        }
      },
    )
    return row
  }

  private fun listRow(
    list: TaskList,
    selected: Boolean,
  ): JPanel {
    val row = JPanel(BorderLayout())
    row.isOpaque = true
    row.background = if (selected) TasksSidebarColors.accentSoft else TasksSidebarColors.sidebar
    row.border = JBUI.Borders.empty(6, 12)
    stretch(row, JBUI.scale(28))
    val name = JBLabel(list.name)
    name.foreground = if (selected) TasksSidebarColors.accentText else TasksSidebarColors.text
    row.add(name, BorderLayout.WEST)
    row.addMouseListener(
      object : MouseAdapter() {
        override fun mouseClicked(event: MouseEvent) {
          onSelectList(if (selected) null else list.id)
        }
      },
    )
    row.transferHandler =
      object : TransferHandler() {
        override fun canImport(support: TransferSupport): Boolean = TaskTransfer.taskId(support) != null

        override fun importData(support: TransferSupport): Boolean {
          val id = TaskTransfer.taskId(support) ?: return false
          onDropTask(id, list.id)
          return true
        }
      }
    return row
  }

  private fun padded(
    label: JBLabel,
    top: Int,
    left: Int,
    bottom: Int,
    right: Int,
  ): JPanel {
    val row = JPanel(BorderLayout())
    row.isOpaque = false
    row.border = JBUI.Borders.empty(top, left, bottom, right)
    row.add(label, BorderLayout.WEST)
    stretch(row, JBUI.scale(top + bottom + 20))
    return row
  }

  private fun stretch(
    component: JComponent,
    height: Int? = null,
  ) {
    component.alignmentX = LEFT_ALIGNMENT
    if (height == null) {
      component.minimumSize = Dimension(0, 0)
      component.maximumSize = Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE)
      return
    }
    component.preferredSize = Dimension(component.preferredSize.width.coerceAtLeast(1), height)
    component.minimumSize = Dimension(0, height)
    component.maximumSize = Dimension(Integer.MAX_VALUE, height)
  }
}
