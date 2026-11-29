package dev.dd.taskssidebar.ui

import dev.dd.taskssidebar.config.TrackerKind
import dev.dd.taskssidebar.provider.clickup.ClickUpClient
import dev.dd.taskssidebar.provider.clickup.ClickUpHttpTransport
import dev.dd.taskssidebar.provider.jira.JiraClient
import dev.dd.taskssidebar.provider.jira.JiraHttpTransport

data class ConnectionTestResult(
    val ok: Boolean,
    val message: String,
)

fun interface ConnectionTester {
    fun test(
        draft: ProfileDraft,
        storedToken: String?,
    ): ConnectionTestResult
}

object DefaultConnectionTester : ConnectionTester {
    override fun test(
        draft: ProfileDraft,
        storedToken: String?,
    ): ConnectionTestResult {
        val token = draft.token.trim().ifEmpty { storedToken?.trim().orEmpty() }
        if (token.isEmpty()) {
            return ConnectionTestResult(false, "No API token entered or stored for this profile")
        }
        return when (draft.tracker) {
            TrackerKind.CLICKUP -> testClickUp(token)
            TrackerKind.JIRA -> testJira(draft, token)
        }
    }

    private fun testClickUp(token: String): ConnectionTestResult =
        runCatching {
            val user = ClickUpClient(ClickUpHttpTransport(token)).getUser()
            ConnectionTestResult(true, "Connected as ${user.username}")
        }.getOrElse { error ->
            ConnectionTestResult(false, safeMessage(error, "ClickUp"))
        }

    private fun testJira(
        draft: ProfileDraft,
        token: String,
    ): ConnectionTestResult {
        if (draft.siteUrl.isBlank() || draft.email.isBlank()) {
            return ConnectionTestResult(false, "Jira needs a site URL and email")
        }
        return runCatching {
            val user = JiraClient(JiraHttpTransport(draft.siteUrl, draft.email, token)).getMyself()
            ConnectionTestResult(true, "Connected as ${user.displayName}")
        }.getOrElse { error ->
            ConnectionTestResult(false, safeMessage(error, "Jira"))
        }
    }

    private fun safeMessage(
        error: Throwable,
        service: String,
    ): String {
        val text = error.message.orEmpty()
        if (text.startsWith("ClickUp HTTP") || text.startsWith("Jira HTTP")) {
            return "$service request failed: $text"
        }
        return "$service request failed"
    }
}
