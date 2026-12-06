package dev.dd.taskssidebar.provider.clickup

import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Instant
import java.time.ZoneOffset

class ClickUpMappingTest :
  StringSpec({
    "maps ClickUp status types and names" {
      ClickUpMapping.status("Open", "open") shouldBe Status.ToDo
      ClickUpMapping.status("in progress", "custom") shouldBe Status.InProgress
      ClickUpMapping.status("code review", "custom") shouldBe Status.Review
      ClickUpMapping.status("complete", "closed") shouldBe Status.Done
      ClickUpMapping.status("Done", "done") shouldBe Status.Done
    }

    "maps ClickUp priority ids" {
      ClickUpMapping.priority("1") shouldBe Priority.High
      ClickUpMapping.priority("2") shouldBe Priority.High
      ClickUpMapping.priority("3") shouldBe Priority.Medium
      ClickUpMapping.priority("4") shouldBe Priority.Low
      ClickUpMapping.priority("") shouldBe Priority.Medium
    }

    "picks a list status name for a sidebar column" {
      val statuses =
        listOf(
          ClickUpListStatus("Open", "open"),
          ClickUpListStatus("In Progress", "custom"),
          ClickUpListStatus("Review", "custom"),
          ClickUpListStatus("Complete", "closed"),
        )
      ClickUpMapping.listStatusName(statuses, Status.ToDo) shouldBe "Open"
      ClickUpMapping.listStatusName(statuses, Status.InProgress) shouldBe "In Progress"
      ClickUpMapping.listStatusName(statuses, Status.Review) shouldBe "Review"
      ClickUpMapping.listStatusName(statuses, Status.Done) shouldBe "Complete"
    }

    "maps a raw task without using hardcoded workspace ids" {
      val raw =
        ClickUpRawTask(
          id = "abc",
          customId = "CAP-1",
          name = "Wire the client",
          description = "Body",
          statusName = "in progress",
          statusType = "custom",
          priorityId = "2",
          assignee = ClickUpUser("u1", "Dana"),
          tags = listOf("api"),
          dueMillis = Instant.parse("2026-11-29T12:00:00Z").toEpochMilli(),
          updatedMillis = Instant.parse("2026-11-29T11:00:00Z").toEpochMilli(),
          listId = "list-1",
          url = "https://example.test/t/abc",
        )
      val task =
        ClickUpMapping.task(
          raw,
          "profile-1",
          emptyList(),
          ZoneOffset.ofHours(3),
          Instant.parse("2026-11-29T14:00:00Z"),
        )
      task.id shouldBe "abc"
      task.title shouldBe "Wire the client"
      task.status shouldBe Status.InProgress
      task.priority shouldBe Priority.High
      task.assignee?.displayName shouldBe "Dana"
      task.listId shouldBe "list-1"
      task.profileId shouldBe "profile-1"
      task.dueDate.toString() shouldBe "2026-11-29"
    }

    "returns null for an empty status list and does not guess Review" {
      val caprix =
        listOf(
          ClickUpListStatus("to do", "open"),
          ClickUpListStatus("in progress", "custom"),
          ClickUpListStatus("complete", "closed"),
        )
      ClickUpMapping.listStatusName(emptyList(), Status.InProgress) shouldBe null
      ClickUpMapping.listStatusName(emptyList(), Status.Review) shouldBe null
      ClickUpMapping.listStatusName(caprix, Status.InProgress) shouldBe "in progress"
      ClickUpMapping.listStatusName(caprix, Status.ToDo) shouldBe "to do"
      ClickUpMapping.listStatusName(caprix, Status.Done) shouldBe "complete"
      ClickUpMapping.listStatusName(caprix, Status.Review) shouldBe null
      ClickUpMapping.columns(caprix).map { it.label } shouldBe listOf("To Do", "In Progress", "Complete")
    }

    "does not map In Progress to the first custom status" {
      val statuses =
        listOf(
          ClickUpListStatus("to do", "open"),
          ClickUpListStatus("blocked", "custom"),
          ClickUpListStatus("complete", "closed"),
        )
      ClickUpMapping.listStatusName(statuses, Status.InProgress) shouldBe null
      ClickUpMapping.columns(statuses).map { it.key } shouldBe listOf("to do", "blocked", "complete")
    }

    "remaps a status onto the target list by type, not by first custom" {
      val source = listOf(ClickUpListStatus("in progress", "custom", id = "s1"))
      val target =
        listOf(
          ClickUpListStatus("to do", "open", id = "t1"),
          ClickUpListStatus("doing", "custom", id = "t2"),
          ClickUpListStatus("complete", "closed", id = "t3"),
        )
      val remapped = ClickUpMapping.remapStatus("in progress", "custom", source, target)
      remapped?.status?.name shouldBe "doing"
      remapped?.sameName shouldBe false
    }
  })
