package dev.dd.taskssidebar.provider.clickup

import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * Клиент ClickUp API v2 и точечно v3 (перенос home list).
 * Идентификаторы рабочих пространств из ответов API, в код они не зашиваются.
 */
class ClickUpClient(
    private val transport: ClickUpTransport,
) {
    fun getUser(): ClickUpUser {
        val root = parseJson(transport.exchange("GET", "/user")).asObj()
        return readUser(root.obj("user") ?: root)
    }

    fun listTeams(): List<ClickUpTeam> =
        parseJson(transport.exchange("GET", "/team"))
            .asObj()
            .arr("teams")
            .map { team ->
                val obj = team.asObj()
                ClickUpTeam(
                    id = obj.str("id"),
                    name = obj.str("name"),
                    members =
                        obj.arr("members").mapNotNull { member ->
                            val user = member.asObj().obj("user") ?: return@mapNotNull null
                            readUser(user)
                        },
                )
            }

    fun listSpaces(teamId: String): List<ClickUpSpace> =
        parseJson(transport.exchange("GET", "/team/$teamId/space"))
            .asObj()
            .arr("spaces")
            .map { space -> readSpace(space.asObj(), teamId) }

    fun getSpace(spaceId: String): ClickUpSpace {
        val obj = parseJson(transport.exchange("GET", "/space/$spaceId")).asObj()
        val teamId = obj.obj("team")?.str("id").orEmpty().ifEmpty { obj.str("team_id") }
        return readSpace(obj, teamId)
    }

    fun listFolders(spaceId: String): List<ClickUpFolder> =
        parseJson(transport.exchange("GET", "/space/$spaceId/folder"))
            .asObj()
            .arr("folders")
            .map { folder ->
                val obj = folder.asObj()
                ClickUpFolder(id = obj.str("id"), name = obj.str("name"))
            }

    fun listFolderlessLists(spaceId: String): List<ClickUpList> =
        readLists(parseJson(transport.exchange("GET", "/space/$spaceId/list")).asObj(), spaceId)

    fun listFolderLists(folderId: String): List<ClickUpList> =
        readLists(parseJson(transport.exchange("GET", "/folder/$folderId/list")).asObj())

    fun getList(listId: String): ClickUpList {
        val obj = parseJson(transport.exchange("GET", "/list/$listId")).asObj()
        return readList(obj, spaceId = obj.obj("space")?.str("id").orEmpty().ifEmpty { obj.str("space_id") })
    }

    fun listTasks(
        listId: String,
        includeClosed: Boolean = true,
        includeSubtasks: Boolean = true,
    ): List<ClickUpRawTask> {
        val tasks = mutableListOf<ClickUpRawTask>()
        var page = 0
        while (true) {
            val result = listTasksPage(listId, page, includeClosed, includeSubtasks)
            tasks += result.tasks
            if (result.lastPage || result.tasks.isEmpty()) {
                break
            }
            page += 1
        }
        return tasks
    }

    fun listTasksPage(
        listId: String,
        page: Int,
        includeClosed: Boolean = true,
        includeSubtasks: Boolean = true,
    ): ClickUpTaskPage {
        val query =
            mapOf(
                "include_closed" to includeClosed.toString(),
                "subtasks" to includeSubtasks.toString(),
                "page" to page.toString(),
            )
        val root = parseJson(transport.exchange("GET", "/list/$listId/task", query)).asObj()
        val pageTasks = root.arr("tasks").map { readTask(it.asObj()) }
        val last = root.get("last_page")?.takeUnless { it.isJsonNull }?.asBoolean ?: true
        return ClickUpTaskPage(tasks = pageTasks, page = page, lastPage = last || pageTasks.isEmpty())
    }

    fun listComments(taskId: String): List<Pair<String, Pair<ClickUpUser, String>>> =
        parseJson(transport.exchange("GET", "/task/$taskId/comment"))
            .asObj()
            .arr("comments")
            .map { comment ->
                val obj = comment.asObj()
                val user = readUser(obj.obj("user") ?: obj.obj("commented_by") ?: obj)
                obj.str("id") to (user to obj.str("comment_text"))
            }

    fun addComment(
        taskId: String,
        body: String,
    ): Pair<String, Pair<ClickUpUser, String>> {
        val root =
            parseJson(
                transport.exchange(
                    "POST",
                    "/task/$taskId/comment",
                    body = jsonObject("comment_text" to body),
                ),
            ).asObj()
        val user = readUser(root.obj("user") ?: root.obj("commented_by") ?: root)
        val id = root.str("id").ifEmpty { root.obj("comment")?.str("id").orEmpty() }
        val text = root.str("comment_text").ifEmpty { body }
        return id to (user to text)
    }

    fun updateTaskStatus(
        taskId: String,
        status: String,
    ): ClickUpRawTask {
        val root =
            parseJson(
                transport.exchange(
                    "PUT",
                    "/task/$taskId",
                    body = jsonObject("status" to status),
                ),
            ).asObj()
        return readTask(root)
    }

    fun moveTaskHomeList(
        workspaceId: String,
        taskId: String,
        listId: String,
        statusMappings: List<ClickUpStatusMapping> = emptyList(),
    ): String {
        val body = JsonObject()
        body.addProperty("move_custom_fields", false)
        if (statusMappings.isNotEmpty()) {
            val array = JsonArray()
            statusMappings.forEach { mapping ->
                val item = JsonObject()
                item.addProperty("source_status_id", mapping.sourceStatusId)
                item.addProperty("destination_status_id", mapping.destinationStatusId)
                array.add(item)
            }
            body.add("status_mappings", array)
        }
        return transport.exchange(
            "PUT",
            "/v3/workspaces/$workspaceId/tasks/$taskId/home_list/$listId",
            body = body.toString(),
        )
    }

    fun createTask(
        listId: String,
        name: String,
        status: String?,
    ): ClickUpRawTask {
        val body =
            if (status.isNullOrBlank()) {
                jsonObject("name" to name)
            } else {
                jsonObject("name" to name, "status" to status)
            }
        return readTask(parseJson(transport.exchange("POST", "/list/$listId/task", body = body)).asObj())
    }

    fun getTask(taskId: String): ClickUpRawTask = readTask(parseJson(transport.exchange("GET", "/task/$taskId")).asObj())

    private fun readLists(
        root: JsonObject,
        spaceId: String = "",
    ): List<ClickUpList> = root.arr("lists").map { readList(it.asObj(), spaceId) }

    private fun readList(
        obj: JsonObject,
        spaceId: String = "",
    ): ClickUpList {
        val resolvedSpace =
            obj.obj("space")?.str("id").orEmpty().ifEmpty { obj.str("space_id") }.ifEmpty { spaceId }
        val override =
            obj.get("override_statuses")?.takeUnless { it.isJsonNull }?.let { value ->
                runCatching { value.asBoolean }.getOrNull()
            }
        return ClickUpList(
            id = obj.str("id"),
            name = obj.str("name"),
            statuses = readStatuses(obj),
            spaceId = resolvedSpace,
            overrideStatuses = override,
        )
    }

    private fun readSpace(
        obj: JsonObject,
        teamId: String,
    ): ClickUpSpace =
        ClickUpSpace(
            id = obj.str("id"),
            name = obj.str("name"),
            teamId = teamId,
            statuses = readStatuses(obj),
        )

    private fun readStatuses(obj: JsonObject): List<ClickUpListStatus> =
        obj.arr("statuses").map { status ->
            val item = status.asObj()
            ClickUpListStatus(
                name = item.str("status").ifEmpty { item.str("name") },
                type = item.str("type"),
                id = item.str("id").ifEmpty { item.str("status_id") },
            )
        }

    private fun readTask(obj: JsonObject): ClickUpRawTask {
        val status = obj.obj("status")
        val priority = obj.get("priority")
        val priorityId =
            when {
                priority == null || priority.isJsonNull -> ""
                priority.isJsonObject -> priority.asJsonObject.str("id").ifEmpty { priority.asJsonObject.str("priority") }
                else -> priority.asString
            }
        val assignee =
            obj
                .arr("assignees")
                .firstOrNull()
                ?.asObj()
                ?.let { readUser(it) }
        val updated = obj.longOrNull("date_updated") ?: obj.longOrNull("date_created")
        return ClickUpRawTask(
            id = obj.str("id"),
            customId = obj.str("custom_id"),
            name = obj.str("name"),
            description = obj.str("text_content").ifEmpty { obj.str("description") },
            statusName = status?.str("status").orEmpty(),
            statusType = status?.str("type").orEmpty(),
            statusId = status?.str("id").orEmpty().ifEmpty { status?.str("status_id").orEmpty() },
            priorityId = priorityId,
            assignee = assignee,
            tags = obj.arr("tags").map { tag -> if (tag.isJsonObject) tag.asObj().str("name") else tag.asString },
            dueMillis = obj.longOrNull("due_date"),
            updatedMillis = updated,
            listId = obj.obj("list")?.str("id").orEmpty(),
            url = obj.str("url"),
        )
    }

    private fun readUser(obj: JsonObject): ClickUpUser {
        val name = obj.str("username").ifEmpty { obj.str("email") }.ifEmpty { obj.str("id") }
        return ClickUpUser(id = obj.str("id"), username = name)
    }
}
