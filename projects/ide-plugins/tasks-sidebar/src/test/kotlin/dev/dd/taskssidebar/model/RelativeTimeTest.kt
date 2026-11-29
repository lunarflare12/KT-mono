package dev.dd.taskssidebar.model

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class RelativeTimeTest :
    StringSpec({
        val zone = ZoneOffset.ofHours(3)
        val clock = Clock.fixed(Instant.parse("2026-11-29T14:00:00Z"), zone)

        "formats today, yesterday and an earlier day like the mockup" {
            RelativeTime.formatUpdated(Instant.parse("2026-11-29T12:24:00Z"), clock, zone) shouldBe "Today 15:24"
            RelativeTime.formatUpdated(Instant.parse("2026-11-28T15:47:00Z"), clock, zone) shouldBe "Yesterday 18:47"
            RelativeTime.formatUpdated(Instant.parse("2026-11-27T16:03:00Z"), clock, zone) shouldBe "Nov 27, 19:03"
        }

        "formats a due date or None" {
            RelativeTime.formatDue(null) shouldBe "None"
            RelativeTime.formatDue(LocalDate.of(2026, 12, 2)) shouldBe "Dec 2, 2026"
        }
    })
