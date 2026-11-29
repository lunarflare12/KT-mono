package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.DefaultProfiles
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.TaskFilter
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class StubProvidersTest :
    StringSpec({
        val zone = ZoneOffset.ofHours(3)
        val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), zone)
        val work = DefaultProfiles.WORK_CLICKUP_ID

        "ClickUp stub lists only fictional CU tickets for the work profile" {
            val provider = ClickUpStubProvider(clock, zone)
            provider.kind shouldBe TrackerKind.CLICKUP
            val tasks = provider.listTasks(work, TaskFilter())
            tasks.all { it.id.startsWith("CU-") } shouldBe true
            tasks.all { it.profileId == work } shouldBe true
            tasks.map { it.id }.contains("CU-4721") shouldBe true
        }

        "Jira stub keeps DevOps and Infra profiles separate" {
            val provider = JiraStubProvider(clock, zone)
            provider.kind shouldBe TrackerKind.JIRA
            provider.listTasks("jira-devops", TaskFilter()).all { it.id.startsWith("JIRA-") } shouldBe true
            provider.listTasks("jira-infra", TaskFilter()).map { it.id } shouldContainExactly
                listOf("JIRA-1184", "JIRA-1170")
        }

        "only-mine filter keeps tasks assigned to the current user" {
            val provider = ClickUpStubProvider(clock, zone)
            val mine = provider.listTasks(work, TaskFilter(onlyMine = true))
            mine.all { it.assignee?.id == provider.currentUser().id } shouldBe true
            mine.map { it.id }.contains("CU-4721") shouldBe true
            mine.map { it.id }.contains("CU-4610") shouldBe false
        }

        "close moves a task to Done" {
            val provider = ClickUpStubProvider(clock, zone)
            provider.close(work, "CU-4721").status shouldBe Status.Done
            provider.listTasks(work, TaskFilter()).first { it.id == "CU-4721" }.status shouldBe Status.Done
        }

        "addComment appends a comment from the current user" {
            val provider = ClickUpStubProvider(clock, zone)
            val comment = provider.addComment(work, "CU-4721", "  looks good  ")
            comment.body shouldBe "looks good"
            comment.author shouldBe provider.currentUser()
            comment.id shouldStartWith "c-"
            provider
                .listTasks(work, TaskFilter())
                .first { it.id == "CU-4721" }
                .comments.size shouldBe 1
        }

        "addComment rejects a blank body" {
            val provider = ClickUpStubProvider(clock, zone)
            shouldThrow<IllegalArgumentException> { provider.addComment(work, "CU-4721", "   ") }
        }

        "moveStatus updates the column and unknown ids fail" {
            val provider = ClickUpStubProvider(clock, zone)
            provider.moveStatus(work, "CU-4688", Status.Review).status shouldBe Status.Review
            shouldThrow<IllegalStateException> { provider.moveStatus(work, "CU-999", Status.Done) }
        }

        "addTask creates a fictional ticket in the requested column" {
            val provider = ClickUpStubProvider(clock, zone)
            val created = provider.addTask(work, "platform", Status.ToDo, "Stub follow-up")
            created.title shouldBe "Stub follow-up"
            created.status shouldBe Status.ToDo
            created.id shouldStartWith "CU-"
            created.profileId shouldBe work
        }

        "each stub instance has its own memory" {
            val first = ClickUpStubProvider(clock, zone)
            val second = ClickUpStubProvider(clock, zone)
            first.close(work, "CU-4721")
            second.listTasks(work, TaskFilter()).first { it.id == "CU-4721" }.status shouldBe Status.ToDo
        }
    })
