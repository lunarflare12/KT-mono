package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.TasksSidebarSession
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.awt.Container
import java.awt.Dimension
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.imageio.ImageIO
import javax.swing.JLabel
import javax.swing.JTable
import javax.swing.SwingUtilities

class ProofRenderTest :
  StringSpec({
    "renders list and kanban proof images to the requested folder" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      ProofRenderer.render(directory)
      val list = directory.resolve("kap17-list.png")
      val kanban = directory.resolve("kap17-kanban.png")
      Files.exists(list) shouldBe true
      Files.exists(kanban) shouldBe true
      Files.size(list) shouldBeGreaterThan 10_000L
      Files.size(kanban) shouldBeGreaterThan 10_000L
    }

    "renders an empty state when nothing is connected" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      ProofRenderer.renderEmpty(directory)
      val empty = directory.resolve("empty-state.png")
      Files.exists(empty) shouldBe true
      Files.size(empty) shouldBeGreaterThan 5_000L
    }

    "renders the profile dialog for ClickUp and Jira" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      ProofRenderer.renderProfileDialog(directory)
      val clickUp = directory.resolve("profile-dialog-clickup.png")
      val jira = directory.resolve("profile-dialog-jira.png")
      Files.exists(clickUp) shouldBe true
      Files.exists(jira) shouldBe true
      Files.size(clickUp) shouldBeGreaterThan 5_000L
      Files.size(jira) shouldBeGreaterThan 5_000L
    }

    "renders loading state and kanban proofs" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      ProofRenderer.renderLoading(directory)
      val loading = directory.resolve("loading-state.png")
      val kanban = directory.resolve("kanban-dnd.png")
      Files.exists(loading) shouldBe true
      Files.exists(kanban) shouldBe true
      Files.size(loading) shouldBeGreaterThan 5_000L
      Files.size(kanban) shouldBeGreaterThan 10_000L
    }

    "empty session shows the empty-state card, not the workspace table" {
      val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))
      lateinit var empty: EmptyStatePanel
      SwingUtilities.invokeAndWait {
        val panel = TasksSidebarPanel(TasksSidebarSession.empty(clock))
        panel.layoutTo(1400, 600)
        panel.reload()
        empty = findEmpty(panel) ?: error("EmptyStatePanel missing")
      }
      empty.isVisible shouldBe true
      empty shouldNotBe null
    }

    "renders adaptive list layout at 300, 500 and 900 px without overlap" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      ProofRenderer.renderWidths(directory)
      listOf(300, 500, 900).forEach { width ->
        val path = directory.resolve("layout-$width.png")
        Files.exists(path) shouldBe true
        Files.size(path) shouldBeGreaterThan 5_000L
        val image = ImageIO.read(path.toFile())
        image.width shouldBe width
        image.height shouldBe 700
      }
      val session = ProofRenderer.caprixSession()
      listOf(300, 500, 900).forEach { width ->
        lateinit var panel: TasksSidebarPanel
        SwingUtilities.invokeAndWait {
          panel = TasksSidebarPanel(session)
          panel.showListView()
          panel.reload()
          panel.layoutTo(width, 700)
          assertAdaptiveLayout(panel, width)
        }
      }
    }

    "snapshot uses the laid-out component size, not a fixed canvas" {
      val directory = Path.of(System.getProperty("user.home"), "Downloads/kapri/proof/kap17")
      Files.createDirectories(directory)
      val path = directory.resolve("snapshot-actual-size.png")
      SwingUtilities.invokeAndWait {
        val panel = TasksSidebarPanel(ProofRenderer.caprixSession())
        panel.showListView()
        panel.reload()
        panel.layoutTo(400, 640)
        TasksSidebarSnapshot.render(panel, path.toString()) shouldBe true
      }
      val image = ImageIO.read(path.toFile())
      image.width shouldBe 400
      image.height shouldBe 640
    }
  })

private fun findEmpty(root: Container): EmptyStatePanel? {
  if (root is EmptyStatePanel) {
    return root
  }
  root.components.forEach { child ->
    if (child is Container) {
      findEmpty(child)?.let { return it }
    }
  }
  return null
}

private fun assertAdaptiveLayout(
  panel: TasksSidebarPanel,
  width: Int,
) {
  panel.width shouldBe width
  val names = labels(panel).filter { it.isVisible && it.width > 0 && it.height > 0 }
  names.any { it.text.contains("Caprix ClickUp") } shouldBe true
  val tablePanel = findComponent(panel, TaskTablePanel::class.java) ?: error("TaskTablePanel missing")
  tablePanel.width shouldBeGreaterThan width / 3
  val table = findComponent(tablePanel, JTable::class.java) ?: error("JTable missing")
  table.width shouldBeGreaterThanOrEqual tablePanel.width - 32
  val toolbar = findComponent(panel, ToolbarPanel::class.java) ?: error("ToolbarPanel missing")
  assertNoOverlaps(toolbar)
  val filters = findComponent(panel, FilterRowPanel::class.java)
  if (filters != null && filters.isVisible && filters.height > 0) {
    assertNoOverlaps(filters)
  }
}

private fun assertNoOverlaps(root: Container) {
  val kids = root.components.filter { it.isVisible && it.width > 1 && it.height > 1 }
  kids.forEachIndexed { i, a ->
    kids.drop(i + 1).forEach { b ->
      val inter = a.bounds.intersection(b.bounds)
      val overlaps = inter.width > 1 && inter.height > 1
      overlaps shouldBe false
    }
  }
  kids.filterIsInstance<Container>().forEach { child -> assertNoOverlaps(child) }
}

private fun labels(root: Container): List<JLabel> {
  val result = mutableListOf<JLabel>()
  if (root is JLabel) {
    result.add(root)
  }
  root.components.forEach { child ->
    if (child is Container) {
      result.addAll(labels(child))
    }
  }
  return result
}

private fun <T : Container> findComponent(
  root: Container,
  type: Class<T>,
): T? {
  if (type.isInstance(root)) {
    return type.cast(root)
  }
  root.components.forEach { child ->
    if (child is Container) {
      findComponent(child, type)?.let { return it }
    }
  }
  return null
}
