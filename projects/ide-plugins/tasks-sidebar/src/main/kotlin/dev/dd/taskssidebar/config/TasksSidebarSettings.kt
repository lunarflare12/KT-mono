package dev.dd.taskssidebar.config

/**
 * Настройки плагина: список профилей и какой из них активен.
 * Токены сюда не входят: их планируется хранить в PasswordSafe.
 */
data class TasksSidebarSettings(
    val profiles: List<TaskProfile> = emptyList(),
    val activeProfileId: String? = null,
) {
    fun activeProfile(): TaskProfile? {
        if (profiles.isEmpty()) {
            return null
        }
        return profiles.firstOrNull { it.id == activeProfileId } ?: profiles.first()
    }

    fun withActive(profileId: String): TasksSidebarSettings = copy(activeProfileId = profileId)
}
