package dev.dd.common

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

/** Экранирование и раскрытие строк HCL. */
class HclEscapesTest :
    StringSpec({
        "escape quotes, backslashes and newlines" {
            HclEscapes.escape("a\"b\\c\nd") shouldBe "a\\\"b\\\\c\\nd"
        }

        "unescape quoted string sequences" {
            HclEscapes.unescape("a\\\"b\\\\c\\nd\\te", quoted = true) shouldBe "a\"b\\c\nd\te"
        }

        "unescape unicode sequence" {
            HclEscapes.unescape("x\\u0041y", quoted = true) shouldBe "xAy"
        }

        "heredoc keeps backslashes" {
            HclEscapes.unescape("a\\nb", quoted = false) shouldBe "a\\nb"
        }

        "template escapes collapse to literal markers" {
            HclEscapes.unescape("\$\${a} %%{b}", quoted = true) shouldBe "\${a} %{b}"
        }

        "escape and unescape round trip" {
            val value = "path \"x\"\\y\nz"
            HclEscapes.unescape(HclEscapes.escape(value), quoted = true) shouldBe value
        }
    })
