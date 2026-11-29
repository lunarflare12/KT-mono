package dev.dd.taskssidebar.config

import dev.dd.taskssidebar.model.TaskList

/**
 * Посев профилей для пустого хранилища. Это вымышленные профили каркаса,
 * а не данные из аккаунтов. UI читает профили только из настроек.
 */
object DefaultProfiles {
    const val WORK_CLICKUP_ID = "work-clickup"

    fun settings(): TasksSidebarSettings =
        TasksSidebarSettings(
            profiles =
                listOf(
                    profile(
                        id = WORK_CLICKUP_ID,
                        name = "Work ClickUp",
                        tracker = TrackerKind.CLICKUP,
                        workspace = "DevOps Platform",
                        lists =
                            listOf(
                                TaskList("platform", "Platform"),
                                TaskList("infrastructure", "Infrastructure"),
                                TaskList("cicd", "CI/CD"),
                                TaskList("monitoring", "Monitoring"),
                            ),
                    ),
                    profile(
                        id = "personal-clickup",
                        name = "Personal ClickUp",
                        tracker = TrackerKind.CLICKUP,
                        workspace = "Personal",
                        lists =
                            listOf(
                                TaskList("inbox", "Inbox"),
                                TaskList("learning", "Learning"),
                            ),
                    ),
                    profile(
                        id = "jira-devops",
                        name = "Jira DevOps",
                        tracker = TrackerKind.JIRA,
                        workspace = "DevOps",
                        lists =
                            listOf(
                                TaskList("delivery", "Delivery"),
                                TaskList("reliability", "Reliability"),
                            ),
                    ),
                    profile(
                        id = "jira-infra",
                        name = "Jira Infra",
                        tracker = TrackerKind.JIRA,
                        workspace = "Infrastructure",
                        lists =
                            listOf(
                                TaskList("network", "Network"),
                                TaskList("storage", "Storage"),
                            ),
                    ),
                ),
            activeProfileId = WORK_CLICKUP_ID,
        )

    fun state(): TasksSidebarSettingsStore.State = SettingsMapper.toState(settings())

    private fun profile(
        id: String,
        name: String,
        tracker: TrackerKind,
        workspace: String,
        lists: List<TaskList>,
    ): TaskProfile = TaskProfile(id, name, tracker, workspace, lists)
}
