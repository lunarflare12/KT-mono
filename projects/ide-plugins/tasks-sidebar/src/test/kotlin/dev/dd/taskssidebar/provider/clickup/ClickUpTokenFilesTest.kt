package dev.dd.taskssidebar.provider.clickup

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.file.Files
import kotlin.io.path.writeText

class ClickUpTokenFilesTest :
    StringSpec({
        "default path is under the user config directory" {
            val home = Files.createTempDirectory("cu-home")
            ClickUpTokenFiles.defaultPath(home) shouldBe
                home.resolve(".config").resolve("dd-tasks-sidebar").resolve("clickup.token")
            ClickUpTokenFiles.read(home = home) shouldBe null
        }

        "reads a trimmed token from an override path and ignores a missing file" {
            val home = Files.createTempDirectory("cu-home")
            val file = home.resolve("secret.token")
            file.writeText("  pk_test_token  \n")
            ClickUpTokenFiles.read("secret.token", home) shouldBe "pk_test_token"
            ClickUpTokenFiles.read("missing.token", home) shouldBe null
            ClickUpTokenFiles.resolve("/abs/token", home).isAbsolute shouldBe true
            ClickUpTokenFiles.resolve(null, home) shouldNotBe file
        }
    })
