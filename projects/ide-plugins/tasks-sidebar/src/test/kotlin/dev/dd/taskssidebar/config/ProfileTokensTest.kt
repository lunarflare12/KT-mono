package dev.dd.taskssidebar.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import kotlin.io.path.writeText

class ProfileTokensTest :
  StringSpec({
    "prefers a PasswordSafe token over the ClickUp token file" {
      val home = Files.createTempDirectory("cu-tokens")
      val file = home.resolve("fallback.token")
      file.writeText("pk_from_file")
      val secrets = InMemorySecretStore()
      val profile =
        TaskProfile(
          id = "cu-1",
          name = "Caprix",
          tracker = TrackerKind.CLICKUP,
          workspace = "Caprix",
          tokenPath = file.toString(),
        )
      val tokens = ProfileTokens(secrets)
      tokens.clickUpToken(profile) shouldBe "pk_from_file"
      secrets.setToken("cu-1", "pk_from_safe")
      tokens.clickUpToken(profile) shouldBe "pk_from_safe"
    }

    "jira token comes only from the secret store" {
      val secrets = InMemorySecretStore()
      val tokens = ProfileTokens(secrets)
      val profile =
        TaskProfile(
          id = "jira-1",
          name = "Work",
          tracker = TrackerKind.JIRA,
          workspace = "Work",
          siteUrl = "https://example.atlassian.net",
          email = "user@example.test",
        )
      tokens.jiraToken(profile) shouldBe null
      secrets.setToken("jira-1", "jira-test-token")
      tokens.jiraToken(profile) shouldBe "jira-test-token"
    }

    "settings mapper never writes a token into persisted state" {
      val profile =
        TaskProfile(
          id = "cu-1",
          name = "Caprix",
          tracker = TrackerKind.CLICKUP,
          workspace = "Caprix",
          siteUrl = "https://example.atlassian.net",
          email = "user@example.test",
        )
      val state = SettingsMapper.toState(TasksSidebarSettings(listOf(profile), "cu-1"))
      val persisted = state.profiles.single()
      val xmlish = listOf(persisted.id, persisted.name, persisted.tokenPath, persisted.siteUrl, persisted.email).joinToString("|")
      xmlish.contains("pk_") shouldBe false
      xmlish.contains("jira-test-token") shouldBe false
      state.profiles.single().siteUrl shouldBe "https://example.atlassian.net"
      state.profiles.single().email shouldBe "user@example.test"
    }

    "does not give a second ClickUp profile the shared token file" {
      val home = Files.createTempDirectory("cu-tokens")
      val shared = home.resolve(".config").resolve("dd-tasks-sidebar")
      Files.createDirectories(shared)
      shared.resolve("clickup.token").writeText("pk_shared")
      shared.resolve("clickup-cu-2.token").writeText("pk_second")
      val secrets = InMemorySecretStore()
      val tokens = ProfileTokens(secrets)
      val first =
        TaskProfile(
          id = "cu-1",
          name = "One",
          tracker = TrackerKind.CLICKUP,
          workspace = "One",
        )
      val second =
        TaskProfile(
          id = "cu-2",
          name = "Two",
          tracker = TrackerKind.CLICKUP,
          workspace = "Two",
        )
      tokens.clickUpToken(first, home, allowSharedFallback = true) shouldBe "pk_shared"
      tokens.clickUpToken(second, home, allowSharedFallback = false) shouldBe "pk_second"
      tokens.clickUpToken(first, home, allowSharedFallback = false) shouldBe null
    }
  })
