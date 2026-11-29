package dev.dd.taskssidebar

import dev.dd.taskssidebar.config.DefaultProfiles
import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.provider.ClickUpStubProvider
import dev.dd.taskssidebar.provider.JiraStubProvider
import dev.dd.taskssidebar.provider.ProviderRegistry
import java.time.Clock
import java.time.ZoneId

/**
 * Сборки сессии только для тестов и снимков макета.
 * Заглушки отсюда в tool window IDE не попадают.
 */
object TestSessions {
    fun preview(
        clock: Clock,
        zone: ZoneId = TasksSidebarSession.MINSK,
    ): TasksSidebarSession {
        val settings = InMemorySettingsHolder(DefaultProfiles.settings())
        return TasksSidebarSession(
            settings = settings,
            registry =
                ProviderRegistry(
                    settings = settings,
                    providers =
                        mapOf(
                            TrackerKind.JIRA to JiraStubProvider(clock, zone),
                            TrackerKind.CLICKUP to ClickUpStubProvider(clock, zone),
                        ),
                ),
            clock = clock,
            zone = zone,
        )
    }
}
