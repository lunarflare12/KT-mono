plugins {
  alias(libs.plugins.kotlin.jvm)
  id("dev.dd.intellij-plugin")
  alias(libs.plugins.test.logger)
}

// Корневой subprojects выставляет 1.0.0, поэтому фиксируем 0.0.1-beta и после оценки проекта.
version = "0.0.1-beta"
afterEvaluate {
  version = "0.0.1-beta"
}

dependencies {
  testImplementation(libs.bundles.kotest)
  testImplementation(libs.junit)
  testImplementation(libs.junit.vintage.engine)
  testImplementation(libs.opentest4j)
}

intellijPlatform {
  pluginConfiguration {
    id = "dev.dd.caret-trail"
    name = "Caret Trail [dd]"
    version = "0.0.1-beta"
  }
}

tasks.test {
  // IntelliJ Platform кладёт старый junit-platform, а Kotest тянет новый Jupiter —
  // поэтому оставляем только движки Kotest и JUnit Vintage (для BasePlatformTestCase).
  useJUnitPlatform {
    includeEngines("kotest", "junit-vintage")
  }
}
