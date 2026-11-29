import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.intellij.platform)
  alias(libs.plugins.test.logger)
}

version = "0.0.1-beta"
afterEvaluate {
  version = "0.0.1-beta"
}

kotlin {
  compilerOptions {
    // Без мостов ToolWindowFactory.super.* — иначе verifier видит Deprecated/Experimental.
    jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
  }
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
    id = "dev.dd.tasks-sidebar"
    name = "Tasks Sidebar [dd]"
    version = "0.0.1-beta"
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
  // IntelliJ Platform кладёт старый junit-platform, а Kotest тянет новый Jupiter —
  // поэтому оставляем только движки Kotest и JUnit Vintage (для BasePlatformTestCase).
  useJUnitPlatform {
    includeEngines("kotest", "junit-vintage")
  }
  if (project.hasProperty("clickupProof")) {
    systemProperty("clickup.proof", "1")
  }
}

tasks.register<JavaExec>("clickupSmoke") {
  group = "verification"
  description = "Live ClickUp check: prints names and counts only, never the token"
  dependsOn(tasks.named("classes"))
  classpath = sourceSets.main.get().output + sourceSets.main.get().compileClasspath
  mainClass.set("dev.dd.taskssidebar.provider.clickup.ClickUpSmokeCheck")
}
