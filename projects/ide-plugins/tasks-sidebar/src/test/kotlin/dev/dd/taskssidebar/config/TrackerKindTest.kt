package dev.dd.taskssidebar.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class TrackerKindTest :
    StringSpec({
        "parses persisted tracker names case-insensitively" {
            TrackerKind.fromPersisted("jira") shouldBe TrackerKind.JIRA
            TrackerKind.fromPersisted("CLICKUP") shouldBe TrackerKind.CLICKUP
            TrackerKind.fromPersisted("ClickUp") shouldBe TrackerKind.CLICKUP
        }

        "falls back to ClickUp for blank or unknown values" {
            TrackerKind.fromPersisted(null) shouldBe TrackerKind.CLICKUP
            TrackerKind.fromPersisted("") shouldBe TrackerKind.CLICKUP
            TrackerKind.fromPersisted("   ") shouldBe TrackerKind.CLICKUP
            TrackerKind.fromPersisted("trello") shouldBe TrackerKind.CLICKUP
        }
    })
