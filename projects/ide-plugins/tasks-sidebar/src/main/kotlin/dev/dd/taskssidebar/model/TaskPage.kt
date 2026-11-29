package dev.dd.taskssidebar.model

/**
 * Одна страница задач. [hasMore] значит, что можно подгрузить следующую.
 */
data class TaskPage(
    val tasks: List<Task>,
    val page: Int,
    val hasMore: Boolean,
)
