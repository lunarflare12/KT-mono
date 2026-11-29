package dev.dd.taskssidebar.model

import java.time.Instant
import java.time.LocalDate

/**
 * Задача в общем слое. UI работает только с этой моделью,
 * не зная, от какого трекера пришли данные.
 */
data class Task(
    val id: String,
    val title: String,
    val status: Status,
    val assignee: User?,
    val priority: Priority = Priority.Medium,
    val tags: List<String> = emptyList(),
    val dueDate: LocalDate? = null,
    val description: String = "",
    val updatedAt: Instant,
    val listId: String? = null,
    val profileId: String,
    val comments: List<Comment> = emptyList(),
    val statusName: String = "",
)
