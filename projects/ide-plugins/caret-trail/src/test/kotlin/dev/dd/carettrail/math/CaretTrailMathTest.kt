package dev.dd.carettrail.math

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import java.awt.Color
import java.awt.Rectangle

class CaretTrailMathTest :
    StringSpec({
        "a spring step moves toward the target and damps velocity" {
            val step = CaretTrailMath.springStep(position = 0.0, velocity = 0.0, target = 10.0, length = 0.15, dt = 0.012)
            step.position shouldBe (0.415 plusOrMinus 0.02)
            step.position shouldBe (step.offset + 10.0)
        }

        "after enough steps the spring settles at the target" {
            var position = 0.0
            var velocity = 0.0
            repeat(80) {
                val step = CaretTrailMath.springStep(position, velocity, 10.0, 0.15, 0.012)
                position = step.position
                velocity = step.velocity
            }
            position shouldBe (10.0 plusOrMinus 0.05)
            velocity shouldBe (0.0 plusOrMinus 0.2)
        }

        "leading corners are the ones pointing in the direction of travel" {
            val box =
                listOf(
                    TrailPoint(0.0, 0.0),
                    TrailPoint(8.0, 0.0),
                    TrailPoint(8.0, 16.0),
                    TrailPoint(0.0, 16.0),
                )
            val ranked = CaretTrailMath.rankCornersByTravel(box, TrailPoint(20.0, 0.0))
            // При чисто горизонтальном ходе оба правых угла (TR=1, BR=2) равновелики.
            ranked.slice(2..3).toSet() shouldBe setOf(1, 2)
            ranked.slice(0..1).toSet() shouldBe setOf(0, 3)
            val durations = CaretTrailMath.cornerDurations(ranked, 0.15, 1.0)
            durations[ranked[3]] shouldBe (0.01 plusOrMinus 1e-9)
            durations[ranked[0]] shouldBe (0.15 plusOrMinus 1e-9)
        }

        "short move is at most two character widths on the same line" {
            CaretTrailMath.isShortMove(TrailPoint(16.0, 0.0), 8.0) shouldBe true
            CaretTrailMath.isShortMove(TrailPoint(20.0, 0.0), 8.0) shouldBe false
            CaretTrailMath.isShortMove(TrailPoint(8.0, 2.0), 8.0) shouldBe false
        }

        "dirty rectangle unions the previous frame, pads for glow and clips to the visible area" {
            val positions = List(4) { TrailPoint(10.0, 10.0) }
            val targets = List(4) { TrailPoint(20.0, 20.0) }
            val visible = Rectangle(0, 0, 200, 200)
            val area =
                CaretTrailMath.dirtyRectangle(
                    positions,
                    targets,
                    Rectangle(0, 0, 5, 5),
                    visible,
                    glowRadius = 22.0,
                    glowEnabled = true,
                    blurEnabled = false,
                )!!
            // pad = 6 + ceil(22) = 28; текущий бокс (-18,-18,67,67), объединение с (0,0,5,5)
            // после пересечения с видимой областью начинается в (0,0)
            area.x shouldBe 0
            area.y shouldBe 0
            area.width shouldBe 49
            area.height shouldBe 49
        }

        "formatNumber strips one trailing zero but keeps .00" {
            0.15.toConfigNumber() shouldBe "0.15"
            0.10.toConfigNumber() shouldBe "0.1"
            1.0.toConfigNumber() shouldBe "1.00"
        }

        "hex and alpha preserve the original colour encoding" {
            val color = Color(255, 121, 198)
            color.toHexRgb() shouldBe "#ff79c6"
            val faded = color.withAlphaFraction(0.5)
            faded.alpha shouldBe 128
            faded.red shouldBe 255
        }

        "cursorBox lists corners in TL TR BR BL order" {
            TrailPoint.cursorBox(0.0, 10.0, 8.0, 16.0) shouldBe
                listOf(
                    TrailPoint(0.0, 10.0),
                    TrailPoint(8.0, 10.0),
                    TrailPoint(8.0, 26.0),
                    TrailPoint(0.0, 26.0),
                )
        }
    })
