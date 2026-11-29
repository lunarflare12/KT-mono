package dev.dd.taskssidebar.config

import dev.dd.taskssidebar.model.TaskList

/**
 * Преобразование настроек в состояние PersistentStateComponent и обратно.
 * Пустое хранилище остаётся пустым. Демо-профили прежних версий отбрасываются.
 */
object SettingsMapper {
    fun toSettings(state: TasksSidebarSettingsStore.State): TasksSidebarSettings {
        val migrated = dropDemoProfiles(state)
        val profiles = migrated.profiles.map { profile -> toProfile(profile) }
        val active =
            when {
                profiles.any { it.id == migrated.activeProfileId } -> migrated.activeProfileId
                else -> profiles.firstOrNull()?.id
            }
        return TasksSidebarSettings(
            profiles = profiles,
            activeProfileId = active,
        )
    }

    fun toState(settings: TasksSidebarSettings): TasksSidebarSettingsStore.State {
        val state = TasksSidebarSettingsStore.State()
        state.activeProfileId = settings.activeProfile()?.id.orEmpty()
        state.profiles =
            settings.profiles
                .map { profile ->
                    val item = TasksSidebarSettingsStore.ProfileState()
                    item.id = profile.id
                    item.name = profile.name
                    item.tracker = profile.tracker.name
                    item.workspace = profile.workspace
                    item.tokenPath = profile.tokenPath
                    item.siteUrl = profile.siteUrl
                    item.email = profile.email
                    item.lists =
                        profile.lists
                            .map { list ->
                                val listState = TasksSidebarSettingsStore.ListState()
                                listState.id = list.id
                                listState.name = list.name
                                listState
                            }.toMutableList()
                    item
                }.toMutableList()
        return state
    }

    fun dropDemoProfiles(state: TasksSidebarSettingsStore.State): TasksSidebarSettingsStore.State {
        val kept = state.profiles.filterNot { DemoProfileIds.isDemo(it.id) }
        if (kept.size == state.profiles.size) {
            return state
        }
        val migrated = TasksSidebarSettingsStore.State()
        migrated.profiles = kept.toMutableList()
        migrated.activeProfileId =
            if (kept.any { it.id == state.activeProfileId }) {
                state.activeProfileId
            } else {
                kept.firstOrNull()?.id.orEmpty()
            }
        return migrated
    }

    private fun toProfile(state: TasksSidebarSettingsStore.ProfileState): TaskProfile =
        TaskProfile(
            id = state.id,
            name = state.name,
            tracker = TrackerKind.fromPersisted(state.tracker),
            workspace = state.workspace,
            lists = state.lists.map { TaskList(it.id, it.name) },
            tokenPath = state.tokenPath,
            siteUrl = state.siteUrl,
            email = state.email,
        )
}
