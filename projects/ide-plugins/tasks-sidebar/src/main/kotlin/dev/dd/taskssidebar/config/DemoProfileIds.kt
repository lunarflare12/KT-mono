package dev.dd.taskssidebar.config

/**
 * Идентификаторы демо-профилей, которые раньше подставлялись в пустое хранилище.
 * При загрузке настроек такие профили один раз отбрасываются.
 */
object DemoProfileIds {
    const val WORK_CLICKUP = "work-clickup"
    const val PERSONAL_CLICKUP = "personal-clickup"
    const val JIRA_DEVOPS = "jira-devops"
    const val JIRA_INFRA = "jira-infra"

    val ALL: Set<String> =
        setOf(
            WORK_CLICKUP,
            PERSONAL_CLICKUP,
            JIRA_DEVOPS,
            JIRA_INFRA,
        )

    fun isDemo(id: String): Boolean = id in ALL
}
