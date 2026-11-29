package dev.dd.common

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.string.shouldContain

class SampleInfoTest :
    StringSpec({
        "greeting mentions the monorepo name" {
            SampleInfo.greeting() shouldContain SampleInfo.MONOREPO_NAME
        }
    })
