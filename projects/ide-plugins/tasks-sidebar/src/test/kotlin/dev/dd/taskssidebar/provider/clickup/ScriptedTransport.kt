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
    val page = query["page"]
    val keyed = if (page != null) "$method $path?page=$page" else "$method $path"
    paths += keyed
    if (body != null) {
      bodies += "$method $path $body"
    }
    return responses[keyed] ?: responses["$method $path"] ?: error("unexpected $keyed")
  }
}
