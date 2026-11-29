package dev.dd.carettrail.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.awt.Color

class CaretTrailSettingsParserTest :
    StringSpec({
        "defaults match the 2.3.0 plugin" {
            val settings = CaretTrailSettings()
            settings.enabled shouldBe true
            settings.animationLength shouldBe 0.15
            settings.shortAnimationLength shouldBe 0.04
            settings.trailSize shouldBe 1.0
            settings.trailAlpha shouldBe 0.55
            settings.glowAlpha shouldBe 0.35
            settings.glowRadius shouldBe 22.0
            settings.cursorWidth shouldBe 1.0
            settings.shortMoveScale shouldBe 1.0
            settings.particles shouldBe false
            settings.glow shouldBe false
            settings.blur shouldBe false
            settings.head shouldBe false
            settings.particleCount shouldBe 14
            settings.particleMinLines shouldBe 6
            settings.particleLife shouldBe 0.38
            settings.color.shouldBeNull()
        }

        "parses a typical yaml file and keeps comments out of values" {
            val text =
                """
                # Caret Trail (local.dd.caret.trail 2.2.0)
                enabled: true
                animation_length: 0.15     # seconds
                short_animation_length: 0.04
                trail_size: 1.0
                trail_alpha: 0.55
                cursor_width: 1.0
                short_move_scale: 1.0
                particles: false
                glow: false
                blur: false
                head: false
                glow_alpha: 0.35
                glow_radius: 22
                particle_count: 14
                particle_min_lines: 6
                particle_life: 0.38
                color: auto
                """.trimIndent()
            val result = CaretTrailSettingsParser.parse(text)
            result.errors.shouldBeEmpty()
            result.settings shouldBe CaretTrailSettings()
        }

        "accepts neovide aliases, sparks, colour and hex without hash" {
            val text =
                """
                cursor_animation_length: 0.2
                cursor_short_animation_length: 0.08
                cursor_trail_size: 0.5
                sparks: true
                colour: "ff79c6"
                """.trimIndent()
            val settings = CaretTrailSettingsParser.parse(text).settings
            settings.animationLength shouldBe 0.2
            settings.shortAnimationLength shouldBe 0.08
            settings.trailSize shouldBe 0.5
            settings.particles shouldBe true
            settings.color shouldBe Color.decode("#ff79c6")
        }

        "clamps out-of-range numbers and treats auto/null as theme colour" {
            val text =
                """
                animation_length: 9
                trail_size: -1
                cursor_width: 0
                color: null
                """.trimIndent()
            val settings = CaretTrailSettingsParser.parse(text).settings
            settings.animationLength shouldBe 2.0
            settings.trailSize shouldBe 0.0
            settings.cursorWidth shouldBe 0.1
            settings.color.shouldBeNull()
        }

        "skips a bad value and records it, leaving the default" {
            val result = CaretTrailSettingsParser.parse("animation_length: not-a-number\nenabled: false\n")
            result.errors shouldBe listOf("animation_length=not-a-number")
            result.settings.enabled shouldBe false
            result.settings.animationLength shouldBe 0.15
        }

        "parses multiline json-like text after braces and trailing commas are stripped" {
            val settings =
                CaretTrailSettingsParser
                    .parse(
                        """
                        {
                          "enabled": false,
                          "glow": true,
                        }
                        """.trimIndent(),
                    ).settings
            settings.enabled shouldBe false
            settings.glow shouldBe true
        }
    })
