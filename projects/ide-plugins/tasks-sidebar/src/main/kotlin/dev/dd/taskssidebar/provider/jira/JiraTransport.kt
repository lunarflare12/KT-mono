package dev.dd.taskssidebar.provider.jira

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64

interface JiraTransport {
    fun exchange(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
    ): String
}

class JiraApiException(
    val status: Int,
) : RuntimeException("Jira HTTP $status")

/**
 * HTTP-транспорт Jira REST API v3.
 * Авторизация: Basic email:token. Ни токен, ни заголовок Authorization не логируются.
 */
class JiraHttpTransport(
    siteUrl: String,
    email: String,
    token: String,
    private val client: HttpClient =
        HttpClient
            .newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build(),
) : JiraTransport {
    private val base = siteUrl.trim().trimEnd('/') + "/rest/api/3"
    private val authorization = "Basic " + Base64.getEncoder().encodeToString("$email:$token".toByteArray(StandardCharsets.UTF_8))

    override fun exchange(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): String {
        val request = request(method, path, query, body)
        val response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        if (response.statusCode() !in 200..299) {
            throw JiraApiException(response.statusCode())
        }
        return response.body()
    }

    private fun request(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): HttpRequest {
        val builder =
            HttpRequest
                .newBuilder(uri(path, query))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", authorization)
                .header("Accept", "application/json")
        val publisher =
            if (body == null) {
                HttpRequest.BodyPublishers.noBody()
            } else {
                HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)
            }
        return when (method) {
            "GET" -> {
                builder.GET().build()
            }

            "POST" -> {
                builder
                    .header("Content-Type", "application/json")
                    .POST(publisher)
                    .build()
            }

            "PUT" -> {
                builder
                    .header("Content-Type", "application/json")
                    .PUT(publisher)
                    .build()
            }

            else -> {
                error("Unsupported HTTP method")
            }
        }
    }

    private fun uri(
        path: String,
        query: Map<String, String>,
    ): URI {
        val suffix = if (path.startsWith("/")) path else "/$path"
        if (query.isEmpty()) {
            return URI.create(base + suffix)
        }
        val encoded =
            query.entries.joinToString("&") { (key, value) ->
                "${encode(key)}=${encode(value)}"
            }
        return URI.create("$base$suffix?$encoded")
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)
}
