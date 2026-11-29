package dev.dd.taskssidebar.provider.jira

internal class ScriptedJiraTransport(
    private val responses: Map<String, String>,
) : JiraTransport {
    val paths = mutableListOf<String>()

    override fun exchange(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): String {
        val key = "$method $path"
        paths += key
        return responses[key] ?: error("unexpected $key")
    }
}
