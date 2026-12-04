plugins {
  alias(libs.plugins.kotlin.jvm)
  id("dev.dd.intellij-plugin")
  alias(libs.plugins.test.logger)
}

version = "0.0.1-beta"
afterEvaluate {
  version = "0.0.1-beta"
}

dependencies {
  implementation(project(":projects:common"))

  intellijPlatform {
    pluginComposedModule(implementation(project(":projects:libraries:hcl")))
    pluginComposedModule(implementation(project(":projects:libraries:terragrunt-model")))
  }

  testImplementation(libs.junit)
  testImplementation(libs.opentest4j)
}

intellijPlatform {
  // Имя архива прежнее, чтобы переустановка заменяла уже установленный плагин.
  projectName = "terragrunt-jetbrains-plugin"
  pluginConfiguration {
    id = "dev.dd.terragrunt"
    name = "Terragrunt Support [dd]"
    version = "0.0.1-beta"
  }
}

tasks.test {
  useJUnit()
  systemProperty("terragrunt.testFixtures", project.file("test-fixtures").path)
}
