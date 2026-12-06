package dev.dd.taskssidebar.provider.clickup

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class ClickUpRateLimitsTest :
  StringSpec({
    "uses X-RateLimit-Reset when retrying a 429" {
      val now = 1_000_000_000_000L
      val delay =
        ClickUpRateLimits.delayMs(
          status = 429,
          headers = mapOf("X-RateLimit-Reset" to "1000000005"),
          nowMs = now,
        )
      delay shouldBe 5_000L
    }

    "prefers Retry-After in seconds and caps the wait" {
      val delay =
        ClickUpRateLimits.delayMs(
          status = 429,
          headers = mapOf("Retry-After" to "120", "X-RateLimit-Reset" to "999"),
          nowMs = 0L,
          maxSleepMs = 30_000,
        )
      delay shouldBe 30_000L
    }

    "retries a 429 then returns the successful body" {
      val sleeps = mutableListOf<Long>()
      var calls = 0
      val body =
        ClickUpRateLimits.executeWithRetry(
          attempt = {
            calls += 1
            if (calls == 1) {
              ClickUpRawResponse(429, "", mapOf("Retry-After" to "2"))
            } else {
              ClickUpRawResponse(200, "{\"ok\":true}")
            }
          },
          sleeper = { sleeps += it },
          nowMs = { 0L },
        )
      calls shouldBe 2
      sleeps shouldBe listOf(2_000L)
      body shouldBe "{\"ok\":true}"
    }

    "gives up with ClickUpApiException after the retry budget" {
      shouldThrow<ClickUpApiException> {
        ClickUpRateLimits.executeWithRetry(
          attempt = { ClickUpRawResponse(429, "", mapOf("Retry-After" to "1")) },
          sleeper = {},
          nowMs = { 0L },
          maxRetries = 1,
        )
      }.status shouldBe 429
    }
  })
