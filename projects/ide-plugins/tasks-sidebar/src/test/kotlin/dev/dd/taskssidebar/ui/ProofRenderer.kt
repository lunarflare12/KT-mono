package dev.dd.taskssidebar.ui

import com.intellij.ui.JBColor
import dev.dd.taskssidebar.TasksSidebarSession
import dev.dd.taskssidebar.TestSessions
import dev.dd.taskssidebar.config.DefaultProfiles
import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.provider.ClickUpStubProvider
import dev.dd.taskssidebar.provider.JiraStubProvider
import dev.dd.taskssidebar.provider.ProviderRegistry
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import dev.dd.taskssidebar.provider.clickup.ClickUpTaskProvider
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.imageio.ImageIO
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSplitPane
import javax.swing.JTable
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * Рендерит List и Kanban в PNG без скриншота экрана: панель рисуется в BufferedImage.
 */
object ProofRenderer {
  private val proofClock: Clock =
    Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))

  fun render(
    directory: Path,
    width: Int = 1400,
    height: Int = 600,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val session = TestSessions.preview(proofClock)
    val panel = TasksSidebarPanel(session)
    panel.showListView()
    write(panel, directory.resolve("kap17-list.png"), width, height)
    panel.showKanbanView()
    write(panel, directory.resolve("kap17-kanban.png"), width, height)
  }

  fun renderClickUp(
    directory: Path,
    width: Int = 1400,
    height: Int = 800,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val clock = Clock.system(TasksSidebarSession.MINSK)
    val settings =
      InMemorySettingsHolder(
        TasksSidebarSettings(
          profiles =
            listOf(
              TaskProfile(
                id = "live-clickup",
                name = "Caprix ClickUp",
                tracker = TrackerKind.CLICKUP,
                workspace = "Dmitriy Dovguchev's Workspace",
              ),
            ),
          activeProfileId = "live-clickup",
        ),
      )
    val session =
      TasksSidebarSession(
        settings = settings,
        registry =
          ProviderRegistry(
            settings = settings,
            providers =
              mapOf(
                TrackerKind.JIRA to UnconnectedTaskProvider(TrackerKind.JIRA),
                TrackerKind.CLICKUP to
                  ClickUpTaskProvider(
                    settings,
                    clock,
                    TasksSidebarSession.MINSK,
                  ),
              ),
          ),
        clock = clock,
        zone = TasksSidebarSession.MINSK,
      )
    val panel = TasksSidebarPanel(session)
    panel.showListView()
    write(panel, directory.resolve("clickup-list.png"), width, height)
    panel.showKanbanView()
    write(panel, directory.resolve("clickup-kanban.png"), width, height)
  }

  fun renderEmpty(
    directory: Path,
    width: Int = 1400,
    height: Int = 600,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val session = TasksSidebarSession.empty(proofClock)
    val panel = TasksSidebarPanel(session)
    write(panel, directory.resolve("empty-state.png"), width, height)
  }

  fun renderLoading(
    directory: Path,
    width: Int = 1400,
    height: Int = 600,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val session = TestSessions.preview(proofClock)
    val panel = TasksSidebarPanel(session)
    panel.previewLoadingState()
    write(panel, directory.resolve("loading-state.png"), width, height)
    panel.showKanbanView()
    write(panel, directory.resolve("kanban-dnd.png"), width, height)
  }

  /**
   * Снимки адаптивной вёрстки на ширинах узкой, средней и широкой панели.
   * Холст совпадает с размером компонента (300, 500, 900).
   */
  fun renderWidths(
    directory: Path,
    widths: List<Int> = listOf(300, 500, 900),
    height: Int = 700,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val session = caprixSession()
    widths.forEach { width ->
      val panel = TasksSidebarPanel(session)
      panel.showListView()
      write(panel, directory.resolve("layout-$width.png"), width, height)
    }
  }

  fun caprixSession(): TasksSidebarSession {
    val base = DefaultProfiles.settings()
    val profiles =
      base.profiles.map { profile ->
        if (profile.id == DefaultProfiles.WORK_CLICKUP_ID) {
          profile.copy(
            name = "Caprix ClickUp",
            workspace = "Dmitriy Dovguchev's Workspace",
          )
        } else {
          profile
        }
      }
    val settings =
      InMemorySettingsHolder(
        base.copy(
          profiles = profiles,
          activeProfileId = DefaultProfiles.WORK_CLICKUP_ID,
        ),
      )
    return TasksSidebarSession(
      settings = settings,
      registry =
        ProviderRegistry(
          settings = settings,
          providers =
            mapOf(
              TrackerKind.JIRA to JiraStubProvider(proofClock, TasksSidebarSession.MINSK),
              TrackerKind.CLICKUP to ClickUpStubProvider(proofClock, TasksSidebarSession.MINSK),
            ),
        ),
      clock = proofClock,
      zone = TasksSidebarSession.MINSK,
    )
  }

  fun renderProfileDialog(
    directory: Path,
    width: Int = 640,
    height: Int = 460,
  ) {
    Files.createDirectories(directory)
    installDarkPreview()
    val clickUp = ProfileEditorPanel()
    clickUp.load(null, "preview-clickup")
    clickUp.showService(TrackerKind.CLICKUP)
    write(dialogChrome("Add profile", clickUp), directory.resolve("profile-dialog-clickup.png"), width, height)
    val jira = ProfileEditorPanel()
    jira.load(
      TaskProfile(
        id = "preview-jira",
        name = "Work Jira",
        tracker = TrackerKind.JIRA,
        workspace = "Work Jira",
        siteUrl = "https://example.atlassian.net",
        email = "user@example.test",
      ),
      "preview-jira",
    )
    jira.showService(TrackerKind.JIRA)
    write(dialogChrome("Edit profile", jira), directory.resolve("profile-dialog-jira.png"), width, height)
  }

  private fun dialogChrome(
    title: String,
    content: JComponent,
  ): JComponent {
    val root = JPanel(BorderLayout())
    root.isOpaque = true
    root.background = Color(0x1E1F22)
    root.border = javax.swing.border.EmptyBorder(8, 8, 8, 8)
    val header = JLabel(title)
    header.foreground = Color(0xDFE1E5)
    header.font = header.font.deriveFont(Font.BOLD, 16f)
    header.border = javax.swing.border.EmptyBorder(4, 8, 12, 8)
    val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0))
    buttons.isOpaque = false
    buttons.border = javax.swing.border.EmptyBorder(12, 0, 0, 0)
    val cancel = JButton("Cancel")
    val ok = JButton("OK")
    buttons.add(cancel)
    buttons.add(ok)
    root.add(header, BorderLayout.NORTH)
    root.add(content, BorderLayout.CENTER)
    root.add(buttons, BorderLayout.SOUTH)
    return root
  }

  private fun installDarkPreview() {
    JBColor.setDark(true)
    val bg = Color(0x1E1F22)
    val fg = Color(0xDFE1E5)
    val field = Color(0x2B2D31)
    UIManager.put("Panel.background", bg)
    UIManager.put("Label.foreground", fg)
    UIManager.put("Label.background", bg)
    UIManager.put("Button.background", field)
    UIManager.put("Button.foreground", fg)
    UIManager.put("ComboBox.background", field)
    UIManager.put("ComboBox.foreground", fg)
    UIManager.put("TextField.background", field)
    UIManager.put("TextField.foreground", fg)
    UIManager.put("Table.background", bg)
    UIManager.put("Table.foreground", fg)
    UIManager.put("Table.gridColor", Color(0x3A3C42))
    UIManager.put("TableHeader.background", Color(0x191A1D))
    UIManager.put("TableHeader.foreground", fg)
    UIManager.put("TextArea.background", bg)
    UIManager.put("TextArea.foreground", fg)
    UIManager.put("ScrollPane.background", bg)
    UIManager.put("Viewport.background", bg)
  }

  private fun write(
    panel: JComponent,
    path: Path,
    width: Int,
    height: Int,
  ) {
    val work = {
      if (panel is TasksSidebarPanel) {
        if (!panel.isDisplayable) {
          panel.addNotify()
        }
        panel.reload()
        panel.layoutTo(width, height)
      } else {
        panel.preferredSize = Dimension(width, height)
        panel.size = Dimension(width, height)
        if (!panel.isDisplayable) {
          panel.addNotify()
        }
        panel.invalidate()
        panel.validate()
        layoutProof(panel, width)
      }
      // Холст равен заданному размеру панели, без запаса.
      val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
      val graphics = image.createGraphics()
      graphics.color = Color(0x1E1F22)
      graphics.fillRect(0, 0, width, height)
      panel.paint(graphics)
      graphics.dispose()
      ImageIO.write(image, "PNG", path.toFile())
      Unit
    }
    if (SwingUtilities.isEventDispatchThread()) {
      work()
    } else {
      SwingUtilities.invokeAndWait(work)
    }
  }

  private fun layoutProof(
    component: Component,
    width: Int,
  ) {
    component.doLayout()
    if (component is JSplitPane && component.orientation == JSplitPane.HORIZONTAL_SPLIT) {
      // Делитель выставляет сама панель в layoutTo; здесь не фиксируем 220 px.
      if (component.leftComponent !is ProfileListPanel && component.dividerLocation <= 0) {
        component.dividerLocation = (width * 0.7).toInt().coerceAtLeast(1)
      }
    }
    if (component is JTable) {
      val header = component.tableHeader
      header.size = Dimension(component.width, 28)
      header.preferredSize = Dimension(component.width, 28)
      header.doLayout()
    }
    if (component is JScrollPane) {
      val header = component.columnHeader
      if (header != null) {
        header.preferredSize = Dimension(component.width, 28)
        header.size = Dimension(component.width, 28)
        header.doLayout()
      }
    }
    if (component is Container) {
      component.components.filter { it.isVisible }.forEach { child -> layoutProof(child, width) }
    }
    component.doLayout()
    // Не перетираем адаптивный делитель корневого сплита.
  }
}
