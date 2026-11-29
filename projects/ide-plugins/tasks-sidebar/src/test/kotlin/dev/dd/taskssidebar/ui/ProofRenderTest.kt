package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.TasksSidebarSession
import io.kotest.core.spec.style.StringSpec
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

        "empty session shows the empty-state card, not the workspace table" {
            val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))
            lateinit var empty: EmptyStatePanel
            SwingUtilities.invokeAndWait {
                val panel = TasksSidebarPanel(TasksSidebarSession.empty(clock))
                panel.size = Dimension(1400, 600)
                if (!panel.isDisplayable) {
                    panel.addNotify()
                }
                panel.reload()
                panel.validate()
                panel.doLayout()
                empty = findEmpty(panel) ?: error("EmptyStatePanel missing")
            }
            empty.isVisible shouldBe true
            empty shouldNotBe null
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
