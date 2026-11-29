package dev.dd.statusbar.layout

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.awt.Rectangle

class StatusBarLayoutMathTest :
    StringSpec({
        "constants match the v8 plugin" {
            StatusBarLayoutMath.PAD_X shouldBe 6
            StatusBarLayoutMath.FALLBACK_RIGHT_INSET shouldBe 40
        }

        "content sitting on top of the bar is extended underneath it" {
            val child = Rectangle(0, 0, 800, 760)
            val bar = Rectangle(0, 760, 800, 40)
            val extended = StatusBarLayoutMath.extendBoundsUnderBar(child, bar)
            extended shouldBe Rectangle(0, 0, 800, 800)
        }

        "content that does not touch the bar stays unchanged" {
            val child = Rectangle(0, 0, 40, 800)
            val bar = Rectangle(200, 760, 200, 40)
            StatusBarLayoutMath.extendBoundsUnderBar(child, bar) shouldBe child
        }

        "pill is flushed to the right stripe and padded around the widgets" {
            val placement =
                StatusBarLayoutMath.alignPill(
                    barX = 500,
                    barY = 760,
                    barWidth = 280,
                    barHeight = 40,
                    widgetBox = Rectangle(520, 764, 200, 32),
                    parentWidth = 800,
                    rightInset = 40,
                )
            // target = 760, shift = 760 - (520 + 200 + 6) = 34
            placement.bar shouldBe Rectangle(534, 760, 280, 40)
            placement.pill shouldBe Rectangle(548, 760, 212, 40)
        }

        "unionVisible skips tiny widgets" {
            StatusBarLayoutMath.unionVisible(listOf(Rectangle(0, 0, 1, 1))).shouldBeNull()
            StatusBarLayoutMath.unionVisible(
                listOf(Rectangle(10, 10, 20, 20), Rectangle(25, 12, 10, 8)),
            ) shouldBe Rectangle(10, 10, 25, 20)
        }

        "overlay bounds include the visible pill" {
            val bar = Rectangle(100, 760, 200, 40)
            val pill = Rectangle(220, 760, 80, 40)
            StatusBarLayoutMath.overlayBounds(bar, pill) shouldBe Rectangle(100, 760, 200, 40)
            StatusBarLayoutMath.overlayBounds(bar, null) shouldBe bar
        }
    })
