package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskList
import dev.dd.taskssidebar.model.TaskPage
import dev.dd.taskssidebar.model.User

/**
 * Единый контракт источника задач.
 * ClickUp подключается по токену из PasswordSafe или файла профиля; Jira — по своему клиенту.
 */
interface TaskProvider {
    val kind: TrackerKind

    val connected: Boolean

    fun currentUser(): User

    fun cachedUser(): User? = null

    fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task>

    fun listTaskPage(
        profileId: String,
        filter: TaskFilter,
        page: Int,
    ): TaskPage = TaskPage(listTasks(profileId, filter), page, false)

    fun isListCached(
        profileId: String,
        listId: String,
    ): Boolean = false

    fun availableTags(profileId: String): List<String>

    fun availableLists(profileId: String): List<TaskList> = emptyList()

    fun availableColumns(
        profileId: String,
        listId: String?,
    ): List<BoardColumn> =
        Status.entries.map { status ->
            BoardColumn(key = status.name, label = status.columnLabel(), mapped = status)
        }

    fun listComments(
        profileId: String,
        taskId: String,
    ): List<Comment> = emptyList()

    fun searchAssignees(query: String): List<User>

    fun close(
        profileId: String,
        taskId: String,
    ): Task

    fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment

    fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task

    fun moveToStatusName(
        profileId: String,
        taskId: String,
        statusName: String,
    ): Task {
        val status =
            Status.entries.firstOrNull { item ->
                item.name == statusName || item.listLabel() == statusName || item.columnLabel() == statusName
            } ?: throw TrackerException("Unknown status $statusName")
        return moveStatus(profileId, taskId, status)
    }

    fun moveToList(
        profileId: String,
        taskId: String,
        listId: String,
    ): Task = throw TrackerException("Moving a task to another list is not supported")

    fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task

    fun invalidateCache() {}
}
