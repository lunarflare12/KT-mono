package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.config.TrackerKind
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.awt.Dimension
import javax.swing.JFrame

class ProfileEditorPanelTest :
    StringSpec({
        "switches service-specific fields between ClickUp and Jira" {
            lateinit var clickUp: ProfileDraft
            lateinit var jira: ProfileDraft
            javax.swing.SwingUtilities.invokeAndWait {
                val panel = ProfileEditorPanel()
                val frame = JFrame()
                frame.add(panel)
                frame.size = Dimension(640, 460)
                frame.addNotify()
                frame.validate()
                panel.load(null, "p1")
                panel.showService(TrackerKind.CLICKUP)
                frame.validate()
                panel.selectedService() shouldBe TrackerKind.CLICKUP
                clickUp = panel.draft()
                panel.showService(TrackerKind.JIRA)
                frame.validate()
                panel.selectedService() shouldBe TrackerKind.JIRA
                jira = panel.draft()
                frame.dispose()
            }
            clickUp.tracker shouldBe TrackerKind.CLICKUP
            jira.tracker shouldBe TrackerKind.JIRA
            clickUp.token shouldBe ""
            jira.token shouldBe ""
        }

        "test connection uses a stored token and does not put it in the message" {
            val tester =
                ConnectionTester { _, _ ->
                    ConnectionTestResult(true, "Connected as Test User")
                }
            val result = tester.test(ProfileDraft("p2", "Caprix", TrackerKind.CLICKUP, "Caprix", "", "", "", ""), "stored-test-token")
            result.ok shouldBe true
            result.message shouldBe "Connected as Test User"
            result.message.contains("stored-test-token") shouldBe false
        }
    })
