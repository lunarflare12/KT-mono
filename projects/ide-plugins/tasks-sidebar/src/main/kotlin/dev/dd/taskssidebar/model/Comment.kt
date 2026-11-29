package dev.dd.taskssidebar.model

/**
 * Комментарий к задаче. Поля общие для Jira и ClickUp.
 */
data class Comment(
    val id: String,
    val author: User,
    val body: String,
)
