package dev.dd.taskssidebar.provider.clickup

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

interface ClickUpTransport {
    fun exchange(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
    ): String
}

class ClickUpApiException(
    val status: Int,
) : RuntimeException("ClickUp HTTP $status")

/**
 * HTTP-транспорт ClickUp API v2 и v3.
 * Для персонального токена заголовок [Authorization] — само значение, без Bearer.
 * Токен в исключения и логи не попадает.
 * Таймауты короткие, рассчитаны на вызовы из UI (не из EDT).
 */
class ClickUpHttpTransport(
    private val token: String,
    private val baseUri: URI = URI.create("https://api.clickup.com/api/v2"),
    private val client: HttpClient =
        HttpClient
            .newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build(),
    private val requestTimeout: Duration = REQUEST_TIMEOUT,
    private val sleeper: (Long) -> Unit = { millis -> Thread.sleep(millis) },
) : ClickUpTransport {
    override fun exchange(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): String =
        ClickUpRateLimits.executeWithRetry(
            attempt = { sendOnce(method, path, query, body) },
            sleeper = sleeper,
        )

    private fun sendOnce(
        method: String,
        path: String,
        query: Map<String, String>,
        body: String?,
    ): ClickUpRawResponse {
        val request = request(method, path, query, body)
        val response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        val headers = mutableMapOf<String, String>()
        response.headers().map().forEach { (key, values) ->
            val value = values.firstOrNull()?.trim().orEmpty()
            if (value.isNotEmpty()) {
                headers[key] = value
            }
        }
        return ClickUpRawResponse(response.statusCode(), response.body(), headers)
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
                .timeout(requestTimeout)
                .header("Authorization", token)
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
        val base =
            if (suffix.startsWith("/v3/")) {
                baseUri.toString().substringBefore("/v2").trimEnd('/')
            } else {
                baseUri.toString().trimEnd('/')
            }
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

    companion object {
        val CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(15)
    }
}
