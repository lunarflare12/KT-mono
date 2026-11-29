package dev.dd.taskssidebar.config

import dev.dd.taskssidebar.model.TaskList

/**
 * Именованный профиль подключения к трекеру.
 * У одного вида трекера может быть несколько профилей.
 * [siteUrl] и [email] нужны для Jira; [tokenPath] — запасной путь к файлу
 * токена ClickUp. Сам токен в профиле и в XML не хранится: он идёт в PasswordSafe.
 */
data class TaskProfile(
    val id: String,
    val name: String,
    val tracker: TrackerKind,
    val workspace: String,
    val lists: List<TaskList> = emptyList(),
    val tokenPath: String = "",
    val siteUrl: String = "",
    val email: String = "",
)
