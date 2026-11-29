package dev.dd.taskssidebar.provider.clickup

import dev.dd.taskssidebar.config.PasswordSafeSecretStore
import dev.dd.taskssidebar.config.ProfileTokens
import dev.dd.taskssidebar.config.SecretStore
import dev.dd.taskssidebar.config.SettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.BoardColumn
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskFilters
import dev.dd.taskssidebar.model.TaskList
import dev.dd.taskssidebar.model.TaskPage
import dev.dd.taskssidebar.model.User
import dev.dd.taskssidebar.provider.TaskProvider
import dev.dd.taskssidebar.provider.TrackerException
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import java.time.Clock
import java.time.ZoneId

/**
 * Боевой провайдер ClickUp. Токен берётся из PasswordSafe, при его отсутствии —
 * из файла этого профиля. Значение токена в настройки и логи не попадает.
 */
class ClickUpTaskProvider(
    private val settings: SettingsHolder,
    private val clock: Clock,
    private val zone: ZoneId,
    secrets: SecretStore = PasswordSafeSecretStore(),
    private val tokenReader: (TaskProfile?) -> String? = { profile ->
        val clickUpCount = settings.settings().profiles.count { it.tracker == TrackerKind.CLICKUP }
        ProfileTokens(secrets).clickUpToken(profile, allowSharedFallback = clickUpCount <= 1)
    },
    private val clientFactory: (String) -> ClickUpClient = { token -> ClickUpClient(ClickUpHttpTransport(token)) },
) : TaskProvider {
    override val kind: TrackerKind = TrackerKind.CLICKUP

    override val connected: Boolean
        get() = tokenReader(settings.settings().activeProfile()) != null

    @Volatile
    private var lastTags: List<String> = emptyList()

    @Volatile
    private var discovery: Discovery? = null

    @Volatile
    private var cachedUser: User? = null

    @Volatile
    private var cacheKey: String? = null

    private val statusCache = LinkedHashMap<String, List<ClickUpListStatus>>()
    private val tasksByList = LinkedHashMap<String, ListCache>()
    private val cacheLock = Any()

    override fun currentUser(): User {
        refreshCacheKey()
        val client = clientOrNull() ?: return cachedUser ?: UnconnectedTaskProvider.UNAVAILABLE_USER
        return runCatching { ClickUpMapping.user(client.getUser()) }
            .onSuccess { user -> cachedUser = user }
            .getOrElse { cachedUser ?: UnconnectedTaskProvider.UNAVAILABLE_USER }
    }

    override fun cachedUser(): User? = cachedUser

    override fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task> {
        val client = clientOrNull() ?: return emptyList()
        val snapshot = discover(client)
        val lists =
            snapshot.lists.filter { list ->
                filter.listId.isNullOrBlank() || list.list.id == filter.listId
            }
        val current = currentUser()
        val tasks =
            lists.flatMap { list ->
                val raw = client.listTasks(list.list.id)
                val mapped =
                    raw.map { item ->
                        ClickUpMapping.task(
                            item.copy(listId = item.listId.ifEmpty { list.list.id }),
                            profileId,
                            emptyList(),
                            zone,
                            clock.instant(),
                        )
                    }
                synchronized(cacheLock) {
                    tasksByList[list.list.id] =
                        ListCache(
                            tasks = mapped.toMutableList(),
                            nextPage = 0,
                            hasMore = false,
                            loaded = true,
                        )
                }
                mapped
            }
        lastTags = tasks.flatMap { it.tags }.distinct().sorted()
        return tasks.filter { TaskFilters.matches(it, filter, current, clock, zone) }
    }

    override fun listTaskPage(
        profileId: String,
        filter: TaskFilter,
        page: Int,
    ): TaskPage {
        val client = clientOrNull() ?: return TaskPage(emptyList(), page, false)
        val listId = filter.listId?.trim()?.ifEmpty { null } ?: return TaskPage(listTasks(profileId, filter), page, false)
        if (page == 0) {
            val cached = synchronized(cacheLock) { tasksByList[listId]?.takeIf { it.loaded } }
            if (cached != null) {
                val current = cachedUser() ?: currentUser()
                val tasks = cached.tasks.filter { TaskFilters.matches(it, filter, current, clock, zone) }
                return TaskPage(tasks, 0, cached.hasMore)
            }
        }
        val result = client.listTasksPage(listId, page)
        val mapped =
            result.tasks.map { item ->
                ClickUpMapping.task(
                    item.copy(listId = item.listId.ifEmpty { listId }),
                    profileId,
                    emptyList(),
                    zone,
                    clock.instant(),
                )
            }
        val stored =
            synchronized(cacheLock) {
                val cache = tasksByList.getOrPut(listId) { ListCache() }
                if (page == 0) {
                    cache.tasks.clear()
                }
                cache.tasks.removeAll { task -> mapped.any { it.id == task.id } }
                cache.tasks += mapped
                cache.nextPage = page + 1
                cache.hasMore = !result.lastPage
                cache.loaded = true
                cache
            }
        lastTags = (lastTags + mapped.flatMap { it.tags }).distinct().sorted()
        val current = cachedUser() ?: currentUser()
        val tasks = stored.tasks.filter { TaskFilters.matches(it, filter, current, clock, zone) }
        return TaskPage(tasks, page, stored.hasMore)
    }

    override fun isListCached(
        profileId: String,
        listId: String,
    ): Boolean = synchronized(cacheLock) { tasksByList[listId]?.loaded == true }

    override fun availableTags(profileId: String): List<String> = lastTags

    override fun availableLists(profileId: String): List<TaskList> {
        val client = clientOrNull() ?: return emptyList()
        return discover(client).lists.map { TaskList(it.list.id, it.displayName()) }
    }

    override fun availableColumns(
        profileId: String,
        listId: String?,
    ): List<BoardColumn> {
        val client = clientOrNull() ?: return emptyList()
        val id = listId?.trim()?.ifEmpty { null } ?: return emptyList()
        val statuses = statusesForList(client, id)
        return ClickUpMapping.columns(statuses)
    }

    override fun listComments(
        profileId: String,
        taskId: String,
    ): List<Comment> {
        val client = clientOrNull() ?: return emptyList()
        val comments =
            client.listComments(taskId).map { (id, payload) ->
                ClickUpMapping.comment(id.ifEmpty { "comment" }, payload.first, payload.second)
            }
        synchronized(cacheLock) {
            tasksByList.values.forEach { cache ->
                val index = cache.tasks.indexOfFirst { it.id == taskId }
                if (index >= 0) {
                    cache.tasks[index] = cache.tasks[index].copy(comments = comments)
                }
            }
        }
        return comments
    }

    override fun searchAssignees(query: String): List<User> {
        val client = clientOrNull() ?: return emptyList()
        val needle = query.trim().lowercase()
        return discover(client)
            .teams
            .flatMap { it.members }
            .map { ClickUpMapping.user(it) }
            .distinctBy { it.id }
            .filter { needle.isEmpty() || it.displayName.lowercase().contains(needle) }
    }

    override fun close(
        profileId: String,
        taskId: String,
    ): Task = moveStatus(profileId, taskId, Status.Done)

    override fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            throw TrackerException("Comment body is blank")
        }
        val client = clientOrNull() ?: notConnected()
        val (id, payload) = client.addComment(taskId, trimmed)
        val comment = ClickUpMapping.comment(id.ifEmpty { "comment" }, payload.first, payload.second)
        synchronized(cacheLock) {
            tasksByList.values.forEach { cache ->
                val index = cache.tasks.indexOfFirst { it.id == taskId }
                if (index >= 0) {
                    val task = cache.tasks[index]
                    cache.tasks[index] = task.copy(comments = task.comments + comment)
                }
            }
        }
        return comment
    }

    override fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task {
        val client = clientOrNull() ?: notConnected()
        val current = client.getTask(taskId)
        val listId = current.listId.ifEmpty { cachedListId(taskId) } ?: missingList(taskId)
        val statuses = statusesForList(client, listId)
        val statusName =
            ClickUpMapping.listStatusName(statuses, status)
                ?: throw TrackerException("This list has no status for ${status.listLabel()}")
        return applyStatusUpdate(client, profileId, taskId, statusName, listId)
    }

    override fun moveToStatusName(
        profileId: String,
        taskId: String,
        statusName: String,
    ): Task {
        val client = clientOrNull() ?: notConnected()
        val current = client.getTask(taskId)
        val listId = current.listId.ifEmpty { cachedListId(taskId) } ?: missingList(taskId)
        val statuses = statusesForList(client, listId)
        val resolved =
            statuses.firstOrNull { it.name.equals(statusName, true) }?.name
                ?: throw TrackerException("This list has no status named $statusName")
        return applyStatusUpdate(client, profileId, taskId, resolved, listId)
    }

    override fun moveToList(
        profileId: String,
        taskId: String,
        listId: String,
    ): Task {
        val client = clientOrNull() ?: notConnected()
        val snapshot = discover(client)
        val current = client.getTask(taskId)
        val sourceListId = current.listId.ifEmpty { cachedListId(taskId) } ?: missingList(taskId)
        if (sourceListId == listId) {
            return ClickUpMapping.task(current, profileId, commentsOf(taskId), zone, clock.instant())
        }
        val sourceStatuses = statusesForList(client, sourceListId)
        val targetStatuses = statusesForList(client, listId)
        val remapped =
            ClickUpMapping.remapStatus(current.statusName, current.statusType, sourceStatuses, targetStatuses)
                ?: throw TrackerException("The target list has no matching status for ${current.statusName}")
        val mappings =
            if (remapped.sameName) {
                emptyList()
            } else {
                val sourceId = current.statusId.ifEmpty { ClickUpMapping.statusId(sourceStatuses, current.statusName) }
                val destId = remapped.status.id
                if (sourceId.isNotEmpty() && destId.isNotEmpty()) {
                    listOf(ClickUpStatusMapping(sourceId, destId))
                } else {
                    emptyList()
                }
            }
        val teamId = snapshot.teamId ?: notConnected()
        try {
            client.moveTaskHomeList(teamId, taskId, listId, mappings)
        } catch (error: ClickUpApiException) {
            throw TrackerException("Could not move the task to the other list", error)
        }
        val afterMove = client.getTask(taskId)
        val needsStatus =
            !afterMove.statusName.equals(remapped.status.name, true) && !remapped.sameName
        val updated =
            if (needsStatus) {
                client.updateTaskStatus(taskId, remapped.status.name)
            } else {
                afterMove
            }
        val mapped = ClickUpMapping.task(updated.copy(listId = updated.listId.ifEmpty { listId }), profileId, commentsOf(taskId), zone, clock.instant())
        replaceInCache(mapped, previousListId = sourceListId)
        return mapped
    }

    override fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            throw TrackerException("Task title must not be empty")
        }
        val targetList = listId?.trim()?.ifEmpty { null }
            ?: throw TrackerException("Select a list to add a task")
        val client = clientOrNull() ?: notConnected()
        val statuses = statusesForList(client, targetList)
        val statusName = ClickUpMapping.listStatusName(statuses, status)
        val created = client.createTask(targetList, trimmed, statusName)
        val mapped =
            ClickUpMapping.task(
                created.copy(listId = created.listId.ifEmpty { targetList }),
                profileId,
                emptyList(),
                zone,
                clock.instant(),
            )
        synchronized(cacheLock) {
            val cache = tasksByList.getOrPut(targetList) { ListCache() }
            cache.tasks.add(0, mapped)
            cache.loaded = true
        }
        return mapped
    }

    override fun invalidateCache() {
        synchronized(cacheLock) {
            discovery = null
            cacheKey = null
            cachedUser = null
            statusCache.clear()
            tasksByList.clear()
            lastTags = emptyList()
        }
    }

    private fun applyStatusUpdate(
        client: ClickUpClient,
        profileId: String,
        taskId: String,
        statusName: String,
        listId: String,
    ): Task {
        val updated = client.updateTaskStatus(taskId, statusName)
        val mapped =
            ClickUpMapping.task(
                updated.copy(listId = updated.listId.ifEmpty { listId }),
                profileId,
                commentsOf(taskId),
                zone,
                clock.instant(),
            )
        replaceInCache(mapped, previousListId = listId)
        return mapped
    }

    private fun replaceInCache(
        task: Task,
        previousListId: String?,
    ) {
        synchronized(cacheLock) {
            val target = task.listId
            if (previousListId != null && previousListId != target) {
                tasksByList[previousListId]?.tasks?.removeAll { it.id == task.id }
            }
            if (target != null) {
                val cache = tasksByList.getOrPut(target) { ListCache() }
                val index = cache.tasks.indexOfFirst { it.id == task.id }
                if (index >= 0) {
                    cache.tasks[index] = task
                } else {
                    cache.tasks += task
                }
            } else {
                tasksByList.values.forEach { cache ->
                    val index = cache.tasks.indexOfFirst { it.id == task.id }
                    if (index >= 0) {
                        cache.tasks[index] = task
                    }
                }
            }
        }
    }

    private fun commentsOf(taskId: String): List<Comment> =
        synchronized(cacheLock) {
            tasksByList.values.firstNotNullOfOrNull { cache ->
                cache.tasks.firstOrNull { it.id == taskId }?.comments
            } ?: emptyList()
        }

    private fun cachedListId(taskId: String): String? =
        synchronized(cacheLock) {
            tasksByList.entries.firstOrNull { (_, cache) -> cache.tasks.any { it.id == taskId } }?.key
        }

    private fun statusesForList(
        client: ClickUpClient,
        listId: String,
    ): List<ClickUpListStatus> {
        synchronized(cacheLock) {
            statusCache[listId]?.let { return it }
        }
        val discovered = discover(client).lists.firstOrNull { it.list.id == listId }
        val list = discovered?.list ?: client.getList(listId)
        if (list.statuses.isNotEmpty()) {
            return cacheStatuses(listId, list.statuses)
        }
        val fromList =
            if (discovered == null) {
                list.statuses
            } else {
                runCatching { client.getList(listId).statuses }.getOrDefault(emptyList())
            }
        if (fromList.isNotEmpty()) {
            return cacheStatuses(listId, fromList)
        }
        val spaceId = list.spaceId.ifEmpty { discovered?.space?.id.orEmpty() }
        val spaceStatuses =
            discovered?.space?.statuses?.takeIf { it.isNotEmpty() }
                ?: spaceId.takeIf { it.isNotEmpty() }?.let { id ->
                    runCatching { client.getSpace(id).statuses }.getOrDefault(emptyList())
                }.orEmpty()
        return cacheStatuses(listId, spaceStatuses)
    }

    private fun cacheStatuses(
        listId: String,
        statuses: List<ClickUpListStatus>,
    ): List<ClickUpListStatus> {
        if (statuses.isNotEmpty()) {
            synchronized(cacheLock) { statusCache[listId] = statuses }
        }
        return statuses
    }

    private fun clientOrNull(): ClickUpClient? {
        refreshCacheKey()
        val token = tokenReader(settings.settings().activeProfile()) ?: return null
        return clientFactory(token)
    }

    private fun refreshCacheKey() {
        val profile = settings.settings().activeProfile()
        val token = tokenReader(profile)
        val key = "${profile?.id.orEmpty()}:${token?.hashCode() ?: 0}"
        if (cacheKey != null && cacheKey != key) {
            synchronized(cacheLock) {
                if (cacheKey != null && cacheKey != key) {
                    discovery = null
                    statusCache.clear()
                    tasksByList.clear()
                    lastTags = emptyList()
                    cachedUser = null
                }
            }
        }
        cacheKey = key
    }

    private fun discover(client: ClickUpClient): Discovery {
        refreshCacheKey()
        discovery?.let { return it }
        val teams = client.listTeams()
        val profile = settings.settings().activeProfile()
        val selected = selectTeams(teams, profile)
        val lists = mutableListOf<DiscoveredList>()
        selected.forEach { team ->
            val spaces = client.listSpaces(team.id)
            val visible = filterSpaces(spaces, profile)
            visible.forEach { space ->
                client.listFolders(space.id).forEach { folder ->
                    client.listFolderLists(folder.id).forEach { list ->
                        lists += DiscoveredList(team, space, folder, list.copy(spaceId = list.spaceId.ifEmpty { space.id }))
                    }
                }
                client.listFolderlessLists(space.id).forEach { list ->
                    lists += DiscoveredList(team, space, folder = null, list = list.copy(spaceId = list.spaceId.ifEmpty { space.id }))
                }
            }
        }
        val result =
            Discovery(
                teams = selected,
                lists = lists,
                teamId = selected.firstOrNull()?.id,
            )
        discovery = result
        return result
    }

    private fun selectTeams(
        teams: List<ClickUpTeam>,
        profile: TaskProfile?,
    ): List<ClickUpTeam> {
        val workspace = profile?.workspace?.trim().orEmpty()
        if (workspace.isEmpty()) {
            return teams.take(1)
        }
        val byTeam =
            teams.filter { team ->
                team.id == workspace || team.name.equals(workspace, ignoreCase = true)
            }
        if (byTeam.isNotEmpty()) {
            return byTeam
        }
        return teams.take(1)
    }

    private fun filterSpaces(
        spaces: List<ClickUpSpace>,
        profile: TaskProfile?,
    ): List<ClickUpSpace> {
        val workspace = profile?.workspace?.trim().orEmpty()
        if (workspace.isEmpty()) {
            return spaces
        }
        val named = spaces.filter { space -> space.id == workspace || space.name.equals(workspace, true) }
        return named.ifEmpty { spaces }
    }

    private fun notConnected(): Nothing = throw TrackerException("Tracker ClickUp is not connected")

    private fun missingList(taskId: String): Nothing =
        throw TrackerException("ClickUp task $taskId has no list")

    private data class ListCache(
        val tasks: MutableList<Task> = mutableListOf(),
        var nextPage: Int = 0,
        var hasMore: Boolean = true,
        var loaded: Boolean = false,
    )

    private data class DiscoveredList(
        val team: ClickUpTeam,
        val space: ClickUpSpace,
        val folder: ClickUpFolder?,
        val list: ClickUpList,
    ) {
        fun displayName(): String =
            if (folder == null) {
                list.name
            } else {
                "${folder.name} / ${list.name}"
            }
    }

    private data class Discovery(
        val teams: List<ClickUpTeam>,
        val lists: List<DiscoveredList>,
        val teamId: String?,
    )
}
