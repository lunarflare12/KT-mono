package dev.projectdefaults.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import kotlin.io.path.writeText

class TemplateStoreTest :
  StringSpec({
    "adds Tasks Sidebar to an existing default template that lacks it" {
      val dir = Files.createTempDirectory("project-defaults-test")
      val previous = TemplateStore.rootOverride
      try {
        TemplateStore.rootOverride = dir
        Files.createDirectories(dir.resolve("templates"))
        dir.resolve("settings.yaml").writeText(
          "default_template: minimal\nexclusions:\n",
          charset = StandardCharsets.UTF_8,
        )
        dir.resolve("templates/minimal.yaml").writeText(
          """
          name: minimal
          tool_windows:
            - id: Structure
              anchor: right
              show_stripe_button: true
              split: false
          """.trimIndent(),
          charset = StandardCharsets.UTF_8,
        )
        TemplateStore.ensureInitialized()
        val template = TemplateStore.loadTemplateByName("minimal")
        template shouldNotBe null
        val sidebar = template!!.toolWindows.first { it.id == "Tasks Sidebar" }
        sidebar.anchor shouldBe "right"
        sidebar.split shouldBe true
        sidebar.showStripeButton shouldBe true
        val structure = template.toolWindows.first { it.id == "Structure" }
        structure.split shouldBe false
      } finally {
        TemplateStore.rootOverride = previous
        dir.toFile().deleteRecursively()
      }
    }
  })
