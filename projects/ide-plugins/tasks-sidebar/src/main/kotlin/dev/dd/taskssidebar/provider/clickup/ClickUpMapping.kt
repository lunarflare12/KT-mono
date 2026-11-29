package dev.dd.taskssidebar.provider.clickup

import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Priority
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.User
import java.time.Instant
import java.time.ZoneId

internal object ClickUpMapping {
    fun user(raw: ClickUpUser): User = User(id = raw.id, displayName = raw.username)

    fun status(
        name: String,
        type: String,
    ): Status {
        val statusType = type.lowercase()
        val statusName = name.lowercase()
        if (
            statusType == "closed" ||
            statusType == "done" ||
            statusName in setOf("done", "closed", "complete", "completed")
        ) {
            return Status.Done
        }
        if (statusName.contains("review")) {
            return Status.Review
        }
        if (
            statusName.contains("progress") ||
            statusName == "doing" ||
            statusName.contains("wip")
        ) {
            return Status.InProgress
        }
        return Status.ToDo
    }

    fun priority(priorityId: String): Priority =
        when (priorityId.lowercase()) {
            "1", "2", "urgent", "high" -> Priority.High
            "4", "low" -> Priority.Low
            else -> Priority.Medium
        }

    fun task(
        raw: ClickUpRawTask,
        profileId: String,
        comments: List<Comment>,
        zone: ZoneId,
        clockInstant: Instant,
    ): Task {
        val due =
            raw.dueMillis?.let { millis ->
                Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
            }
        val updated =
            raw.updatedMillis?.let { Instant.ofEpochMilli(it) } ?: clockInstant
        val key = raw.customId.ifBlank { raw.id }
        return Task(
            id = raw.id,
            title = raw.name.ifBlank { key },
            status = status(raw.statusName, raw.statusType),
            assignee = raw.assignee?.let { user(it) },
            priority = priority(raw.priorityId),
            tags = raw.tags,
            dueDate = due,
            description = raw.description,
            updatedAt = updated,
            listId = raw.listId.ifEmpty { null },
            profileId = profileId,
            comments = comments,
            statusName = raw.statusName,
        )
    }

    fun comment(
        id: String,
        author: ClickUpUser,
        body: String,
    ): Comment = Comment(id = id, author = user(author), body = body)

    fun displayStatusLabel(name: String): String =
        name
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.lowercase().replaceFirstChar { ch -> ch.titlecase() }
            }.ifEmpty { name }

    fun columns(statuses: List<ClickUpListStatus>): List<BoardColumn> =
        statuses
            .map { item ->
                BoardColumn(
                    key = item.name,
                    label = displayStatusLabel(item.name),
                    mapped = status(item.name, item.type),
                )
            }.distinctBy { it.key.lowercase() }

    fun listStatusName(
        statuses: List<ClickUpListStatus>,
        target: Status,
    ): String? {
        val named = { predicate: (ClickUpListStatus) -> Boolean ->
            statuses.firstOrNull(predicate)?.name
        }
        return when (target) {
            Status.Done -> {
                named { it.type.equals("closed", true) || it.type.equals("done", true) }
                    ?: named { status(it.name, it.type) == Status.Done }
            }

            Status.Review -> {
                named { it.name.contains("review", true) }
                    ?: named { status(it.name, it.type) == Status.Review }
            }

            Status.InProgress -> {
                named { status(it.name, it.type) == Status.InProgress }
            }

            Status.ToDo -> {
                named { it.type.equals("open", true) || it.type.equals("unstarted", true) }
                    ?: named { status(it.name, it.type) == Status.ToDo }
            }
        }
    }

    fun remapStatus(
        currentName: String,
        currentType: String,
        source: List<ClickUpListStatus>,
        target: List<ClickUpListStatus>,
    ): RemappedStatus? {
        if (target.isEmpty()) {
            return null
        }
        val exact =
            target.firstOrNull { it.name.equals(currentName, true) }
        if (exact != null) {
            return RemappedStatus(exact, sameName = true)
        }
        val mapped = status(currentName, currentType)
        val byMapped =
            target.firstOrNull { status(it.name, it.type) == mapped }
        if (byMapped != null) {
            return RemappedStatus(byMapped, sameName = false)
        }
        return null
    }

    fun statusId(
        statuses: List<ClickUpListStatus>,
        name: String,
    ): String =
        statuses
            .firstOrNull { it.name.equals(name, true) }
            ?.id
            .orEmpty()

    data class RemappedStatus(
        val status: ClickUpListStatus,
        val sameName: Boolean,
    )
}
