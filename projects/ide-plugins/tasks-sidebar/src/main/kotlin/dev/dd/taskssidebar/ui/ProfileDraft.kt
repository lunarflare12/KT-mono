package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TrackerKind

/**
 * Черновик профиля из формы. [token] живёт только в памяти поля пароля
 * и в XML не сериализуется.
 */
data class ProfileDraft(
    val id: String,
    val name: String,
    val tracker: TrackerKind,
    val workspace: String,
    val tokenPath: String,
    val siteUrl: String,
    val email: String,
    val token: String,
) {
    fun toProfile(lists: List<dev.dd.taskssidebar.model.TaskList> = emptyList()): TaskProfile =
        TaskProfile(
            id = id,
            name = name,
            tracker = tracker,
            workspace = workspace.ifBlank { name },
            lists = lists,
            tokenPath = tokenPath,
            siteUrl = siteUrl,
            email = email,
        )
}
