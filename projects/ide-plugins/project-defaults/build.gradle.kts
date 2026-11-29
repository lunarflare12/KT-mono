import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.intellij.platform)
  alias(libs.plugins.test.logger)
}

// Версия сборки 0.0.3-beta. Идентификатор плагина: local.dd.project.defaults (прежний id листинга Marketplace).
// В 1.2.2 повторно скрываются кнопки полосы в новом UI.
// Группа модуля без сегмента dd; корневой group = "dev.dd" остальных проектов не меняем.
group = "dev"
version = "0.0.3-beta"
afterEvaluate {
  version = "0.0.3-beta"
}

repositories {
  mavenCentral()
  intellijPlatform {
    defaultRepositories()
  }
}

dependencies {
  intellijPlatform {
    intellijIdea(libs.versions.platform.get())
    testFramework(TestFrameworkType.Platform)
  }

  testImplementation(libs.bundles.kotest)
  testImplementation(libs.junit)
  testImplementation(libs.junit.vintage.engine)
  testImplementation(libs.opentest4j)
}

intellijPlatform {
  buildSearchableOptions = false
  pluginConfiguration {
    id = "local.dd.project.defaults"
    name = "Project Defaults"
    version = "0.0.3-beta"
    ideaVersion {
      sinceBuild = "263"
      untilBuild = "263.*"
    }
  }
  pluginVerification {
    ides {
      // Та же сборка, на которой Marketplace проверяет плагин: IntelliJ IDEA 2026.3.1 RC
      create(IntelliJPlatformType.IntellijIdea, "263.8311.100")
      val clion = file("/Applications/CLion.app")
      val webstorm = file("/Applications/WebStorm.app")
      if (clion.exists()) local(clion)
      if (webstorm.exists()) local(webstorm)
    }
  }
}

tasks.test {
  useJUnitPlatform {
    includeEngines("kotest", "junit-vintage")
  }
}
