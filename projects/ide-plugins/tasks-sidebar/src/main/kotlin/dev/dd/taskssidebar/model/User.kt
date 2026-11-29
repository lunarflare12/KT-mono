package dev.dd.taskssidebar.model

/**
 * Исполнитель или автор комментария в общем слое задач.
 */
data class User(
    val id: String,
    val displayName: String,
) {
    fun initials(): String {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            return "?"
        }
        if (parts.size == 1) {
            return parts[0].take(2).uppercase()
        }
        return (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}
