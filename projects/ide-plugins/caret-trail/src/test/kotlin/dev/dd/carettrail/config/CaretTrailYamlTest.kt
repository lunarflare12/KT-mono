package dev.dd.carettrail.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import kotlin.io.path.writeText

class CaretTrailYamlTest :
    StringSpec({
        "upsert updates a key in place and keeps the trailing comment" {
            val dir = Files.createTempDirectory("caret-trail-yaml-")
            val file = dir.resolve("config.yaml").toFile()
            dir.resolve("config.yaml").writeText(
                "enabled: true     # keep me\nunknown: stays\n",
                StandardCharsets.UTF_8,
            )
            CaretTrailYaml.upsert(file, mapOf("enabled" to "false", "glow" to "true"))
            val text = Files.readString(file.toPath())
            text shouldBe "enabled: false     # keep me\nunknown: stays\nglow: true\n"
        }

        "upsert creates the file and parent directory when they are missing" {
            val dir = Files.createTempDirectory("caret-trail-yaml-")
            val file = dir.resolve("nested").resolve("config.yaml").toFile()
            CaretTrailYaml.upsert(file, mapOf("trail_size" to "0.5"))
            Files.readString(file.toPath()) shouldBe "trail_size: 0.5\n"
        }

        "default file path stays under ~/.config/dd-caret-trail" {
            val file = CaretTrailYaml.defaultFile()
            file.parentFile.name shouldBe "dd-caret-trail"
            file.name shouldBe "config.yaml"
            file.parentFile.parentFile.name shouldBe ".config"
        }
    })
