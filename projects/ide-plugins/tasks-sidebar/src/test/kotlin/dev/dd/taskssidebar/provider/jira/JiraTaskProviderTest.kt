package dev.dd.taskssidebar.provider.jira

import dev.dd.taskssidebar.config.InMemorySecretStore
import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TasksSidebarSettings
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class JiraTaskProviderTest :
    StringSpec({
        val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))

        "is disconnected when the site, email or token is missing" {
            val settings = InMemorySettingsHolder()
            val provider = JiraTaskProvider(settings, clock, ZoneOffset.ofHours(3), InMemorySecretStore())
            provider.connected shouldBe false
            provider.listTasks("jira-1", TaskFilter()).shouldBeEmpty()
        }

        "lists assigned issues when credentials are present" {
            val secrets = InMemorySecretStore()
            secrets.setToken("jira-1", "jira-test-token")
            val settings =
                InMemorySettingsHolder(
                    TasksSidebarSettings(
                        profiles =
                            listOf(
                                TaskProfile(
                                    id = "jira-1",
                                    name = "Work Jira",
                                    tracker = TrackerKind.JIRA,
                                    workspace = "Work Jira",
                                    siteUrl = "https://example.atlassian.net",
                                    email = "dana@example.test",
                                ),
                            ),
                        activeProfileId = "jira-1",
                    ),
                )
            val transport =
                ScriptedJiraTransport(
                    mapOf(
                        "GET /myself" to """{"accountId":"acc-1","displayName":"Dana"}""",
                        "GET /search" to
                            """{"issues":[{"id":"10001","key":"CAP-7","fields":{"summary":"Assigned work","status":{"name":"To Do","statusCategory":{"key":"new"}},"assignee":{"accountId":"acc-1","displayName":"Dana"},"priority":{"name":"Low"},"updated":"2026-11-29T15:00:00.000+03:00","labels":[],"duedate":null}}]}""",
                    ),
                )
            val provider =
                JiraTaskProvider(
                    settings = settings,
                    clock = clock,
                    zone = ZoneOffset.ofHours(3),
                    secrets = secrets,
                    clientFactory = { _, _ -> JiraClient(transport) },
                )
            provider.connected shouldBe true
            provider.currentUser().displayName shouldBe "Dana"
            val tasks = provider.listTasks("jira-1", TaskFilter())
            tasks.single().id shouldBe "CAP-7"
            tasks.single().status shouldBe Status.ToDo
        }
    })
