package dev.dd.taskssidebar.provider.clickup

/**
 * Разбор паузы при HTTP 429. Учитываются [X-RateLimit-Reset] и [Retry-After].
 */
object ClickUpRateLimits {
    const val MAX_SLEEP_MS: Long = 30_000

    fun delayMs(
        status: Int,
        headers: Map<String, String>,
        nowMs: Long,
        maxSleepMs: Long = MAX_SLEEP_MS,
    ): Long? {
        if (status != 429) {
            return null
        }
        val retryAfter = header(headers, "Retry-After")
        val fromRetry = retryAfter?.let { parseRetryAfter(it) }
        val reset = header(headers, "X-RateLimit-Reset")
        val fromReset = reset?.let { parseReset(it, nowMs) }
        val delay = fromRetry ?: fromReset ?: 1_000L
        return delay.coerceIn(0L, maxSleepMs)
    }

    fun executeWithRetry(
        attempt: () -> ClickUpRawResponse,
        sleeper: (Long) -> Unit = { millis -> Thread.sleep(millis) },
        nowMs: () -> Long = { System.currentTimeMillis() },
        maxRetries: Int = 3,
        maxSleepMs: Long = MAX_SLEEP_MS,
    ): String {
        var last: ClickUpRawResponse? = null
        repeat(maxRetries + 1) { index ->
            val response = attempt()
            last = response
            if (response.status in 200..299) {
                return response.body
            }
            val delay = delayMs(response.status, response.headers, nowMs(), maxSleepMs)
            if (delay != null && index < maxRetries) {
                sleeper(delay)
            } else {
                throw ClickUpApiException(response.status)
            }
        }
        throw ClickUpApiException(last?.status ?: 429)
    }

    private fun header(
        headers: Map<String, String>,
        name: String,
    ): String? =
        headers.entries
            .firstOrNull { it.key.equals(name, ignoreCase = true) }
            ?.value
            ?.trim()
            ?.ifEmpty { null }

    private fun parseRetryAfter(value: String): Long? {
        value.toLongOrNull()?.let { seconds ->
            return (seconds * 1000L).coerceAtLeast(0L)
        }
        return null
    }

    private fun parseReset(
        value: String,
        nowMs: Long,
    ): Long? {
        val raw = value.toLongOrNull() ?: return null
        val resetMs =
            when {
                raw < 1_000_000_000_000L -> raw * 1000L
                else -> raw
            }
        return (resetMs - nowMs).coerceAtLeast(0L)
    }
}

data class ClickUpRawResponse(
    val status: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
)
