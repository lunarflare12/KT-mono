package dev.dd.taskssidebar.provider.jira

import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.time.Instant
import java.time.ZoneOffset

class JiraClientTest :
    StringSpec({
        "reads the current user and assigned issues from mocked HTTP" {
            val transport =
                ScriptedJiraTransport(
                    mapOf(
                        "GET /myself" to """{"accountId":"acc-1","displayName":"Dana","emailAddress":"dana@example.test"}""",
                        "GET /search" to
                            """{"issues":[{"id":"10001","key":"CAP-7","fields":{"summary":"Assigned work","status":{"name":"In Progress","statusCategory":{"key":"indeterminate"}},"assignee":{"accountId":"acc-1","displayName":"Dana"},"priority":{"name":"High"},"updated":"2026-11-29T15:00:00.000+03:00","labels":["api"],"duedate":null}}]}""",
                    ),
                )
            val client = JiraClient(transport)
            client.getMyself().displayName shouldBe "Dana"
            val issue = client.searchAssigned().single()
            issue.key shouldBe "CAP-7"
            JiraMapping.status(issue.statusName, issue.statusCategory) shouldBe Status.InProgress
            JiraMapping.priority(issue.priorityName) shouldBe Priority.High
            val task = JiraMapping.task(issue, "jira-1", Instant.parse("2026-11-29T14:00:00Z"), ZoneOffset.ofHours(3))
            task.id shouldBe "CAP-7"
            task.title shouldBe "Assigned work"
            task.status shouldBe Status.InProgress
            transport.paths.joinToString() shouldNotContain "jira-test-token"
        }
    })
