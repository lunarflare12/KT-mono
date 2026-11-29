package dev.dd.taskssidebar.config

/**
 * Трекер, к которому относится профиль.
 * Выбирается в профиле, не зашит в код UI.
 */
enum class TrackerKind {
    JIRA,
    CLICKUP,
    ;

    fun label(): String =
        when (this) {
            JIRA -> "Jira"
            CLICKUP -> "ClickUp"
        }

    companion object {
        fun fromPersisted(raw: String?): TrackerKind {
            if (raw.isNullOrBlank()) {
                return CLICKUP
            }
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLICKUP
        }
    }
}
