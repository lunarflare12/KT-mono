package dev.dd.taskssidebar.provider.jira

import dev.dd.taskssidebar.config.PasswordSafeSecretStore
import dev.dd.taskssidebar.config.ProfileTokens
import dev.dd.taskssidebar.config.SecretStore
import dev.dd.taskssidebar.config.SettingsHolder
import dev.dd.taskssidebar.config.TaskProfile
import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.model.Comment
import dev.dd.taskssidebar.model.Status
import dev.dd.taskssidebar.model.Task
import dev.dd.taskssidebar.model.TaskFilter
import dev.dd.taskssidebar.model.TaskFilters
import dev.dd.taskssidebar.model.User
import dev.dd.taskssidebar.provider.TaskProvider
import dev.dd.taskssidebar.provider.UnconnectedTaskProvider
import java.time.Clock
import java.time.ZoneId

/**
 * Минимальный провайдер Jira. Токен только из PasswordSafe; URL и email — в профиле.
 */
class JiraTaskProvider(
    private val settings: SettingsHolder,
    private val clock: Clock,
    private val zone: ZoneId,
    secrets: SecretStore = PasswordSafeSecretStore(),
    private val tokenReader: (TaskProfile?) -> String? = { ProfileTokens(secrets).jiraToken(it) },
    private val clientFactory: (TaskProfile, String) -> JiraClient = { profile, token ->
        JiraClient(JiraHttpTransport(profile.siteUrl, profile.email, token))
    },
) : TaskProvider {
    override val kind: TrackerKind = TrackerKind.JIRA

    override val connected: Boolean
        get() = credentials() != null

    override fun currentUser(): User {
        val client = clientOrNull() ?: return UnconnectedTaskProvider.UNAVAILABLE_USER
        return runCatching { JiraMapping.user(client.getMyself()) }
            .getOrDefault(UnconnectedTaskProvider.UNAVAILABLE_USER)
    }

    override fun listTasks(
        profileId: String,
        filter: TaskFilter,
    ): List<Task> {
        val client = clientOrNull() ?: return emptyList()
        val current = currentUser()
        val tasks =
            client.searchAssigned().map { raw ->
                JiraMapping.task(raw, profileId, clock.instant(), zone)
            }
        return tasks.filter { TaskFilters.matches(it, filter, current, clock, zone) }
    }

    override fun availableTags(profileId: String): List<String> = listTasks(profileId, TaskFilter()).flatMap { it.tags }.distinct().sorted()

    override fun searchAssignees(query: String): List<User> {
        val current = currentUser()
        if (current.id.isEmpty()) {
            return emptyList()
        }
        val needle = query.trim().lowercase()
        return if (needle.isEmpty() || current.displayName.lowercase().contains(needle)) {
            listOf(current)
        } else {
            emptyList()
        }
    }

    override fun close(
        profileId: String,
        taskId: String,
    ): Task = error("Closing a Jira issue from the sidebar is not supported yet")

    override fun addComment(
        profileId: String,
        taskId: String,
        body: String,
    ): Comment {
        val trimmed = body.trim()
        require(trimmed.isNotEmpty()) { "Comment body is blank" }
        val client = clientOrNull() ?: error("Tracker Jira is not connected")
        val (id, text) = client.addComment(taskId, trimmed)
        return Comment(id = id.ifEmpty { "comment" }, author = currentUser(), body = text)
    }

    override fun moveStatus(
        profileId: String,
        taskId: String,
        status: Status,
    ): Task = error("Moving a Jira issue from the sidebar is not supported yet")

    override fun addTask(
        profileId: String,
        listId: String?,
        status: Status,
        title: String,
    ): Task = error("Creating a Jira issue from the sidebar is not supported yet")

    private fun credentials(): Pair<TaskProfile, String>? {
        val profile = settings.settings().activeProfile() ?: return null
        if (profile.tracker != TrackerKind.JIRA) {
            return null
        }
        if (profile.siteUrl.isBlank() || profile.email.isBlank()) {
            return null
        }
        val token = tokenReader(profile) ?: return null
        return profile to token
    }

    private fun clientOrNull(): JiraClient? {
        val (profile, token) = credentials() ?: return null
        return clientFactory(profile, token)
    }
}
