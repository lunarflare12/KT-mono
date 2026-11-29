rootProject.name = "intellij-plugins-mono"

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

// Common
include(
    ":projects:common",
)

// Libraries
include(
    ":projects:libraries:hcl",
    ":projects:libraries:platform-utils",
    ":projects:libraries:terragrunt-model",
)

// Plugins
include(
    ":projects:plugins:sample-plugin",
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
