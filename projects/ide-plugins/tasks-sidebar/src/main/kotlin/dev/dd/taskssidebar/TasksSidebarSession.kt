package dev.dd.taskssidebar

import dev.dd.taskssidebar.config.InMemorySecretStore
import dev.dd.taskssidebar.config.InMemorySettingsHolder
import dev.dd.taskssidebar.config.PasswordSafeSecretStore
import dev.dd.taskssidebar.config.SecretStore
import dev.dd.taskssidebar.config.SettingsHolder
import dev.dd.taskssidebar.config.TasksSidebarSettingsStore
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.provider.ProviderRegistry
import dev.dd.taskssidebar.provider.TaskProvider
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import dev.dd.taskssidebar.provider.clickup.ClickUpTaskProvider
import dev.dd.taskssidebar.provider.jira.JiraTaskProvider
import java.time.Clock
import java.time.ZoneId

/**
 * Связка настроек, провайдеров и часов, которую получает UI.
 * В IDE ClickUp и Jira берут токен из PasswordSafe; у ClickUp есть запасной файл.
 * Заглушки живут только в тестах.
 */
class TasksSidebarSession(
  val settings: SettingsHolder,
  val registry: ProviderRegistry,
  val clock: Clock,
  val zone: ZoneId,
  val secrets: SecretStore = InMemorySecretStore(),
  val onManageProfiles: () -> Unit = {},
) {
  fun provider(): TaskProvider = registry.current()

  companion object {
    /** Часовой пояс из tasks-sidebar/defaults.yaml. Если файла нет — системный. */
    val defaultZone: ZoneId = loadDefaultZone()

    fun empty(
      clock: Clock,
      zone: ZoneId = defaultZone,
    ): TasksSidebarSession {
      val settings = InMemorySettingsHolder()
      return TasksSidebarSession(
        settings = settings,
        registry =
        ProviderRegistry(
          settings = settings,
          providers = UnconnectedTaskProvider.all(),
        ),
        clock = clock,
        zone = zone,
      )
    }

    fun fromIde(): TasksSidebarSession {
      val settings = TasksSidebarSettingsStore.getInstance()
      val clock = Clock.system(defaultZone)
      val secrets = PasswordSafeSecretStore()
      return TasksSidebarSession(
        settings = settings,
        registry =
        ProviderRegistry(
          settings = settings,
          providers =
          mapOf(
            TrackerKind.JIRA to JiraTaskProvider(settings, clock, defaultZone, secrets),
            TrackerKind.CLICKUP to ClickUpTaskProvider(settings, clock, defaultZone, secrets),
          ),
        ),
        clock = clock,
        zone = defaultZone,
        secrets = secrets,
        onManageProfiles = {
          com.intellij.openapi.options.ShowSettingsUtil
            .getInstance()
            .showSettingsDialog(null, TasksSidebarConfigurable::class.java)
        },
      )
    }

    private fun loadDefaultZone(): ZoneId {
      val text =
        TasksSidebarSession::class.java
          .getResourceAsStream("/tasks-sidebar/defaults.yaml")
          ?.bufferedReader()
          ?.use { reader -> reader.readText() }
      val zoneId = text?.let { source -> Regex("(?m)^zone:\\s*(\\S+)").find(source)?.groupValues?.get(1) }
      return zoneId?.let { id -> runCatching { ZoneId.of(id) }.getOrNull() } ?: ZoneId.systemDefault()
    }
  }
}
