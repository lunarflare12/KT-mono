package dev.dd.taskssidebar.provider

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class TaskMutationGateTest :
  StringSpec({
    "runs one mutation per task and coalesces later requests to the last one" {
      val gate = TaskMutationGate()
      val started = mutableListOf<String>()
      val finished = mutableListOf<String>()
      lateinit var firstDone: () -> Unit
      gate.submit("t1") { done ->
        started += "first"
        firstDone = done
      }
      gate.submit("t1") { done ->
        started += "second"
        done()
        finished += "second"
      }
      gate.submit("t1") { done ->
        started += "third"
        done()
        finished += "third"
      }
      gate.isRunning("t1") shouldBe true
      gate.pendingCount() shouldBe 1
      started shouldBe listOf("first")
      firstDone()
      started shouldBe listOf("first", "third")
      finished shouldBe listOf("third")
      gate.isRunning("t1") shouldBe false
      gate.pendingCount() shouldBe 0
    }

    "reload generation drops stale results" {
      val gen = ReloadGeneration()
      val first = gen.next()
      gen.isCurrent(first) shouldBe true
      val second = gen.next()
      gen.isCurrent(first) shouldBe false
      gen.isCurrent(second) shouldBe true
    }
  })
