package dev.dd.taskssidebar.provider.clickup

internal class ScriptedTransport(
    private val responses: Map<String, String>,
) : ClickUpTransport {
    val paths = mutableListOf<String>()
    val bodies = mutableListOf<String>()

    override fun exchange(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): String {
        val key = "$method $path"
        paths += key
        if (body != null) {
            bodies += "$method $path $body"
        }
        return responses[key] ?: error("unexpected $key")
    }
}
