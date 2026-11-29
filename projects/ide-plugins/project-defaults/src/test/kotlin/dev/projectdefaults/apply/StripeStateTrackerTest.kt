package dev.projectdefaults.apply

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class StripeStateTrackerTest :
  StringSpec({
    val shown = StripeSnapshot(visible = true, showStripeButton = true, available = true)
    val hidden = StripeSnapshot(visible = false, showStripeButton = false, available = true)

    "первый снимок окна считается изменением" {
      StripeStateTracker().update("Notifications", shown) shouldBe true
    }

    "тот же снимок повторно не считается изменением" {
      val tracker = StripeStateTracker()
      tracker.update("Notifications", shown)
      tracker.update("Notifications", shown) shouldBe false
    }

    "смена видимости или кнопки на полосе считается изменением" {
      val tracker = StripeStateTracker()
      tracker.update("Notifications", hidden)
      tracker.update("Notifications", shown) shouldBe true
    }

    "состояние после собственного скрытия не вызывает повторного срабатывания" {
      val tracker = StripeStateTracker()
      tracker.update("Notifications", shown)
      tracker.remember("Notifications", hidden)
      tracker.update("Notifications", hidden) shouldBe false
    }

    "окна отслеживаются независимо" {
      val tracker = StripeStateTracker()
      tracker.update("Notifications", shown)
      tracker.update("Structure", shown) shouldBe true
    }
  })
