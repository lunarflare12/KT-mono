package dev.dd.taskssidebar.model

import dev.dd.taskssidebar.config.DefaultProfiles
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class TaskFiltersTest :
    StringSpec({
        val zone = ZoneOffset.ofHours(3)
        val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), zone)
        val today = LocalDate.of(2026, 11, 29)
        val me = User("me", "Morgan Stub")
        val other = User("other", "Jamie Stub")
        val base =
            Task(
                id = "CU-1",
                title = "Tighten CI cache keys",
                status = Status.InProgress,
                assignee = me,
                priority = Priority.High,
                tags = listOf("ci", "platform"),
                dueDate = today,
                description = "Reduce cache misses",
                updatedAt = Instant.parse("2026-11-29T12:24:00Z"),
                listId = "cicd",
                profileId = DefaultProfiles.WORK_CLICKUP_ID,
            )

        fun ok(
            task: Task = base,
            filter: TaskFilter,
        ): Boolean = TaskFilters.matches(task, filter, me, clock, zone)

        "only-mine keeps the current user and drops other assignees" {
            ok(filter = TaskFilter(onlyMine = true)) shouldBe true
            ok(base.copy(assignee = other), TaskFilter(onlyMine = true)) shouldBe false
            ok(base.copy(assignee = null), TaskFilter(onlyMine = true)) shouldBe false
        }

        "text query matches key, title or description" {
            ok(filter = TaskFilter(textQuery = "cu-1")) shouldBe true
            ok(filter = TaskFilter(textQuery = "cache")) shouldBe true
            ok(filter = TaskFilter(textQuery = "misses")) shouldBe true
            ok(filter = TaskFilter(textQuery = "network")) shouldBe false
        }

        "status, priority, tag and list filters combine" {
            ok(filter = TaskFilter(status = Status.InProgress, priority = Priority.High, tag = "CI", listId = "cicd")) shouldBe true
            ok(filter = TaskFilter(status = Status.ToDo)) shouldBe false
            ok(filter = TaskFilter(priority = Priority.Low)) shouldBe false
            ok(filter = TaskFilter(tag = "alerts")) shouldBe false
            ok(filter = TaskFilter(listId = "platform")) shouldBe false
        }

        "due date filters cover overdue, today, this week and no date" {
            TaskFilters.matchesDue(today, DueFilter.Today, today) shouldBe true
            TaskFilters.matchesDue(today.minusDays(1), DueFilter.Overdue, today) shouldBe true
            TaskFilters.matchesDue(today, DueFilter.Overdue, today) shouldBe false
            TaskFilters.matchesDue(null, DueFilter.NoDate, today) shouldBe true
            TaskFilters.matchesDue(today, DueFilter.NoDate, today) shouldBe false
            TaskFilters.matchesDue(LocalDate.of(2026, 11, 25), DueFilter.ThisWeek, today) shouldBe true
            TaskFilters.matchesDue(LocalDate.of(2026, 12, 10), DueFilter.ThisWeek, today) shouldBe false
            TaskFilters.matchesDue(null, DueFilter.Any, today) shouldBe true
        }

        "activeCount and cleared report the filter chip state" {
            val filter =
                TaskFilter(
                    onlyMine = true,
                    textQuery = "cache",
                    status = Status.ToDo,
                    due = DueFilter.Today,
                )
            filter.activeCount() shouldBe 4
            filter.cleared() shouldBe TaskFilter()
            TaskFilter().activeCount() shouldBe 0
        }
    })
