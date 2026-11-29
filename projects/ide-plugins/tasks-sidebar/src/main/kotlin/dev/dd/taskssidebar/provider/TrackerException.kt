package dev.dd.taskssidebar.provider

/**
 * Ожидаемая ошибка операции трекера. UI показывает её уведомлением, а не SEVERE.
 */
class TrackerException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
