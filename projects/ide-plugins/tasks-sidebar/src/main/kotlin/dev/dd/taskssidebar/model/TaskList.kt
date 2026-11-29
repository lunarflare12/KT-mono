package dev.dd.taskssidebar.model

/**
 * Список или папка внутри профиля (Platform, CI/CD и т.д.).
 * Состав хранится в настройках профиля, не в коде UI.
 */
data class TaskList(
    val id: String,
    val name: String,
)
