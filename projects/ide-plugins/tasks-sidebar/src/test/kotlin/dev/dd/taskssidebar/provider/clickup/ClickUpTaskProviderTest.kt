package dev.dd.taskssidebar.provider.clickup

import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ClickUpTaskProviderTest :
    StringSpec({
        val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))

        "is disconnected and returns no tasks when the token file is missing" {
            val settings = InMemorySettingsHolder()
            val provider =
                ClickUpTaskProvider(
                    settings = settings,
                    clock = clock,
                    zone = ZoneOffset.ofHours(3),
                    tokenReader = { null },
                    clientFactory = { error("client must not be created") },
                )
            provider.connected shouldBe false
            provider.listTasks("p", TaskFilter()).shouldBeEmpty()
            provider.availableLists("p").shouldBeEmpty()
        }

        "lists spaces and tasks from the mocked client when a token is present" {
            val settings =
                InMemorySettingsHolder(
                    TasksSidebarSettings(
                        profiles =
                            listOf(
                                TaskProfile(
                                    id = "cu",
                                    name = "My ClickUp",
                                    tracker = TrackerKind.CLICKUP,
                                    workspace = "Dana Workspace",
                                ),
                            ),
                        activeProfileId = "cu",
                    ),
                )
            val transport =
                ScriptedTransport(
                    mapOf(
                        "GET /user" to """{"user":{"id":"1","username":"Dana"}}""",
                        "GET /team" to
                            """{"teams":[{"id":"team-1","name":"Dana Workspace","members":[{"user":{"id":"1","username":"Dana"}}]}]}""",
                        "GET /team/team-1/space" to """{"spaces":[{"id":"space-1","name":"Product"}]}""",
                        "GET /space/space-1/folder" to """{"folders":[]}""",
                        "GET /space/space-1/list" to
                            """{"lists":[{"id":"list-2","name":"Inbox","statuses":[{"status":"Open","type":"open"},{"status":"Complete","type":"closed"}]}]}""",
                        "GET /list/list-2/task" to
                            """{"last_page":true,"tasks":[{"id":"t2","name":"Open job","status":{"status":"Open","type":"open"},"assignees":[{"id":"1","username":"Dana"}],"tags":[{"name":"api"}],"list":{"id":"list-2"}}]}""",
                    ),
                )
            val provider =
                ClickUpTaskProvider(
                    settings = settings,
                    clock = clock,
                    zone = ZoneOffset.ofHours(3),
                    tokenReader = { "pk_test" },
                    clientFactory = { ClickUpClient(transport) },
                )
            provider.connected shouldBe true
            provider.currentUser().displayName shouldBe "Dana"
            val tasks = provider.listTasks("cu", TaskFilter())
            tasks shouldHaveSize 1
            tasks.single().title shouldBe "Open job"
            tasks.single().status shouldBe Status.ToDo
            provider.availableLists("cu").single().name shouldBe "Inbox"
            provider.availableTags("cu") shouldBe listOf("api")
        }
    })
