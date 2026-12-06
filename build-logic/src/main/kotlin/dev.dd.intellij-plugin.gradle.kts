import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
  id("org.jetbrains.intellij.platform")
}

val verification = readVerificationConfig(rootProject.file("config/verification.yaml"))

repositories {
  mavenCentral()
  intellijPlatform {
    defaultRepositories()
  }
}

dependencies {
  intellijPlatform {
    intellijIdea(verification.platform)
    testFramework(TestFrameworkType.Platform)
  }
}

intellijPlatform {
  buildSearchableOptions = false
  pluginConfiguration {
    ideaVersion {
      sinceBuild = verification.sinceBuild
      untilBuild = verification.untilBuild
    }
  }
  pluginVerification {
    ides {
      // IntelliJPlatformType.IntellijIdea — код продукта IU для сборок 2025.3+.
      create(IntelliJPlatformType.IntellijIdea, verification.build)
      verification.localIdePaths
        .map { path -> rootProject.file(path) }
        .filter { ide -> ide.exists() }
        .forEach { ide -> local(ide) }
    }
  }
}
