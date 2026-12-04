rootProject.name = "intellij-plugins-mono"

pluginManagement {
  includeBuild("build-logic")
  repositories {
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins {
  id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

// Common
include(
  ":projects:common",
)

// Libraries
include(
  ":projects:libraries:hcl",
  ":projects:libraries:terragrunt-model",
)

// Plugins
include(
  ":projects:plugins:terragrunt",
)

// IDE plugins (каталог ide-plugins без пробелов: в Gradle пробел ломает путь модуля.
// Запрос был «projects/IDE plugins».)
include(
  ":projects:ide-plugins:caret-trail",
  ":projects:ide-plugins:transparent-statusbar",
  ":projects:ide-plugins:project-defaults",
  ":projects:ide-plugins:tasks-sidebar",
)
