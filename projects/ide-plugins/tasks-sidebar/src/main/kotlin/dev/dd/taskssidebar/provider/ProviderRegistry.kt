package dev.dd.taskssidebar.provider

import dev.dd.taskssidebar.config.SettingsHolder
import dev.dd.taskssidebar.config.TrackerKind

/**
 * Выбирает провайдера по трекеру активного профиля.
 * В IDE для ClickUp передаётся реальный клиент, для Jira — [UnconnectedTaskProvider].
 */
class ProviderRegistry(
    private val settings: SettingsHolder,
    private val providers: Map<TrackerKind, TaskProvider>,
) {
    fun current(): TaskProvider {
        val kind = settings.settings().activeProfile()?.tracker ?: TrackerKind.CLICKUP
        return providers[kind] ?: error("No task provider registered for $kind")
    }
}
