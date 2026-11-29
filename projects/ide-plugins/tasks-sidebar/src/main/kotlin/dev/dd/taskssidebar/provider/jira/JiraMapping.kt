package dev.dd.taskssidebar.provider.jira

import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.User
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

internal object JiraMapping {
    fun user(raw: JiraUser): User = User(id = raw.id, displayName = raw.displayName)

    fun status(
        name: String,
        category: String,
    ): Status {
        val statusName = name.lowercase()
        val statusCategory = category.lowercase()
        if (statusCategory == "done" || statusName in setOf("done", "closed", "resolved", "complete", "completed")) {
            return Status.Done
        }
        if (statusName.contains("review")) {
            return Status.Review
        }
        if (
            statusCategory == "indeterminate" ||
            statusName.contains("progress") ||
            statusName == "doing"
        ) {
            return Status.InProgress
        }
        return Status.ToDo
    }

    fun priority(name: String): Priority =
        when (name.lowercase()) {
            "highest", "high", "blocker", "critical" -> Priority.High
            "low", "lowest", "minor", "trivial" -> Priority.Low
            else -> Priority.Medium
        }

    fun task(
        raw: JiraRawIssue,
        profileId: String,
        clock: Instant,
        zone: ZoneId,
    ): Task {
        val updated =
            runCatching { OffsetDateTime.parse(raw.updated).toInstant() }.getOrNull()
                ?: clock
        val due =
            raw.due
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return Task(
            id = raw.key.ifEmpty { raw.id },
            title = raw.summary.ifBlank { raw.key },
            status = status(raw.statusName, raw.statusCategory),
            assignee = raw.assignee?.let { user(it) },
            priority = priority(raw.priorityName),
            tags = raw.labels,
            dueDate = due,
            description = raw.description,
            updatedAt = updated,
            listId = null,
            profileId = profileId,
        )
    }
}
