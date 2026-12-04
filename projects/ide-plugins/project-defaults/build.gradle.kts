plugins {
  alias(libs.plugins.kotlin.jvm)
  id("dev.dd.intellij-plugin")
  alias(libs.plugins.test.logger)
}

// Версия 0.0.3-beta и id local.dd.project.defaults — прежний листинг Marketplace.
// Группа модуля без сегмента dd.
group = "dev"
version = "0.0.3-beta"
afterEvaluate {
  version = "0.0.3-beta"
}

dependencies {
  testImplementation(libs.bundles.kotest)
  testImplementation(libs.junit)
  testImplementation(libs.junit.vintage.engine)
  testImplementation(libs.opentest4j)
}

intellijPlatform {
  pluginConfiguration {
    id = "local.dd.project.defaults"
    name = "Project Defaults"
    version = "0.0.3-beta"
  }
}

tasks.test {
  useJUnitPlatform {
    includeEngines("kotest", "junit-vintage")
  }
}
