package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskFilters
import dev.dd.taskssidebar.model.User
import java.time.Clock
import java.time.ZoneId

/**
 * Общая память заглушек. Не ходит в сеть и не содержит данных
 * из реальных аккаунтов — только вымышленные задачи для разработки UI.
 */
internal class InMemoryTaskStore(
    private val currentUser: User,
    seed: List<Task>,
    private val clock: Clock,
    private val zone: ZoneId,
    private val idPrefix: String,
) {
    private val tasks = seed.associateBy { taskKey(it.profileId, it.id) }.toMutableMap()
    private var nextComment = 1
    private var nextTask = 1

    fun currentUser(): User = currentUser

    fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task> =
        tasks.values
            .filter { task -> task.profileId == profileId }
            .filter { task -> TaskFilters.matches(task, filter, currentUser, clock, zone) }
            .sortedByDescending { it.updatedAt }

    fun availableTags(profileId: String): List<String> =
        tasks.values
            .filter { it.profileId == profileId }
            .flatMap { it.tags }
            .distinct()
            .sorted()

    fun searchAssignees(query: String): List<User> {
        val needle = query.trim()
        val users =
            (tasks.values.mapNotNull { it.assignee } + currentUser)
                .distinctBy { it.id }
                .sortedBy { it.displayName }
        if (needle.isEmpty()) {
            return users
        }
        return users.filter { user ->
            user.displayName.contains(needle, ignoreCase = true) ||
                user.id.contains(needle, ignoreCase = true)
        }
    }

    fun close(
        profileId: String,
        taskId: String,
    ): Task = moveStatus(profileId, taskId, Status.Done)

    fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment {
        val trimmed = body.trim()
        require(trimmed.isNotEmpty()) { "Comment body must not be empty" }
        val task = requireTask(profileId, taskId)
        val comment =
            Comment(
                id = "c-${nextComment++}",
                author = currentUser,
                body = trimmed,
            )
        put(task.copy(comments = task.comments + comment, updatedAt = clock.instant()))
        return comment
    }

    fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task {
        val updated = requireTask(profileId, taskId).copy(status = status, updatedAt = clock.instant())
        put(updated)
        return updated
    }

    fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Task title must not be empty" }
        val task =
            Task(
                id = "$idPrefix-${8000 + nextTask++}",
                title = trimmed,
                status = status,
                assignee = currentUser,
                updatedAt = clock.instant(),
                listId = listId,
                profileId = profileId,
            )
        put(task)
        return task
    }

    private fun put(task: Task) {
        tasks[taskKey(task.profileId, task.id)] = task
    }

    private fun requireTask(
        profileId: String,
        taskId: String,
    ): Task = tasks[taskKey(profileId, taskId)] ?: error("Unknown task: $taskId")

    private fun taskKey(
        profileId: String,
        taskId: String,
    ): String = "$profileId::$taskId"
}
