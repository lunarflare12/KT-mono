package dev.dd.taskssidebar.model

/**
 * Единый статус задачи для обеих систем и колонок канбана.
 * Подписи колонок задаются здесь, а не в UI.
 */
enum class Status {
    ToDo,
    InProgress,
    Review,
    Done,
    ;

    fun listLabel(): String =
        when (this) {
            ToDo -> "To Do"
            InProgress -> "In Progress"
            Review -> "Review"
            Done -> "Done"
        }

    fun columnLabel(): String =
        when (this) {
            ToDo -> "To Do"
            InProgress -> "In Progress"
            Review -> "In Review"
            Done -> "Done"
        }
}
