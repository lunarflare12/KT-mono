package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.User

/**
 * Провайдер без подключения: не ходит в сеть и не возвращает вымышленных задач.
 * Используется для Jira и для ClickUp, пока нет токена.
 */
class UnconnectedTaskProvider(
    override val kind: TrackerKind,
) : TaskProvider {
    override val connected: Boolean = false

    override fun currentUser(): User = UNAVAILABLE_USER

    override fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task> = emptyList()

    override fun availableTags(profileId: String): List<String> = emptyList()

    override fun searchAssignees(query: String): List<User> = emptyList()

    override fun close(
        profileId: String,
        taskId: String,
    ): Task = notConnected()

    override fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment = notConnected()

    override fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task = notConnected()

    override fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task = notConnected()

    private fun notConnected(): Nothing = error("Tracker ${kind.label()} is not connected")

    companion object {
        val UNAVAILABLE_USER: User = User(id = "", displayName = "")

        fun all(): Map<TrackerKind, TaskProvider> =
            mapOf(
                TrackerKind.JIRA to UnconnectedTaskProvider(TrackerKind.JIRA),
                TrackerKind.CLICKUP to UnconnectedTaskProvider(TrackerKind.CLICKUP),
            )
    }
}
