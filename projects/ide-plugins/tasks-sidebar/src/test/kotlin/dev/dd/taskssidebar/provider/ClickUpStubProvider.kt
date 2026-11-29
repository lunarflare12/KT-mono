package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.User
import java.time.Clock
import java.time.ZoneId

/**
 * Заглушка ClickUp: вымышленные задачи, без сети и без реального API.
 */
class ClickUpStubProvider(
    clock: Clock = Clock.systemDefaultZone(),
    zone: ZoneId = ZoneId.of("Europe/Minsk"),
) : TaskProvider {
    private val store =
        InMemoryTaskStore(
            currentUser = StubCatalog.clickUpMe,
            seed = StubCatalog.clickUpTasks(zone),
            clock = clock,
            zone = zone,
            idPrefix = "CU",
        )

    override val connected: Boolean = true

    override val kind: TrackerKind = TrackerKind.CLICKUP

    override fun currentUser(): User = store.currentUser()

    override fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task> = store.listTasks(profileId, filter)

    override fun availableTags(profileId: String): List<String> = store.availableTags(profileId)

    override fun searchAssignees(query: String): List<User> = store.searchAssignees(query)

    override fun close(
        profileId: String,
        taskId: String,
    ): Task = store.close(profileId, taskId)

    override fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment = store.addComment(profileId, taskId, body)

    override fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task = store.moveStatus(profileId, taskId, status)

    override fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task = store.addTask(profileId, listId, status, title)
}
