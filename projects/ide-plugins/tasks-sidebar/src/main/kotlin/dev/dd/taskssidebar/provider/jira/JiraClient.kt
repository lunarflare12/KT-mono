package dev.dd.taskssidebar.provider.jira

/**
 * Минимальный клиент Jira REST API v3: текущий пользователь и поиск назначенных задач.
 */
class JiraClient(
    private val transport: JiraTransport,
) {
    fun getMyself(): JiraUser {
        val root = parseJson(transport.exchange("GET", "/myself")).asObj()
        val id = root.str("accountId").ifEmpty { root.str("key") }.ifEmpty { root.str("name") }
        val name = root.str("displayName").ifEmpty { root.str("emailAddress") }.ifEmpty { id }
        return JiraUser(id = id, displayName = name)
    }

    fun searchAssigned(): List<JiraRawIssue> {
        val root =
            parseJson(
                transport.exchange(
                    "GET",
                    "/search",
                    mapOf(
                        "jql" to "assignee = currentUser() ORDER BY updated DESC",
                        "maxResults" to "50",
                        "fields" to "summary,status,assignee,priority,updated,description,labels,duedate",
                    ),
                ),
            ).asObj()
        return root.arr("issues").map { readIssue(it.asObj()) }
    }

    fun addComment(
        issueKey: String,
        body: String,
    ): Pair<String, String> {
        val payload = """{"body":{"type":"doc","version":1,"content":[{"type":"paragraph","content":[{"type":"text","text":${escape(
            body,
        )}}]}]}}"""
        val root = parseJson(transport.exchange("POST", "/issue/$issueKey/comment", body = payload)).asObj()
        return root.str("id") to body
    }

    private fun readIssue(obj: com.google.gson.JsonObject): JiraRawIssue {
        val fields = obj.obj("fields") ?: obj
        val status = fields.obj("status")
        val assignee = fields.obj("assignee")
        val description = fields.get("description")
        val descriptionText =
            when {
                description == null || description.isJsonNull -> ""
                description.isJsonPrimitive -> description.asString
                else -> description.toString()
            }
        return JiraRawIssue(
            id = obj.str("id"),
            key = obj.str("key"),
            summary = fields.str("summary"),
            description = descriptionText,
            statusName = status?.str("name").orEmpty(),
            statusCategory = status?.obj("statusCategory")?.str("key").orEmpty(),
            priorityName = fields.obj("priority")?.str("name").orEmpty(),
            assignee =
                assignee?.let { user ->
                    JiraUser(
                        id = user.str("accountId").ifEmpty { user.str("name") },
                        displayName = user.str("displayName"),
                    )
                },
            labels = fields.arr("labels").map { it.asString },
            due = fields.str("duedate"),
            updated = fields.str("updated"),
        )
    }

    private fun escape(text: String): String =
        com.google.gson
            .JsonPrimitive(text)
            .toString()
}
