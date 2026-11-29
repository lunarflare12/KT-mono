package dev.dd.taskssidebar.provider.jira

data class JiraUser(
    val id: String,
    val displayName: String,
)

data class JiraRawIssue(
    val id: String,
    val key: String,
    val summary: String,
    val description: String,
    val statusName: String,
    val statusCategory: String,
    val priorityName: String,
    val assignee: JiraUser?,
    val labels: List<String>,
    val due: String,
    val updated: String,
)
